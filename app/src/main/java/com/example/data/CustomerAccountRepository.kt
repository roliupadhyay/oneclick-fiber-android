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

      val filters = buildList<Pair<String, String>> {
        val cid = session.customerId?.trim().orEmpty()
        if (cid.isNotBlank()) {
          add("userId" to cid)
          add("username" to cid)
        }
        if (session.channel == OtpChannel.EMAIL) {
          val email = session.identifier.trim().lowercase()
          if (email.isNotBlank()) add("email" to email)
        } else {
          val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
          if (mobile.length == 10) {
            add("mobile" to mobile)
            add("phone" to mobile)
            add("mobile" to "+91$mobile")
          }
        }
      }.distinct()

      if (filters.isEmpty()) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val matches = mutableMapOf<Int, CustomerDocInfo?>()
      val registrations = mutableListOf<ListenerRegistration>()

      filters.forEachIndexed { index, (field, value) ->
        val reg =
          db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo(field, value)
            .limit(5)
            .addSnapshotListener { snapshot, error ->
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
            }
        registrations.add(reg)
      }

      awaitClose { registrations.forEach { it.remove() } }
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
    )
  }

  private fun DocumentSnapshot.toCustomerDocInfoOrNull(): CustomerDocInfo? {
    val data = data ?: return null
    val name =
      ((data["fullName"] as? String) ?: (data["customerName"] as? String) ?: (data["name"] as? String))
        ?.trim()
        .orEmpty()
    val userId =
      ((data["userId"] as? String) ?: (data["username"] as? String))?.trim().orEmpty()
    val mobile =
      ((data["mobile"] as? String) ?: (data["phone"] as? String))
        ?.trim()
        ?.removePrefix("+91")
        .orEmpty()
    val email = (data["email"] as? String)?.trim().orEmpty()
    val address =
      ((data["address"] as? String) ?: (data["fullAddress"] as? String))?.trim().orEmpty()
    val planName =
      ((data["planName"] as? String) ?: (data["activePlan"] as? String) ?: (data["plan"] as? String))
        ?.trim()
        .orEmpty()
    val speedMbps =
      (data["speedMbps"] as? Number)?.toInt() ?: (data["speed"] as? Number)?.toInt() ?: 0
    val validityDays =
      (data["validityDays"] as? Number)?.toInt() ?: (data["durationDays"] as? Number)?.toInt() ?: 0
    val expiryTs =
      (get("expiryDate") as? Timestamp)
        ?: (get("expiryAt") as? Timestamp)
        ?: (get("validTill") as? Timestamp)
        ?: (get("planExpiry") as? Timestamp)

    val onuMac =
      ((data["onuMac"] as? String) ?: (data["onu_mac"] as? String))?.trim().orEmpty()

    val kycMap = data["kycDocuments"] as? Map<*, *>
    val kycStatus =
      ((data["kycStatus"] as? String) ?: (data["kyc_status"] as? String))?.trim().orEmpty()
    val kycLivePhotoUrl =
      ((data["kycLivePhotoUrl"] as? String)
        ?: (data["livePhotoUrl"] as? String)
        ?: (kycMap?.get("livePhotoUrl") as? String))
        ?.trim()
        .orEmpty()
    val kycIdFrontUrl =
      ((data["kycIdFrontUrl"] as? String)
        ?: (data["idFrontUrl"] as? String)
        ?: (kycMap?.get("idFrontUrl") as? String))
        ?.trim()
        .orEmpty()
    val kycIdBackUrl =
      ((data["kycIdBackUrl"] as? String)
        ?: (data["idBackUrl"] as? String)
        ?: (kycMap?.get("idBackUrl") as? String))
        ?.trim()
        .orEmpty()
    val kycSubmittedAt =
      (get("kycSubmittedAt") as? Timestamp)?.toDate()
        ?: (get("kycSubmittedAt") as? Date)

    return CustomerDocInfo(
      docId = id,
      name = name,
      userId = userId,
      mobile = mobile,
      email = email,
      address = address,
      planName = planName,
      speedMbps = speedMbps,
      validityDays = validityDays,
      expiryDate = expiryTs?.toDate(),
      opticalPower = OpticalPowerReading.fromFirestoreMap(data),
      onuMac = onuMac,
      kycStatus = kycStatus,
      kycLivePhotoUrl = kycLivePhotoUrl,
      kycIdFrontUrl = kycIdFrontUrl,
      kycIdBackUrl = kycIdBackUrl,
      kycSubmittedAt = kycSubmittedAt,
    )
  }

  private data class CustomerDocInfo(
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
  )
}
