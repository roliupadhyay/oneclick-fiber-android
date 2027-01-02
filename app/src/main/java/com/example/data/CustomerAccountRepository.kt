package com.example.data

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.callbackFlow
import java.util.Date
import java.util.concurrent.TimeUnit

class CustomerAccountRepository(
  private val firestore: FirebaseFirestore?,
  private val plansAndPaymentsRepository: PlansAndPaymentsRepository,
) {

  fun observeAccountSummary(session: VerifiedCustomerSession): Flow<CustomerAccountSummary> {
    val customerFlow = observeCustomerDocument(session)
    val billsFlow = plansAndPaymentsRepository.observeCustomerBills(session)
    return combine(customerFlow, billsFlow) { customerDoc, bills ->
      buildSummary(session, customerDoc, bills)
    }
  }

  private fun observeCustomerDocument(session: VerifiedCustomerSession): Flow<CustomerDocInfo?> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val cid = session.customerId?.trim().orEmpty()
      val filters = buildList<Pair<String, String>> {
        if (cid.isNotBlank()) {
          add("userId" to cid)
          add("user_id" to cid)
          add("username" to cid)
          add("customerId" to cid)
          add("customer_id" to cid)
          add("subscriberId" to cid)
        }
        if (session.channel == OtpChannel.EMAIL) {
          val rawEmail = session.identifier.trim()
          val email = rawEmail.lowercase()
          if (email.isNotBlank()) {
            add("email" to email)
            if (rawEmail != email) add("email" to rawEmail)
          }
        } else {
          val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
          if (mobile.length == 10) {
            add("mobile" to mobile)
            add("mobile_no" to mobile)
            add("phone" to mobile)
            add("phone_number" to mobile)
            add("whatsapp" to mobile)
            add("mobile" to "+91$mobile")
          }
        }
      }.distinct()

      if (cid.isBlank() && filters.isEmpty()) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val matches = mutableMapOf<Int, CustomerDocInfo?>()
      val registrations = mutableListOf<ListenerRegistration>()

      if (cid.isNotBlank()) {
        try {
          val docReg =
            db.collection(BookingRepository.COLLECTION_CUSTOMERS)
              .document(cid)
              .addSnapshotListener { snapshot, error ->
                try {
                  if (error != null) {
                    handleFirestoreError(
                      error,
                      OperationType.GET,
                      "${BookingRepository.COLLECTION_CUSTOMERS}/$cid",
                    )
                    return@addSnapshotListener
                  }
                  val parsed =
                    snapshot
                      ?.takeIf { it.exists() && BookingRepository.documentBelongsToSession(it.data, session) }
                      ?.toCustomerDocInfoOrNull()
                  matches[-1] = parsed
                  trySend(matches.entries.sortedBy { it.key }.firstOrNull { it.value != null }?.value)
                } catch (_: Throwable) {
                  trySend(matches.entries.sortedBy { it.key }.firstOrNull { it.value != null }?.value)
                }
              }
          registrations.add(docReg)
        } catch (_: Throwable) {
          trySend(null)
        }
      }

      filters.forEachIndexed { index, (field, value) ->
        try {
          val reg =
            db.collection(BookingRepository.COLLECTION_CUSTOMERS)
              .whereEqualTo(field, value)
              .limit(5)
              .addSnapshotListener { snapshot, error ->
                try {
                  if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, BookingRepository.COLLECTION_CUSTOMERS)
                    return@addSnapshotListener
                  }
                  val parsed =
                    snapshot?.documents
                      ?.filter { BookingRepository.documentBelongsToSession(it.data, session) }
                      ?.firstNotNullOfOrNull { it.toCustomerDocInfoOrNull() }
                  matches[index] = parsed
                  trySend(matches.entries.sortedBy { it.key }.firstOrNull { it.value != null }?.value)
                } catch (_: Throwable) {
                  trySend(matches.entries.sortedBy { it.key }.firstOrNull { it.value != null }?.value)
                }
              }
          registrations.add(reg)
        } catch (_: Throwable) {
          // Keep remaining listeners active safely
        }
      }

      awaitClose {
        registrations.forEach { reg -> runCatching { reg.remove() } }
      }
    }

  private fun buildSummary(
    session: VerifiedCustomerSession,
    customer: CustomerDocInfo?,
    bills: List<PaymentRecord>,
  ): CustomerAccountSummary {
    // Prefer latest non-pending regular plan payment for speed/validity derivation
    val latestPlanBill =
      bills.firstOrNull { !it.isExtraBill && !it.isPendingStatus } ?: bills.firstOrNull { !it.isExtraBill }

    val resolvedSpeed =
      (customer?.speedMbps?.takeIf { it > 0 } ?: latestPlanBill?.speedMbps ?: 0)
    val resolvedValidityDays =
      (customer?.validityDays?.takeIf { it > 0 } ?: latestPlanBill?.validityDays ?: 0)
    val resolvedPlanName =
      customer?.planName?.takeIf { it.isNotBlank() }
        ?: latestPlanBill?.displayItemDescription?.takeIf { it.isNotBlank() }
        ?: if (resolvedSpeed > 0) "$resolvedSpeed Mbps Unlimited" else ""

    val lastPaymentDate = latestPlanBill?.paidAt?.toDate()
    val explicitExpiry = customer?.expiryDate
    val derivedExpiry =
      when {
        explicitExpiry != null -> explicitExpiry
        lastPaymentDate != null && resolvedValidityDays > 0 ->
          Date(lastPaymentDate.time + TimeUnit.DAYS.toMillis(resolvedValidityDays.toLong()))
        else -> null
      }

    val daysRemaining =
      derivedExpiry?.let { expiry ->
        val diffMillis = expiry.time - System.currentTimeMillis()
        TimeUnit.MILLISECONDS.toDays(diffMillis).toInt().let { days ->
          if (diffMillis > 0 && days == 0) 1 else days
        }
      }

    val status =
      when {
        daysRemaining == null && resolvedPlanName.isBlank() -> PlanHealthStatus.NONE
        daysRemaining == null -> PlanHealthStatus.ACTIVE
        daysRemaining < 0 -> PlanHealthStatus.EXPIRED
        daysRemaining <= 3 -> PlanHealthStatus.EXPIRING_SOON
        else -> PlanHealthStatus.ACTIVE
      }

    val defaultMobile =
      if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
      else ""
    val defaultEmail = if (session.channel == OtpChannel.EMAIL) session.identifier.trim() else ""

    val matchingPlanId =
      if (resolvedSpeed > 0 && resolvedValidityDays > 0) {
        "ocf_${resolvedSpeed}mbps_${resolvedValidityDays}d"
      } else {
        null
      }

    return CustomerAccountSummary(
      customerName =
        customer?.name?.takeIf { it.isNotBlank() }
          ?: bills.firstOrNull()?.customerName.orEmpty(),
      userId =
        customer?.userId?.takeIf { it.isNotBlank() }
          ?: session.customerId.orEmpty().ifBlank { bills.firstOrNull()?.userId.orEmpty() },
      mobile =
        customer?.mobile?.takeIf { it.isNotBlank() }
          ?: defaultMobile.ifBlank { bills.firstOrNull()?.mobile.orEmpty() },
      email =
        customer?.email?.takeIf { it.isNotBlank() }
          ?: defaultEmail.ifBlank { bills.firstOrNull()?.email.orEmpty() },
      address =
        customer?.address?.takeIf { it.isNotBlank() }
          ?: bills.firstOrNull()?.address.orEmpty(),
      activePlanName = resolvedPlanName,
      speedMbps = resolvedSpeed,
      validityDays = resolvedValidityDays,
      lastAmountInr = latestPlanBill?.amount?.toInt() ?: 0,
      lastPaymentDate = lastPaymentDate,
      expiryDate = derivedExpiry,
      daysRemaining = daysRemaining,
      status = status,
      matchingPlanId = matchingPlanId,
      opticalPower = customer?.opticalPower ?: OpticalPowerReading(),
      onuMac = customer?.onuMac.orEmpty(),
      customerDocId = customer?.docId.orEmpty(),
      kycStatus = customer?.kycStatus.orEmpty(),
      kycLivePhotoUrl = customer?.kycLivePhotoUrl.orEmpty(),
      kycIdFrontUrl = customer?.kycIdFrontUrl.orEmpty(),
      kycIdBackUrl = customer?.kycIdBackUrl.orEmpty(),
      kycSubmittedAt = customer?.kycSubmittedAt,
      ulkaTvStatus = customer?.ulkaTvStatus.orEmpty(),
      ulkaTvActive = customer?.ulkaTvActive ?: false,
      ulkaSubscriberId = customer?.ulkaSubscriberId.orEmpty(),
      ulkaBoxMac = customer?.ulkaBoxMac.orEmpty(),
      ulkaTvPlanName = customer?.ulkaTvPlanName.orEmpty(),
    )
  }

  private fun DocumentSnapshot.toCustomerDocInfoOrNull(): CustomerDocInfo? {
    val rawData = data ?: return null
    return parseCustomerDocInfo(docId = id, data = rawData)
  }

  internal data class CustomerDocInfo(
    val docId: String = "",
    val name: String,
    val userId: String,
    val mobile: String,
    val email: String,
    val address: String,
    val planName: String,
    val speedMbps: Int,
    val validityDays: Int,
    val expiryDate: Date?,
    val opticalPower: OpticalPowerReading = OpticalPowerReading(),
    val onuMac: String = "",
    val kycStatus: String = "",
    val kycLivePhotoUrl: String = "",
    val kycIdFrontUrl: String = "",
    val kycIdBackUrl: String = "",
    val kycSubmittedAt: Date? = null,
    val ulkaTvStatus: String = "",
    val ulkaTvActive: Boolean = false,
    val ulkaSubscriberId: String = "",
    val ulkaBoxMac: String = "",
    val ulkaTvPlanName: String = "",
  )

  companion object {
    internal fun parseCustomerDocInfo(docId: String, data: Map<String, Any?>): CustomerDocInfo {
      fun firstNonBlank(vararg keys: String): String {
        for (key in keys) {
          val raw = data[key]?.toString()?.trim().orEmpty()
          if (raw.isNotBlank()) return raw
        }
        return ""
      }
      fun parseDate(vararg keys: String): Date? {
        for (key in keys) {
          when (val raw = data[key]) {
            is Timestamp -> return raw.toDate()
            is Date -> return raw
            is Number -> {
              val ms = raw.toLong()
              if (ms > 0L) return Date(if (ms < 10_000_000_000L) ms * 1000L else ms)
            }
          }
        }
        return null
      }
      fun parseInt(vararg keys: String): Int {
        for (key in keys) {
          when (val raw = data[key]) {
            is Number -> return raw.toInt()
            is String -> raw.trim().toIntOrNull()?.let { return it }
          }
        }
        return 0
      }

      val name = firstNonBlank("fullName", "full_name", "customerName", "customer_name", "name")
      val userId =
        firstNonBlank("userId", "user_id", "username", "customerId", "customer_id", "subscriberId", "subscriber_id")
      val mobile =
        firstNonBlank("mobile", "mobile_no", "phone", "phone_number", "whatsapp")
          .removePrefix("+91")
          .trim()
      val email = firstNonBlank("email")
      val address = firstNonBlank("address", "fullAddress", "full_address")
      val planName = firstNonBlank("planName", "plan_name", "activePlan", "active_plan", "plan")
      val speedMbps = parseInt("speedMbps", "speed_mbps", "speed")
      val validityDays = parseInt("validityDays", "validity_days", "durationDays", "duration_days")
      val expiryDate =
        parseDate("expiryDate", "expiry_date", "expiryAt", "expiry_at", "validTill", "valid_till", "planExpiry", "plan_expiry")
      val onuMac = firstNonBlank("onuMac", "onu_mac")

      val kycMap = data["kycDocuments"] as? Map<*, *>
      val kycStatus = firstNonBlank("kycStatus", "kyc_status")
      val kycLivePhotoUrl =
        firstNonBlank("kycLivePhotoUrl", "livePhotoUrl", "live_photo_url")
          .ifBlank { (kycMap?.get("livePhotoUrl") as? String)?.trim().orEmpty() }
      val kycIdFrontUrl =
        firstNonBlank("kycIdFrontUrl", "idFrontUrl", "id_front_url")
          .ifBlank { (kycMap?.get("idFrontUrl") as? String)?.trim().orEmpty() }
      val kycIdBackUrl =
        firstNonBlank("kycIdBackUrl", "idBackUrl", "id_back_url")
          .ifBlank { (kycMap?.get("idBackUrl") as? String)?.trim().orEmpty() }
      val kycSubmittedAt = parseDate("kycSubmittedAt", "kyc_submitted_at")
      val ulkaMap =
        (data["ulkaTv"] as? Map<*, *>)
          ?: (data["ulka_tv"] as? Map<*, *>)
          ?: (data["iptv"] as? Map<*, *>)
      fun ulkaString(vararg keys: String): String {
        val direct = firstNonBlank(*keys)
        if (direct.isNotBlank()) return direct
        if (ulkaMap != null) {
          for (key in keys) {
            val nested = ulkaMap[key]?.toString()?.trim().orEmpty()
            if (nested.isNotBlank()) return nested
          }
        }
        return ""
      }
      val ulkaTvStatus =
        ulkaString("ulkaTvStatus", "ulka_tv_status", "ulkaStatus", "ulka_status", "iptvStatus", "iptv_status", "status")
          .takeIf { it.isNotBlank() && firstNonBlank("ulkaTvStatus", "ulka_tv_status", "ulkaStatus", "ulka_status", "iptvStatus", "iptv_status").isNotBlank() || ulkaMap?.get("status") != null }
          .orEmpty()
      val ulkaTvActiveRaw =
        data["ulkaTvActive"] ?: data["ulka_tv_active"] ?: data["iptvActive"] ?: ulkaMap?.get("active") ?: ulkaMap?.get("isActive")
      val ulkaTvActive =
        when (ulkaTvActiveRaw) {
          is Boolean -> ulkaTvActiveRaw
          is String -> ulkaTvActiveRaw.trim().equals("true", ignoreCase = true) || ulkaTvActiveRaw.trim().equals("active", ignoreCase = true)
          else -> false
        }
      val ulkaSubscriberId =
        ulkaString(
          "ulkaSubscriberId",
          "ulka_subscriber_id",
          "ulkaId",
          "ulka_id",
          "iptvSubscriberId",
          "iptv_subscriber_id",
          "stbSubscriberId",
        )
      val ulkaBoxMac =
        ulkaString(
          "ulkaBoxMac",
          "ulka_box_mac",
          "boxMac",
          "box_mac",
          "stbMac",
          "stb_mac",
          "iptvMac",
          "iptv_mac",
        )
      val ulkaTvPlanName =
        ulkaString("ulkaTvPlan", "ulka_tv_plan", "ulkaPlanName", "iptvPlanName", "iptv_plan", "planName")
          .takeIf {
            firstNonBlank("ulkaTvPlan", "ulka_tv_plan", "ulkaPlanName", "iptvPlanName", "iptv_plan").isNotBlank() ||
              ulkaMap?.get("planName") != null
          }
          .orEmpty()

      return CustomerDocInfo(
        docId = docId,
        name = name,
        userId = userId,
        mobile = mobile,
        email = email,
        address = address,
        planName = planName,
        speedMbps = speedMbps,
        validityDays = validityDays,
        expiryDate = expiryDate,
        opticalPower = OpticalPowerReading.fromFirestoreMap(data),
        onuMac = onuMac,
        kycStatus = kycStatus,
        kycLivePhotoUrl = kycLivePhotoUrl,
        kycIdFrontUrl = kycIdFrontUrl,
        kycIdBackUrl = kycIdBackUrl,
        kycSubmittedAt = kycSubmittedAt,
        ulkaTvStatus = ulkaTvStatus,
        ulkaTvActive = ulkaTvActive,
        ulkaSubscriberId = ulkaSubscriberId,
        ulkaBoxMac = ulkaBoxMac,
        ulkaTvPlanName = ulkaTvPlanName,
      )
    }
  }
}
