package com.example.data

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class PlansAndPaymentsRepository(private val firestore: FirebaseFirestore?) {

  suspend fun recordRenewalPayment(
    txnId: String,
    trackId: String,
    invoiceNo: String,
    customerName: String,
    userId: String,
    mobile: String,
    email: String,
    planName: String,
    planPackage: String,
    speedMbps: Int,
    validityDays: Int,
    amount: Double,
    paymentMethod: String,
  ): Result<Unit> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val payload = hashMapOf<String, Any>(
        "txnId" to txnId,
        "trackId" to trackId,
        "invoiceNo" to invoiceNo,
        "receiptNo" to invoiceNo,
        "customerName" to customerName.trim(),
        "userId" to userId.trim(),
        "mobile" to mobile.filter(Char::isDigit).takeLast(10),
        "email" to email.trim(),
        "planName" to planName,
        "itemDescription" to planPackage,
        "planPackage" to planPackage,
        "speedMbps" to speedMbps,
        "validityDays" to validityDays,
        "amount" to amount,
        "paymentMode" to paymentMethod,
        "paymentMethod" to paymentMethod,
        "utr" to txnId,
        "status" to "SUCCESS",
        "billType" to "Plan Renewal",
        "timestamp" to FieldValue.serverTimestamp(),
        "paidAt" to FieldValue.serverTimestamp(),
      )
      db.collection(PAYMENTS_COLLECTION).add(payload).await()
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }



  /**
   * Read-only real-time listener strictly scoped to the verified logged-in customer's
   * `userId` and `mobile` / `email` inside the `(default)` Firestore `payments` collection.
   * Preserves all historical bill records and orders newest-first without ever overwriting.
   */
  fun observeCustomerBills(
    session: VerifiedCustomerSession,
    onError: (String) -> Unit = {},
  ): Flow<List<PaymentRecord>> = callbackFlow {
    val db = firestore
    if (db == null) {
      onError("Firestore service is unavailable on this device right now.")
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }
    val queries = buildList<Pair<String, String>> {
      val customerId = session.customerId?.trim().orEmpty()
      if (customerId.isNotBlank()) {
        add("userId" to customerId)
        add("username" to customerId)
      }

      if (session.channel == OtpChannel.EMAIL) {
        val email = session.identifier.trim().lowercase()
        if (email.isNotBlank()) {
          add("email" to email)
        }
      } else {
        val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
        if (mobile.length == 10) {
          add("mobile" to mobile)
          add("phone" to mobile)
          add("mobile" to "+91$mobile")
          // Also match if customer's userId in payments stores their registered mobile
          add("userId" to mobile)
        }
      }
    }.distinct()

    if (queries.isEmpty()) {
      trySend(emptyList())
      close()
      return@callbackFlow
    }

    val buckets = mutableMapOf<Int, Map<String, PaymentRecord>>()
    val registrations = mutableListOf<ListenerRegistration>()
    var emittedAnySuccess = false

    fun emitMerged() {
      val merged = linkedMapOf<String, PaymentRecord>()
      buckets.values.forEach { map -> merged.putAll(map) }
      val sorted =
        merged.values.sortedByDescending { it.paidAt?.toDate()?.time ?: 0L }
      trySend(sorted)
    }

    queries.forEachIndexed { index, (field, value) ->
      val registration =
        db
          .collection(PAYMENTS_COLLECTION)
          .whereEqualTo(field, value)
          .limit(100)
          .addSnapshotListener { snapshot, error ->
            if (error != null) {
              handleFirestoreError(error, OperationType.LIST, PAYMENTS_COLLECTION)
              if (!emittedAnySuccess) {
                onError(
                  error.message?.takeIf(String::isNotBlank)
                    ?: "Could not load your bills from Firestore."
                )
              }
              return@addSnapshotListener
            }

            emittedAnySuccess = true
            val records =
              snapshot
                ?.documents
                ?.mapNotNull { doc -> doc.toPaymentRecordOrNull() }
                ?.associateBy { it.id }
                .orEmpty()
            buckets[index] = records
            emitMerged()
          }
      registrations.add(registration)
    }

    awaitClose { registrations.forEach { it.remove() } }
  }



  private fun DocumentSnapshot.toPaymentRecordOrNull(): PaymentRecord? {
    val data = data ?: return null
    fun firstNonBlank(vararg keys: String): String {
      for (key in keys) {
        val raw = data[key]?.toString()?.trim().orEmpty()
        if (raw.isNotBlank()) return raw
      }
      return ""
    }
    val txnId = firstNonBlank("txnId", "txnid", "mihpayid")
    val receiptNo =
      (
        (data["receiptNo"] as? String)
          ?: (data["invoiceNo"] as? String)
          ?: (data["billNo"] as? String)
          ?: txnId
      )
        ?.trim()
        .orEmpty()
    val customerName =
      ((data["customerName"] as? String) ?: (data["fullName"] as? String) ?: (data["name"] as? String))
        ?.trim()
        .orEmpty()
    val userId =
      ((data["userId"] as? String) ?: (data["username"] as? String) ?: (data["subscriberId"] as? String))
        ?.trim()
        .orEmpty()
    val mobile =
      ((data["mobile"] as? String) ?: (data["phone"] as? String))
        ?.trim()
        ?.removePrefix("+91")
        ?.trim()
        .orEmpty()
    val email = (data["email"] as? String)?.trim().orEmpty()
    val address =
      (
        (data["address"] as? String)
          ?: (data["fullAddress"] as? String)
          ?: (data["customerAddress"] as? String)
      )
        ?.trim()
        .orEmpty()
        .ifBlank {
          listOfNotNull(
              (data["flatNo"] as? String)?.trim()?.takeIf(String::isNotBlank),
              (data["building"] as? String)?.trim()?.takeIf(String::isNotBlank),
              (data["area"] as? String)?.trim()?.takeIf(String::isNotBlank),
            )
            .joinToString(", ")
        }
    val planName =
      ((data["planName"] as? String) ?: (data["plan"] as? String) ?: (data["productinfo"] as? String))
        ?.trim()
        .orEmpty()
    val itemDescription =
      (
        (data["itemDescription"] as? String)
          ?: (data["description"] as? String)
          ?: (data["item"] as? String)
          ?: (data["particulars"] as? String)
          ?: (data["title"] as? String)
          ?: planName
      )
        ?.trim()
        .orEmpty()
    val speedMbps = (data["speedMbps"] as? Number)?.toInt() ?: (data["speed"] as? Number)?.toInt() ?: 0
    val validityDays =
      (data["validityDays"] as? Number)?.toInt() ?: (data["durationDays"] as? Number)?.toInt() ?: 0
    val validityLabel =
      ((data["validity"] as? String) ?: (data["validityLabel"] as? String))?.trim().orEmpty()
    val amount =
      (data["amount"] as? Number)?.toDouble()
        ?: (data["amount"] as? String)?.toDoubleOrNull()
        ?: (data["totalAmount"] as? Number)?.toDouble()
        ?: 0.0
    val paymentMode =
      ((data["paymentMode"] as? String) ?: (data["mode"] as? String) ?: (data["gateway"] as? String))
        ?.trim()
        .orEmpty()
    val status =
      ((data["status"] as? String) ?: (data["paymentStatus"] as? String))?.trim().orEmpty()
    val billType =
      ((data["billType"] as? String) ?: (data["type"] as? String) ?: (data["category"] as? String))
        ?.trim()
        .orEmpty()
    val normalizedType = billType.lowercase()
    val isExtraBill =
      (data["isExtraBill"] as? Boolean == true) ||
        (data["extraBill"] as? Boolean == true) ||
        normalizedType.contains("extra") ||
        normalizedType.contains("operator") ||
        normalizedType.contains("addon") ||
        normalizedType.contains("add-on") ||
        normalizedType.contains("router") ||
        normalizedType.contains("cable") ||
        normalizedType.contains("shift") ||
        normalizedType.contains("service") ||
        normalizedType.contains("misc") ||
        normalizedType.contains("custom")
    val remarks =
      ((data["remarks"] as? String) ?: (data["note"] as? String) ?: (data["notes"] as? String))
        ?.trim()
        .orEmpty()
    val issuedBy =
      ((data["issuedBy"] as? String) ?: (data["operatorName"] as? String))?.trim().orEmpty()
    val paidAt =
      (get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("paidAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("billingDate", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)

    val trackId = (data["trackId"] as? String)?.trim().orEmpty()
    val invoiceNo = ((data["invoiceNo"] as? String) ?: (data["receiptNo"] as? String))?.trim().orEmpty()
    val planPackage = ((data["planPackage"] as? String) ?: (data["itemDescription"] as? String) ?: (data["planName"] as? String))?.trim().orEmpty()
    val paymentMethod = ((data["paymentMethod"] as? String) ?: (data["paymentMode"] as? String))?.trim().orEmpty()
    val utr =
      firstNonBlank(
        "utr",
        "bank_ref_num",
        "bankRefNum",
        "mihpayid",
        "txnid",
        "txnId",
      )

    if (receiptNo.isBlank() && txnId.isBlank() && amount <= 0.0) return null

    return PaymentRecord(
      id = id,
      receiptNo = receiptNo,
      txnId = txnId,
      trackId = trackId,
      invoiceNo = invoiceNo,
      planPackage = planPackage,
      customerName = customerName,
      userId = userId,
      mobile = mobile,
      email = email,
      address = address,
      planName = planName,
      itemDescription = itemDescription,
      speedMbps = speedMbps,
      validityDays = validityDays,
      validityLabel = validityLabel,
      amount = amount,
      paymentMode = paymentMode,
      paymentMethod = paymentMethod,
      utr = utr,
      status = status,
      billType = billType,
      isExtraBill = isExtraBill,
      remarks = remarks,
      issuedBy = issuedBy,
      paidAt = paidAt,
    )
  }

  fun observeComboPlans(): Flow<List<ComboPlan>> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(ComboPlanCatalog.comboPlans)
      awaitClose {}
      return@callbackFlow
    }
    val registration =
      db
        .collection(COMBO_PLANS_COLLECTION)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.LIST, COMBO_PLANS_COLLECTION)
            trySend(ComboPlanCatalog.comboPlans)
            return@addSnapshotListener
          }
          val livePlans =
            snapshot
              ?.documents
              ?.mapNotNull { doc -> doc.toComboPlanOrNull() }
              ?.sortedBy { it.speedMbps }
              .orEmpty()
          trySend(livePlans.ifEmpty { ComboPlanCatalog.comboPlans })
        }
    awaitClose { registration.remove() }
  }

  private fun DocumentSnapshot.toComboPlanOrNull(): ComboPlan? {
    val data = data ?: return null
    val active = data["active"] as? Boolean ?: data["isActive"] as? Boolean ?: true
    if (!active) return null
    val speedMbps =
      (data["speedMbps"] as? Number)?.toInt()
        ?: (data["speed"] as? Number)?.toInt()
        ?: return null
    val priceInr =
      (data["priceInr"] as? Number)?.toInt()
        ?: (data["price"] as? Number)?.toInt()
        ?: (data["monthlyPrice"] as? Number)?.toInt()
        ?: (data["rate"] as? Number)?.toInt()
        ?: return null
    if (priceInr <= 0) return null

    val fallback = ComboPlanCatalog.comboPlans.firstOrNull { it.speedMbps == speedMbps }
    val iptvPackTitle =
      ((data["iptvPackTitle"] as? String)
          ?: (data["iptvPack"] as? String)
          ?: (data["iptvTitle"] as? String))
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?: fallback?.iptvPackTitle
        ?: "One IPTV HD"
    val subtitle =
      ((data["subtitle"] as? String) ?: (data["tagline"] as? String))
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?: fallback?.subtitle
        ?: "Fiber + Live TV Bundle"
    val validityLabel =
      ((data["validityLabel"] as? String) ?: (data["validity"] as? String))
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?: fallback?.validityLabel
        ?: "1 Month (30 Days)"
    val perks =
      (data["perks"] as? List<*>)
        ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
        ?.takeIf { it.isNotEmpty() }
        ?: fallback?.perks
        ?: ComboPlanCatalog.defaultPerks
    val isPopular =
      (data["isPopular"] as? Boolean)
        ?: (data["popular"] as? Boolean)
        ?: fallback?.isPopular
        ?: false
    val headerColor =
      fallback?.headerColor
        ?: when {
          speedMbps >= 300 -> androidx.compose.ui.graphics.Color(0xFFEA580C)
          speedMbps >= 200 -> androidx.compose.ui.graphics.Color(0xFF16A34A)
          speedMbps >= 100 -> androidx.compose.ui.graphics.Color(0xFF2563EB)
          else -> androidx.compose.ui.graphics.Color(0xFF0D9488)
        }

    return ComboPlan(
      id = id,
      speedMbps = speedMbps,
      iptvPackTitle = iptvPackTitle,
      subtitle = subtitle,
      headerColor = headerColor,
      priceInr = priceInr,
      validityLabel = validityLabel,
      isPopular = isPopular,
      perks = perks,
    )
  }

  companion object {
    const val PLANS_COLLECTION = "plans"
    const val COMBO_PLANS_COLLECTION = "combo_plans"
    const val PAYMENTS_COLLECTION = "payments"
  }
}
