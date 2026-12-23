package com.example.data

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.payment.PayUReturnPayload
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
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
    utr: String = txnId,
    bankRefNum: String = "",
    mihpayid: String = "",
  ): Result<Unit> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val resolvedUtr = utr.ifBlank { bankRefNum.ifBlank { mihpayid.ifBlank { txnId } } }
      val payload = hashMapOf<String, Any>(
        "txnId" to txnId,
        "txnid" to txnId,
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
        "utr" to resolvedUtr,
        "status" to "SUCCESS",
        "billType" to "Plan Renewal",
        "timestamp" to FieldValue.serverTimestamp(),
        "paidAt" to FieldValue.serverTimestamp(),
      )
      if (bankRefNum.isNotBlank()) payload["bank_ref_num"] = bankRefNum.trim()
      if (mihpayid.isNotBlank()) payload["mihpayid"] = mihpayid.trim()
      db.collection(PAYMENTS_COLLECTION).add(payload).await()
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Syncs a PayU checkout return directly into the `(default)` Firestore `payments` collection,
   * updating the existing transaction document when present or inserting a verified record with
   * real `utr` (`bank_ref_num` / `mihpayid`), `trackId`, and `invoiceNo`.
   */
  suspend fun upsertVerifiedPayUReturnPayment(
    payload: PayUReturnPayload,
    fallbackSession: VerifiedCustomerSession? = null,
  ): PaymentRecord {
    val resolvedMobile =
      payload.mobile.ifBlank {
        if (fallbackSession != null && fallbackSession.channel != OtpChannel.EMAIL) {
          fallbackSession.identifier.filter(Char::isDigit).takeLast(10)
        } else {
          ""
        }
      }
    val resolvedEmail =
      payload.email.ifBlank {
        if (fallbackSession?.channel == OtpChannel.EMAIL) fallbackSession.identifier.trim() else ""
      }
    val resolvedUserId = payload.userId.ifBlank { fallbackSession?.customerId.orEmpty() }
    val resolvedUtr =
      payload.utr.ifBlank {
        payload.bankRefNum.ifBlank { payload.mihpayid.ifBlank { payload.txnId } }
      }
    val resolvedBillType =
      if (payload.isNewConnection) "New Connection Booking" else "Plan Renewal"

    val localFallback =
      PaymentRecord(
        id = payload.txnId.ifBlank { payload.invoiceNo },
        receiptNo = payload.invoiceNo,
        txnId = payload.txnId,
        trackId = payload.trackId,
        invoiceNo = payload.invoiceNo,
        planPackage = payload.planName,
        customerName = payload.customerName.ifBlank { "OneClick Subscriber" },
        userId = resolvedUserId,
        mobile = resolvedMobile,
        email = resolvedEmail,
        planName = payload.planName,
        itemDescription = payload.planName,
        speedMbps = payload.speedMbps,
        validityDays = payload.validityDays,
        amount = payload.amount,
        paymentMode = payload.paymentMode,
        paymentMethod = payload.paymentMode,
        utr = resolvedUtr,
        status = payload.status,
        billType = resolvedBillType,
        paidAt = Timestamp.now(),
      )

    val db = firestore ?: return localFallback
    return try {
      val existingQuery =
        db
          .collection(PAYMENTS_COLLECTION)
          .whereEqualTo("txnId", payload.txnId)
          .limit(1)
          .get()
          .await()
      val existingDoc = existingQuery.documents.firstOrNull()

      val updateMap = hashMapOf<String, Any>(
        "txnId" to payload.txnId,
        "txnid" to payload.txnId,
        "utr" to resolvedUtr,
        "status" to payload.status,
        "paymentMode" to payload.paymentMode,
        "paymentMethod" to payload.paymentMode,
        "billType" to resolvedBillType,
        "paidAt" to FieldValue.serverTimestamp(),
        "timestamp" to FieldValue.serverTimestamp(),
      )
      if (payload.bankRefNum.isNotBlank()) updateMap["bank_ref_num"] = payload.bankRefNum
      if (payload.mihpayid.isNotBlank()) updateMap["mihpayid"] = payload.mihpayid
      if (payload.amount > 0.0) updateMap["amount"] = payload.amount
      if (payload.customerName.isNotBlank()) updateMap["customerName"] = payload.customerName
      if (resolvedUserId.isNotBlank()) updateMap["userId"] = resolvedUserId
      if (resolvedMobile.isNotBlank()) updateMap["mobile"] = resolvedMobile
      if (resolvedEmail.isNotBlank()) updateMap["email"] = resolvedEmail
      if (payload.planName.isNotBlank()) {
        updateMap["planName"] = payload.planName
        updateMap["itemDescription"] = payload.planName
        updateMap["planPackage"] = payload.planName
      }
      if (payload.speedMbps > 0) updateMap["speedMbps"] = payload.speedMbps
      if (payload.validityDays > 0) updateMap["validityDays"] = payload.validityDays

      if (existingDoc != null) {
        val finalTrackId =
          (existingDoc.getString("trackId")?.takeIf(String::isNotBlank)) ?: payload.trackId
        val finalInvoiceNo =
          (existingDoc.getString("invoiceNo")?.takeIf(String::isNotBlank))
            ?: (existingDoc.getString("receiptNo")?.takeIf(String::isNotBlank))
            ?: payload.invoiceNo
        updateMap["trackId"] = finalTrackId
        updateMap["invoiceNo"] = finalInvoiceNo
        updateMap["receiptNo"] = finalInvoiceNo
        existingDoc.reference.set(updateMap, SetOptions.merge()).await()
        val refreshed = existingDoc.reference.get().await().toPaymentRecordOrNull()
        refreshed ?: localFallback.copy(
          id = existingDoc.id,
          trackId = finalTrackId,
          invoiceNo = finalInvoiceNo,
          receiptNo = finalInvoiceNo,
        )
      } else {
        updateMap["trackId"] = payload.trackId
        updateMap["invoiceNo"] = payload.invoiceNo
        updateMap["receiptNo"] = payload.invoiceNo
        val createdRef = db.collection(PAYMENTS_COLLECTION).add(updateMap).await()
        localFallback.copy(id = createdRef.id)
      }
    } catch (_: Exception) {
      localFallback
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
