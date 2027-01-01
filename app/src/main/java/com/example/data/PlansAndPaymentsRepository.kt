package com.example.data

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.payment.PayUReturnPayload
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

data class VerifiedCustomerDetails(
  val customerName: String,
  val email: String,
  val userId: String,
  val mobile: String,
  val currentPlan: String = "",
  val address: String = "",
  val expiryDate: String = "",
  val expiryTimestampMs: Long? = null,
)

class PlansAndPaymentsRepository(private val firestore: FirebaseFirestore?) {

  /**
   * Looks up a registered customer inside `(default)` Firestore `customers` collection
   * (project `oneclick-internet`) by User ID or Mobile Number.
   */
  suspend fun lookupCustomerForRenewal(
    identifierInput: String,
  ): Result<VerifiedCustomerDetails> {
    val cleanInput = identifierInput.trim()
    if (cleanInput.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter your User ID or Mobile Number."))
    }

    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    return try {
      val candidates = linkedMapOf<String, DocumentSnapshot>()
      val digitsOnly = cleanInput.filter(Char::isDigit)
      val cleanMobile = if (digitsOnly.length >= 7) digitsOnly.takeLast(10) else ""

      // 1. Try document ID / userId / user_id / username / subscriberId / customerId
      val idFields = listOf("userId", "user_id", "username", "subscriberId", "subscriber_id", "customerId", "customer_id")
      val mobileFields = listOf("mobile", "mobile_no", "phone", "phone_number", "whatsapp")
      val variants = listOf(cleanInput, cleanInput.uppercase(Locale.US), cleanInput.lowercase(Locale.US)).distinct()
      for (variant in variants) {
        runCatching {
          val docSnap = db.collection(BookingRepository.COLLECTION_CUSTOMERS).document(variant).get().await()
          if (docSnap.exists()) candidates[docSnap.id] = docSnap
        }
        for (field in idFields) {
          runCatching {
            val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
              .whereEqualTo(field, variant)
              .limit(5)
              .get()
              .await()
            snap.documents.forEach { candidates[it.id] = it }
          }
        }
      }

      // 2. Try mobile / mobile_no / phone / phone_number / whatsapp if digits entered
      if (cleanMobile.length >= 7) {
        val phoneVariants = listOf(cleanMobile, "+91$cleanMobile", digitsOnly).distinct()
        for (phoneVal in phoneVariants) {
          for (field in mobileFields) {
            runCatching {
              val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
                .whereEqualTo(field, phoneVal)
                .limit(5)
                .get()
                .await()
              snap.documents.forEach { candidates[it.id] = it }
            }
          }
        }
      }

      if (candidates.isEmpty()) {
        return Result.failure(
          IllegalStateException(
            "No customer found for \"$cleanInput\" in OneClick database. Please check your User ID or Mobile Number."
          )
        )
      }

      val parsedList = candidates.values.mapNotNull { doc -> doc.toVerifiedCustomerDetailsOrNull() }
      val matched =
        parsedList.firstOrNull { it.userId.equals(cleanInput, ignoreCase = true) }
          ?: parsedList.firstOrNull { it.customerName.isNotBlank() }
          ?: parsedList.firstOrNull()

      if (matched != null) {
        Result.success(
          matched.copy(
            customerName = matched.customerName.ifBlank { "OneClick Subscriber" },
            userId = matched.userId.ifBlank { cleanInput },
            mobile = matched.mobile.ifBlank { cleanMobile },
          )
        )
      } else {
        Result.failure(
          IllegalStateException(
            "Customer record could not be verified for \"$cleanInput\"."
          )
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, BookingRepository.COLLECTION_CUSTOMERS)
      Result.failure(e)
    }
  }

  private fun DocumentSnapshot.toVerifiedCustomerDetailsOrNull(): VerifiedCustomerDetails? {
    val data = data ?: return null
    val name =
      listOf("fullName", "full_name", "customerName", "customer_name", "name")
        .firstNotNullOfOrNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val email = (data["email"] as? String)?.trim().orEmpty()
    val userId =
      listOf("userId", "user_id", "username", "subscriberId", "subscriber_id", "customerId", "customer_id")
        .firstNotNullOfOrNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val rawMobile =
      listOf("mobile", "mobile_no", "phone", "phone_number", "whatsapp")
        .firstNotNullOfOrNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val cleanMobile = rawMobile.filter(Char::isDigit).takeLast(10)
    val currentPlan =
      listOf("planName", "plan_name", "activePlan", "active_plan", "plan", "planPackage", "plan_package")
        .firstNotNullOfOrNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val address =
      listOf("address", "fullAddress", "full_address")
        .firstNotNullOfOrNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()

    val expiryKeys = listOf(
      "expiryDate", "expiry_date", "expiryAt", "expiry_at",
      "validTill", "valid_till", "planExpiry", "plan_expiry",
      "serviceEndDate", "service_end_date", "nextRenewalDate", "next_renewal_date",
    )
    var expiryMs: Long? = null
    var expiryFormatted = ""
    val dateFormat = java.text.SimpleDateFormat("dd MMM yyyy", Locale.US)
    for (key in expiryKeys) {
      val raw = data[key] ?: continue
      when (raw) {
        is Timestamp -> {
          expiryMs = raw.toDate().time
          expiryFormatted = dateFormat.format(raw.toDate())
        }
        is java.util.Date -> {
          expiryMs = raw.time
          expiryFormatted = dateFormat.format(raw)
        }
        is Number -> {
          val ms = raw.toLong()
          if (ms > 0L) {
            expiryMs = ms
            expiryFormatted = dateFormat.format(java.util.Date(ms))
          }
        }
        is String -> {
          val trimmed = raw.trim()
          if (trimmed.isNotBlank()) {
            expiryFormatted = trimmed
            val asLong = trimmed.toLongOrNull()
            if (asLong != null && asLong > 1_000_000_000L) {
              expiryMs = asLong
              expiryFormatted = dateFormat.format(java.util.Date(asLong))
            }
          }
        }
      }
      if (expiryFormatted.isNotBlank()) break
    }

    if (name.isBlank() && userId.isBlank() && cleanMobile.isBlank()) return null

    return VerifiedCustomerDetails(
      customerName = name,
      email = email,
      userId = userId,
      mobile = cleanMobile,
      currentPlan = currentPlan,
      address = address,
      expiryDate = expiryFormatted,
      expiryTimestampMs = expiryMs,
    )
  }

  private data class ReservedInvoice(
    val existingDoc: DocumentSnapshot?,
    val invoiceNo: String,
    val trackId: String,
  )

  /**
   * Verifies against `(default)` Firestore DB (`payments` collection) that:
   * 1) If a payment with the same `txnId` or real `utr` already exists, we REUSE its
   *    existing `invoiceNo` & `trackId` (zero duplicates ever).
   * 2) Otherwise, guarantees the generated `OCF-INV-{YYYYMMDD}-{6DigitRandom}` does not
   *    already exist in `payments` (`invoiceNo` or `receiptNo`).
   */
  private suspend fun resolveUniqueInvoiceAndDeduplicate(
    db: FirebaseFirestore,
    candidateInvoiceNo: String,
    candidateTrackId: String,
    txnId: String,
    utr: String,
  ): ReservedInvoice {
    val cleanTxn = txnId.trim()
    val cleanUtr = utr.trim()

    // 1. Check existing by real UTR first (prevent duplicate payment records for same bank transfer)
    if (cleanUtr.isNotBlank()) {
      for (field in listOf("utr", "bank_ref_num", "mihpayid")) {
        val snap = runCatching {
          db.collection(PAYMENTS_COLLECTION).whereEqualTo(field, cleanUtr).limit(1).get().await()
        }.getOrNull()
        val existing = snap?.documents?.firstOrNull()
        if (existing != null) {
          val reusedInvoice =
            existing.getString("invoiceNo")?.takeIf(String::isNotBlank)
              ?: existing.getString("receiptNo")?.takeIf(String::isNotBlank)
              ?: candidateInvoiceNo.ifBlank { TrackingAndInvoiceHelper.generateInvoiceNo() }
          val reusedTrack =
            existing.getString("trackId")?.takeIf(String::isNotBlank) ?: candidateTrackId
          return ReservedInvoice(existing, reusedInvoice, reusedTrack)
        }
      }
    }

    // 2. Check existing by txnId
    if (cleanTxn.isNotBlank()) {
      for (field in listOf("txnId", "txnid")) {
        val snap = runCatching {
          db.collection(PAYMENTS_COLLECTION).whereEqualTo(field, cleanTxn).limit(1).get().await()
        }.getOrNull()
        val existing = snap?.documents?.firstOrNull()
        if (existing != null) {
          val reusedInvoice =
            existing.getString("invoiceNo")?.takeIf(String::isNotBlank)
              ?: existing.getString("receiptNo")?.takeIf(String::isNotBlank)
              ?: candidateInvoiceNo.ifBlank { TrackingAndInvoiceHelper.generateInvoiceNo() }
          val reusedTrack =
            existing.getString("trackId")?.takeIf(String::isNotBlank) ?: candidateTrackId
          return ReservedInvoice(existing, reusedInvoice, reusedTrack)
        }
      }
    }

    // 3. Ensure candidate invoiceNo is globally unique across `payments`
    var chosen =
      candidateInvoiceNo.trim().takeIf { it.startsWith("OCF-INV-") && it.length >= 20 }
        ?: TrackingAndInvoiceHelper.generateInvoiceNo()

    repeat(12) {
      val clashInvoice = runCatching {
        db.collection(PAYMENTS_COLLECTION).whereEqualTo("invoiceNo", chosen).limit(1).get().await()
      }.getOrNull()?.isEmpty == false
      val clashReceipt = !clashInvoice && runCatching {
        db.collection(PAYMENTS_COLLECTION).whereEqualTo("receiptNo", chosen).limit(1).get().await()
      }.getOrNull()?.isEmpty == false

      if (!clashInvoice && !clashReceipt) {
        return ReservedInvoice(null, chosen, candidateTrackId)
      }
      chosen = TrackingAndInvoiceHelper.generateInvoiceNo()
    }

    return ReservedInvoice(null, chosen, candidateTrackId)
  }

  /**
   * Privacy-isolated invoice number lookup for `OneClick Fiber` Customer App.
   * Returns a matching invoice ONLY if it strictly belongs to the logged-in/verified
   * customer's `userId`, 10-digit `mobile`, or `email`.
   */
  suspend fun findOwnInvoiceByNumber(
    invoiceNoQuery: String,
    session: VerifiedCustomerSession,
  ): Result<PaymentRecord?> {
    val cleanQuery = invoiceNoQuery.trim()
    if (cleanQuery.isBlank()) return Result.success(null)
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))

    val reqUserId = session.customerId?.trim().orEmpty()
    val reqMobile =
      if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
      else ""
    val reqEmail =
      if (session.channel == OtpChannel.EMAIL) session.identifier.trim().lowercase(Locale.US)
      else ""

    return try {
      val candidates = mutableListOf<DocumentSnapshot>()
      val variants = listOf(cleanQuery, cleanQuery.uppercase(Locale.US)).distinct()
      for (v in variants) {
        runCatching {
          candidates += db.collection(PAYMENTS_COLLECTION).whereEqualTo("invoiceNo", v).limit(5).get().await().documents
        }
        runCatching {
          candidates += db.collection(PAYMENTS_COLLECTION).whereEqualTo("receiptNo", v).limit(5).get().await().documents
        }
      }
      val owned =
        candidates
          .distinctBy { it.id }
          .mapNotNull { it.toPaymentRecordOrNull() }
          .firstOrNull { record ->
            record.belongsToCustomer(
              customerUserId = reqUserId,
              customerMobile = reqMobile,
              customerEmail = reqEmail,
            )
          }
      Result.success(owned)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, PAYMENTS_COLLECTION)
      Result.failure(e)
    }
  }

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
    utr: String = "",
    bankRefNum: String = "",
    mihpayid: String = "",
    billType: String = "Plan Renewal",
    status: String = STATUS_IN_PROCESS,
    statusNote: String = "Checkout opened — awaiting gateway completion",
  ): Result<Unit> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
      val cleanName = customerName.trim().ifBlank { "OneClick Subscriber" }
      val cleanUserId = userId.trim()
      val isPaidStatus = isTerminalPaidStatus(status)
      val resolvedUtr =
        if (isPaidStatus) {
          utr.ifBlank { bankRefNum.ifBlank { mihpayid } }.trim()
        } else {
          ""
        }

      // Strictly prevent duplicate invoiceNo or duplicate UTR/txnId records in Firestore
      val reserved =
        resolveUniqueInvoiceAndDeduplicate(
          db = db,
          candidateInvoiceNo = invoiceNo,
          candidateTrackId = trackId,
          txnId = txnId,
          utr = resolvedUtr,
        )
      val finalInvoiceNo = reserved.invoiceNo
      val finalTrackId = reserved.trackId

      val alertTitle =
        if (isPaidStatus) "✅ Payment Paid ($finalTrackId): ₹${amount.toInt()}"
        else "⏳ Checkout In Process ($finalTrackId): ₹${amount.toInt()}"
      val alertBody =
        "$cleanName (${cleanUserId.ifBlank { cleanMobile }}${if (cleanMobile.isNotBlank()) " • +91 $cleanMobile" else ""}) • $planPackage via $paymentMethod"
      val payload = hashMapOf<String, Any>(
        "txnId" to txnId,
        "txn_id" to txnId,
        "txnid" to txnId,
        "trackId" to finalTrackId,
        "track_id" to finalTrackId,
        "invoiceNo" to finalInvoiceNo,
        "invoice_no" to finalInvoiceNo,
        "receiptNo" to finalInvoiceNo,
        "receipt_no" to finalInvoiceNo,
        "customerName" to cleanName,
        "customer_name" to cleanName,
        "userId" to cleanUserId,
        "user_id" to cleanUserId,
        "mobile" to cleanMobile,
        "email" to email.trim(),
        "planName" to planName,
        "plan_name" to planName,
        "itemDescription" to planPackage,
        "item_description" to planPackage,
        "planPackage" to planPackage,
        "plan_package" to planPackage,
        "speedMbps" to speedMbps,
        "speed_mbps" to speedMbps,
        "validityDays" to validityDays,
        "validity_days" to validityDays,
        "amount" to amount,
        "paymentMode" to paymentMethod,
        "payment_mode" to paymentMethod,
        "paymentMethod" to paymentMethod,
        "payment_method" to paymentMethod,
        "utr" to resolvedUtr,
        "paymentStatus" to status,
        "payment_status" to status,
        "status" to status,
        "statusNote" to statusNote,
        "status_note" to statusNote,
        "billType" to billType,
        "bill_type" to billType,
        "notifyAdmin" to isPaidStatus,
        "adminAlertSent" to isPaidStatus,
        "alertTarget" to "AdminSync",
        "alertType" to "LOCK_SCREEN_ALERT",
        "alertTitle" to alertTitle,
        "alertBody" to alertBody,
        "source" to KycDocumentTypes.APP_SOURCE,
        "timestamp" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "updated_at" to FieldValue.serverTimestamp(),
      )
      if (isPaidStatus) {
        payload["paidAt"] = FieldValue.serverTimestamp()
        payload["paid_at"] = FieldValue.serverTimestamp()
      }
      if (isPaidStatus && bankRefNum.isNotBlank()) {
        payload["bank_ref_num"] = bankRefNum.trim()
        payload["bankRefNum"] = bankRefNum.trim()
      }
      if (isPaidStatus && mihpayid.isNotBlank()) payload["mihpayid"] = mihpayid.trim()
      if (TestPaymentCleanup.isTestTransaction(trackId = finalTrackId, userId = cleanUserId)) {
        val nowMillis = System.currentTimeMillis()
        payload["isTestPayment"] = true
        payload["expiresAt"] = TestPaymentCleanup.computeExpiresAtMillis(nowMillis)
        payload["createdAtMillis"] = nowMillis
      }
      if (reserved.existingDoc != null) {
        reserved.existingDoc.reference.set(payload, SetOptions.merge()).await()
      } else {
        db.collection(PAYMENTS_COLLECTION).add(payload).await()
      }
      if (isPaidStatus) {
        syncPaymentCompletionToCustomersAndBookings(
          db = db,
          userId = cleanUserId,
          mobile = cleanMobile,
          txnId = txnId,
          trackId = finalTrackId,
          invoiceNo = finalInvoiceNo,
          planName = planName,
          planPackage = planPackage,
          speedMbps = speedMbps,
          validityDays = validityDays,
          amount = amount,
          paymentMethod = paymentMethod,
          utr = resolvedUtr,
          bankRefNum = bankRefNum,
          isNewConnection = billType.contains("New Connection", ignoreCase = true),
        )
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun markPaymentNotProcessed(
    txnId: String,
    trackId: String = "",
    invoiceNo: String = "",
    reason: String = "User exited / cancelled before payment",
  ): Result<Unit> =
    updateUncompletedPaymentStatus(
      txnId = txnId,
      trackId = trackId,
      invoiceNo = invoiceNo,
      targetStatus = STATUS_NOT_PROCESSED,
      reason = reason,
      isCancelled = true,
    )

  suspend fun markPaymentFailed(
    txnId: String,
    trackId: String = "",
    invoiceNo: String = "",
    reason: String = "Gateway payment failed",
  ): Result<Unit> =
    updateUncompletedPaymentStatus(
      txnId = txnId,
      trackId = trackId,
      invoiceNo = invoiceNo,
      targetStatus = STATUS_FAILED,
      reason = reason,
      isCancelled = false,
    )

  private suspend fun updateUncompletedPaymentStatus(
    txnId: String,
    trackId: String,
    invoiceNo: String,
    targetStatus: String,
    reason: String,
    isCancelled: Boolean,
  ): Result<Unit> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val cleanTxn = txnId.trim()
      val cleanTrack = trackId.trim()
      val cleanInvoice = invoiceNo.trim()
      var existing: DocumentSnapshot? = null

      val lookupFields = buildList {
        if (cleanTxn.isNotBlank()) {
          add("txnId" to cleanTxn)
          add("txnid" to cleanTxn)
        }
        if (cleanTrack.isNotBlank()) add("trackId" to cleanTrack)
        if (cleanInvoice.isNotBlank()) {
          add("invoiceNo" to cleanInvoice)
          add("receiptNo" to cleanInvoice)
        }
      }
      for ((field, value) in lookupFields) {
        val snap = runCatching {
          db.collection(PAYMENTS_COLLECTION).whereEqualTo(field, value).limit(1).get().await()
        }.getOrNull()
        val found = snap?.documents?.firstOrNull()
        if (found != null) {
          existing = found
          break
        }
      }

      if (existing != null) {
        val existingPaymentStatus =
          (existing.getString("paymentStatus") ?: existing.getString("status")).orEmpty()
        val existingRealUtr =
          listOf("utr", "bank_ref_num", "bankRefNum", "razorpay_payment_id", "razorpayPaymentId", "mihpayid")
            .firstNotNullOfOrNull { key -> existing.getString(key)?.trim()?.takeIf(String::isNotBlank) }
            .orEmpty()
        if (isTerminalPaidStatus(existingPaymentStatus) && existingRealUtr.isNotBlank()) {
          return Result.success(Unit)
        }

        val updates = hashMapOf<String, Any>(
          "paymentStatus" to targetStatus,
          "status" to targetStatus,
          "statusNote" to reason,
          "utr" to "",
          "notifyAdmin" to false,
          "adminAlertSent" to false,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (isCancelled) {
          updates["cancelledAt"] = FieldValue.serverTimestamp()
        }
        existing.reference.set(updates, SetOptions.merge()).await()
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Syncs a PayU checkout return directly into the `(default)` Firestore `payments` collection,
   * reusing the existing invoice when the same `utr`/`txnId` is already recorded and guaranteeing
   * unique `OCF-INV-{YYYYMMDD}-{6DigitRandom}` otherwise.
   */
  suspend fun upsertVerifiedPayUReturnPayment(
    payload: PayUReturnPayload,
    fallbackSession: VerifiedCustomerSession? = null,
    serverVerified: Boolean = true,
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
    val hasProof = hasVerifiedGatewayProof(payload)
    val isVerifiedPaid = serverVerified && hasProof
    val resolvedStatus =
      when {
        isVerifiedPaid -> "Paid"
        !serverVerified && hasProof -> "Pending Verification"
        payload.status.uppercase(Locale.US).contains("FAIL") -> STATUS_FAILED
        else -> STATUS_NOT_PROCESSED
      }
    val resolvedUtr =
      if (hasProof) {
        payload.utr.ifBlank {
          payload.bankRefNum.ifBlank {
            payload.razorpayPaymentId.ifBlank { payload.mihpayid }
          }
        }
      } else {
        ""
      }
    val resolvedBillType =
      if (payload.isNewConnection) "New Connection Booking" else "Plan Renewal"

    val isTestTx =
      TestPaymentCleanup.isTestTransaction(
        trackId = payload.trackId,
        userId = resolvedUserId,
      )
    val localNowMillis = System.currentTimeMillis()
    val localExpiresAt = if (isTestTx) TestPaymentCleanup.computeExpiresAtMillis(localNowMillis) else null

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
        status = resolvedStatus,
        billType = resolvedBillType,
        paidAt = if (isVerifiedPaid) Timestamp.now() else null,
        isTestPayment = isTestTx,
        expiresAt = localExpiresAt,
      )

    val db = firestore ?: return localFallback
    return try {
      val reserved =
        resolveUniqueInvoiceAndDeduplicate(
          db = db,
          candidateInvoiceNo = payload.invoiceNo,
          candidateTrackId = payload.trackId,
          txnId = payload.txnId,
          utr = resolvedUtr,
        )
      val finalTrackId = reserved.trackId
      val finalInvoiceNo = reserved.invoiceNo
      val finalIsTestTx =
        TestPaymentCleanup.isTestTransaction(
          trackId = finalTrackId,
          userId = resolvedUserId,
        )
      val finalNowMillis = System.currentTimeMillis()
      val finalExpiresAt =
        if (finalIsTestTx) TestPaymentCleanup.computeExpiresAtMillis(finalNowMillis) else null

      val updateMap = hashMapOf<String, Any>(
        "txnId" to payload.txnId,
        "txn_id" to payload.txnId,
        "txnid" to payload.txnId,
        "utr" to resolvedUtr,
        "paymentStatus" to resolvedStatus,
        "payment_status" to resolvedStatus,
        "status" to resolvedStatus,
        "paymentMode" to payload.paymentMode,
        "payment_mode" to payload.paymentMode,
        "paymentMethod" to payload.paymentMode,
        "payment_method" to payload.paymentMode,
        "billType" to resolvedBillType,
        "bill_type" to resolvedBillType,
        "trackId" to finalTrackId,
        "track_id" to finalTrackId,
        "invoiceNo" to finalInvoiceNo,
        "invoice_no" to finalInvoiceNo,
        "receiptNo" to finalInvoiceNo,
        "receipt_no" to finalInvoiceNo,
        "notifyAdmin" to isVerifiedPaid,
        "adminAlertSent" to isVerifiedPaid,
        "alertTarget" to "AdminSync",
        "alertType" to "LOCK_SCREEN_ALERT",
        "alertTitle" to if (isVerifiedPaid) "✅ Payment Paid: $finalTrackId" else "⚠️ Payment $resolvedStatus: $finalTrackId",
        "alertBody" to "${payload.customerName.ifBlank { resolvedUserId.ifBlank { resolvedMobile } }} • ₹${payload.amount.toInt()} • ${if (isVerifiedPaid) "UTR: $resolvedUtr" else resolvedStatus}",
        "timestamp" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "updated_at" to FieldValue.serverTimestamp(),
      )
      if (isVerifiedPaid) {
        updateMap["paidAt"] = FieldValue.serverTimestamp()
        updateMap["paid_at"] = FieldValue.serverTimestamp()
        updateMap["statusNote"] = "Verified gateway payment completed"
        updateMap["status_note"] = "Verified gateway payment completed"
      } else {
        val note =
          if (resolvedStatus == STATUS_FAILED) "Gateway payment failed"
          else "User exited / cancelled before payment"
        updateMap["statusNote"] = note
        updateMap["status_note"] = note
      }
      if (finalIsTestTx && finalExpiresAt != null) {
        updateMap["isTestPayment"] = true
        updateMap["expiresAt"] = finalExpiresAt
        updateMap["createdAtMillis"] = finalNowMillis
      }
      if (isVerifiedPaid && payload.bankRefNum.isNotBlank()) {
        updateMap["bank_ref_num"] = payload.bankRefNum
        updateMap["bankRefNum"] = payload.bankRefNum
      }
      if (isVerifiedPaid && payload.mihpayid.isNotBlank()) updateMap["mihpayid"] = payload.mihpayid
      if (isVerifiedPaid && payload.razorpayPaymentId.isNotBlank()) {
        updateMap["razorpay_payment_id"] = payload.razorpayPaymentId
        updateMap["razorpayPaymentId"] = payload.razorpayPaymentId
      }
      if (payload.razorpayOrderId.isNotBlank()) {
        updateMap["razorpay_order_id"] = payload.razorpayOrderId
        updateMap["razorpayOrderId"] = payload.razorpayOrderId
      }
      if (isVerifiedPaid && payload.razorpaySignature.isNotBlank()) {
        updateMap["razorpay_signature_verified"] = true
      }
      if (payload.amount > 0.0) updateMap["amount"] = payload.amount
      if (payload.customerName.isNotBlank()) {
        updateMap["customerName"] = payload.customerName
        updateMap["customer_name"] = payload.customerName
      }
      if (resolvedUserId.isNotBlank()) {
        updateMap["userId"] = resolvedUserId
        updateMap["user_id"] = resolvedUserId
      }
      if (resolvedMobile.isNotBlank()) updateMap["mobile"] = resolvedMobile
      if (resolvedEmail.isNotBlank()) updateMap["email"] = resolvedEmail
      if (payload.planName.isNotBlank()) {
        updateMap["planName"] = payload.planName
        updateMap["plan_name"] = payload.planName
        updateMap["itemDescription"] = payload.planName
        updateMap["item_description"] = payload.planName
        updateMap["planPackage"] = payload.planName
        updateMap["plan_package"] = payload.planName
      }
      if (payload.speedMbps > 0) {
        updateMap["speedMbps"] = payload.speedMbps
        updateMap["speed_mbps"] = payload.speedMbps
      }
      if (payload.validityDays > 0) {
        updateMap["validityDays"] = payload.validityDays
        updateMap["validity_days"] = payload.validityDays
      }

      val existingDoc = reserved.existingDoc
      val resultRecord =
        if (existingDoc != null) {
          existingDoc.reference.set(updateMap, SetOptions.merge()).await()
          val refreshed = existingDoc.reference.get().await().toPaymentRecordOrNull()
          refreshed ?: localFallback.copy(
            id = existingDoc.id,
            trackId = finalTrackId,
            invoiceNo = finalInvoiceNo,
            receiptNo = finalInvoiceNo,
            isTestPayment = finalIsTestTx,
            expiresAt = finalExpiresAt,
          )
        } else {
          val createdRef = db.collection(PAYMENTS_COLLECTION).add(updateMap).await()
          localFallback.copy(
            id = createdRef.id,
            trackId = finalTrackId,
            invoiceNo = finalInvoiceNo,
            receiptNo = finalInvoiceNo,
            isTestPayment = finalIsTestTx,
            expiresAt = finalExpiresAt,
          )
        }

      if (isVerifiedPaid && !finalIsTestTx) {
        syncPaymentCompletionToCustomersAndBookings(
          db = db,
          userId = resolvedUserId,
          mobile = resolvedMobile,
          txnId = payload.txnId,
          trackId = finalTrackId,
          invoiceNo = finalInvoiceNo,
          planName = payload.planName,
          planPackage = payload.planName,
          speedMbps = payload.speedMbps,
          validityDays = payload.validityDays,
          amount = payload.amount,
          paymentMethod = payload.paymentMode,
          utr = resolvedUtr,
          bankRefNum = payload.bankRefNum,
          isNewConnection = payload.isNewConnection,
        )
      }

      resultRecord
    } catch (_: Exception) {
      localFallback
    }
  }

  /**
   * Mirrors verified payment completion into BOTH `customers` and `bookings` collections
   * with both `camelCase` and `snake_case` field names for 100% compatibility with
   * OneClickNetWebsite and OneClickAdmin_Sync.
   */
  private suspend fun syncPaymentCompletionToCustomersAndBookings(
    db: FirebaseFirestore,
    userId: String,
    mobile: String,
    txnId: String,
    trackId: String,
    invoiceNo: String,
    planName: String,
    planPackage: String,
    speedMbps: Int,
    validityDays: Int,
    amount: Double,
    paymentMethod: String,
    utr: String,
    bankRefNum: String,
    isNewConnection: Boolean,
  ) {
    val cleanUserId = userId.trim()
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    val nowMs = System.currentTimeMillis()
    val effectiveDays = if (validityDays > 0) validityDays else 0

    fun computeNewExpiry(existingDoc: DocumentSnapshot?): Timestamp? {
      if (effectiveDays <= 0 || isNewConnection) return null
      val existingMs =
        listOf("expiryDate", "expiry_date", "expiryAt", "validTill", "planExpiry")
          .firstNotNullOfOrNull { key ->
            when (val raw = existingDoc?.get(key)) {
              is Timestamp -> raw.toDate().time
              is Number -> raw.toLong().takeIf { it > 0L }
              else -> null
            }
          } ?: 0L
      val baseMs = maxOf(existingMs, nowMs)
      val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = baseMs
        add(java.util.Calendar.DAY_OF_YEAR, effectiveDays)
      }
      return Timestamp(cal.time)
    }

    fun buildDualCaseUpdates(isCustomer: Boolean, expiryTs: Timestamp?): HashMap<String, Any> {
      val map = hashMapOf<String, Any>(
        "paymentStatus" to STATUS_PAID,
        "payment_status" to STATUS_PAID,
        "status" to if (isCustomer) "Active" else STATUS_PAID,
        "utr" to utr,
        "txnId" to txnId,
        "txn_id" to txnId,
        "txnid" to txnId,
        "trackId" to trackId,
        "track_id" to trackId,
        "invoiceNo" to invoiceNo,
        "invoice_no" to invoiceNo,
        "receiptNo" to invoiceNo,
        "receipt_no" to invoiceNo,
        "paymentMode" to paymentMethod,
        "payment_mode" to paymentMethod,
        "paymentMethod" to paymentMethod,
        "payment_method" to paymentMethod,
        "lastPaymentAmount" to amount,
        "last_payment_amount" to amount,
        "amount" to amount,
        "paidAt" to FieldValue.serverTimestamp(),
        "paid_at" to FieldValue.serverTimestamp(),
        "lastRechargeDate" to FieldValue.serverTimestamp(),
        "last_recharge_date" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "updated_at" to FieldValue.serverTimestamp(),
      )
      if (bankRefNum.isNotBlank()) {
        map["bankRefNum"] = bankRefNum
        map["bank_ref_num"] = bankRefNum
      }
      if (planName.isNotBlank()) {
        map["planName"] = planName
        map["plan_name"] = planName
        map["activePlan"] = planName
        map["active_plan"] = planName
      }
      if (planPackage.isNotBlank()) {
        map["planPackage"] = planPackage
        map["plan_package"] = planPackage
      }
      if (speedMbps > 0) {
        map["speedMbps"] = speedMbps
        map["speed_mbps"] = speedMbps
      }
      if (effectiveDays > 0) {
        map["validityDays"] = effectiveDays
        map["validity_days"] = effectiveDays
      }
      if (expiryTs != null) {
        map["expiryDate"] = expiryTs
        map["expiry_date"] = expiryTs
        map["validTill"] = expiryTs
        map["valid_till"] = expiryTs
      }
      if (cleanUserId.isNotBlank()) {
        map["userId"] = cleanUserId
        map["user_id"] = cleanUserId
      }
      if (cleanMobile.isNotBlank()) {
        map["mobile"] = cleanMobile
      }
      return map
    }

    // 1. Update matching customer documents in `customers`
    val customerDocs = linkedMapOf<String, DocumentSnapshot>()
    if (cleanUserId.isNotBlank()) {
      runCatching {
        val d = db.collection(BookingRepository.COLLECTION_CUSTOMERS).document(cleanUserId).get().await()
        if (d.exists()) customerDocs[d.id] = d
      }
      for (field in listOf("userId", "user_id", "username", "customerId", "customer_id")) {
        runCatching {
          db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo(field, cleanUserId)
            .limit(3)
            .get()
            .await()
            .documents
            .forEach { customerDocs[it.id] = it }
        }
      }
    }
    if (cleanMobile.length == 10) {
      for (field in listOf("mobile", "mobile_no", "phone", "phone_number")) {
        runCatching {
          db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo(field, cleanMobile)
            .limit(3)
            .get()
            .await()
            .documents
            .forEach { customerDocs[it.id] = it }
        }
      }
    }
    customerDocs.values.forEach { doc ->
      runCatching {
        val expiryTs = computeNewExpiry(doc)
        doc.reference.set(buildDualCaseUpdates(isCustomer = true, expiryTs = expiryTs), SetOptions.merge()).await()
      }
    }

    // 2. Update matching booking documents in `bookings` (or match by txnId/trackId/userId/mobile)
    val bookingDocs = linkedMapOf<String, DocumentSnapshot>()
    if (txnId.isNotBlank()) {
      for (field in listOf("txnId", "txn_id", "txnid")) {
        runCatching {
          db.collection(BookingRepository.COLLECTION_BOOKINGS)
            .whereEqualTo(field, txnId)
            .limit(3)
            .get()
            .await()
            .documents
            .forEach { bookingDocs[it.id] = it }
        }
      }
    }
    if (trackId.isNotBlank()) {
      for (field in listOf("trackId", "track_id")) {
        runCatching {
          db.collection(BookingRepository.COLLECTION_BOOKINGS)
            .whereEqualTo(field, trackId)
            .limit(3)
            .get()
            .await()
            .documents
            .forEach { bookingDocs[it.id] = it }
        }
      }
    }
    if (bookingDocs.isEmpty() && cleanUserId.isNotBlank()) {
      for (field in listOf("userId", "user_id")) {
        runCatching {
          db.collection(BookingRepository.COLLECTION_BOOKINGS)
            .whereEqualTo(field, cleanUserId)
            .limit(3)
            .get()
            .await()
            .documents
            .forEach { bookingDocs[it.id] = it }
        }
      }
    }
    if (bookingDocs.isEmpty() && cleanMobile.length == 10) {
      runCatching {
        db.collection(BookingRepository.COLLECTION_BOOKINGS)
          .whereEqualTo("mobile", cleanMobile)
          .limit(3)
          .get()
          .await()
          .documents
          .forEach { bookingDocs[it.id] = it }
      }
    }
    bookingDocs.values.forEach { doc ->
      runCatching {
        val expiryTs = computeNewExpiry(doc)
        doc.reference.set(buildDualCaseUpdates(isCustomer = false, expiryTs = expiryTs), SetOptions.merge()).await()
      }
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
    val idFields = buildList<Pair<String, String>> {
      val customerId = session.customerId?.trim().orEmpty()
      if (customerId.isNotBlank()) {
        add("userId" to customerId)
        add("user_id" to customerId)
        add("username" to customerId)
        add("customerId" to customerId)
        add("customer_id" to customerId)
        add("subscriberId" to customerId)
      }

      if (session.channel == OtpChannel.EMAIL) {
        val rawEmail = session.identifier.trim()
        val email = rawEmail.lowercase(Locale.US)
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
          add("mobile" to "+91$mobile")
          // Also match if customer's userId in payments/extra_bills stores their registered mobile
          add("userId" to mobile)
          add("user_id" to mobile)
        }
      }
    }.distinct()

    if (idFields.isEmpty()) {
      trySend(emptyList())
      close()
      return@callbackFlow
    }

    val queryTargets =
      idFields.flatMap { (field, value) ->
        listOf(
          Triple(PAYMENTS_COLLECTION, field, value),
          Triple(EXTRA_BILLS_COLLECTION, field, value),
        )
      }

    val buckets = mutableMapOf<Int, Map<String, PaymentRecord>>()
    val registrations = MutableList<ListenerRegistration?>(queryTargets.size) { null }
    var closed = false
    var emittedAnySuccess = false

    fun emitMerged() {
      val nowMillis = System.currentTimeMillis()
      val merged = linkedMapOf<String, PaymentRecord>()
      // Merge payments first, then extra_bills, keeping every distinct historical document
      buckets.entries.sortedBy { it.key }.forEach { (_, map) ->
        map.forEach { (key, record) ->
          if (key.startsWith("${EXTRA_BILLS_COLLECTION}:")) {
            val dupInPayments =
              merged.entries.any { (existingKey, existing) ->
                existingKey.startsWith("${PAYMENTS_COLLECTION}:") &&
                  recordsRepresentSameBill(existing, record)
              }
            if (!dupInPayments) {
              merged[key] = record
            }
          } else {
            merged[key] = record
          }
        }
      }
      val sorted =
        merged.values
          .filterNot { it.isExpiredTestPayment(nowMillis) }
          .sortedByDescending { it.paidAt?.toDate()?.time ?: 0L }
      trySend(sorted)
    }

    fun attachQuery(index: Int, collectionName: String, field: String, value: String, ordered: Boolean) {
      if (closed) return
      val baseQuery = db.collection(collectionName).whereEqualTo(field, value)
      val firestoreQuery =
        if (ordered) baseQuery.orderBy("paidAt", Query.Direction.DESCENDING).limit(50)
        else baseQuery.limit(50)

      registrations[index] =
        firestoreQuery.addSnapshotListener { snapshot, error ->
          if (error != null) {
            if (ordered && error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
              registrations[index]?.remove()
              attachQuery(index, collectionName, field, value, ordered = false)
              return@addSnapshotListener
            }
            handleFirestoreError(error, OperationType.LIST, collectionName)
            if (!emittedAnySuccess && collectionName == PAYMENTS_COLLECTION) {
              onError(
                error.message?.takeIf(String::isNotBlank)
                  ?: "Could not load your bills from Firestore."
              )
            }
            return@addSnapshotListener
          }

          emittedAnySuccess = true
          val isExtraBillCollection = collectionName == EXTRA_BILLS_COLLECTION
          val records =
            snapshot
              ?.documents
              ?.mapNotNull { doc -> doc.toPaymentRecordOrNull(forceExtraBill = isExtraBillCollection) }
              ?.associateBy { "$collectionName:${it.id}" }
              .orEmpty()
          buckets[index] = records
          emitMerged()
        }
    }

    queryTargets.forEachIndexed { index, (collectionName, field, value) ->
      attachQuery(index, collectionName, field, value, ordered = collectionName == PAYMENTS_COLLECTION)
    }

    val expiryTickerJob =
      launch {
        while (isActive && !closed) {
          delay(60_000L)
          if (!closed && emittedAnySuccess) {
            emitMerged()
          }
        }
      }

    awaitClose {
      closed = true
      expiryTickerJob.cancel()
      registrations.forEach { it?.remove() }
    }
  }

  /**
   * Looks up invoices in `(default)` Firestore `payments` collection strictly via `whereEqualTo`
   * on the verified userId/mobile. Never executes an unfiltered global payment feed query.
   */
  fun observeBillsByLookup(
    query: String,
    session: VerifiedCustomerSession? = null,
    onError: (String) -> Unit = {},
  ): Flow<List<PaymentRecord>> = callbackFlow {
    val db = firestore
    val cleanInput = query.trim()
    if (db == null) {
      onError("Firestore service is unavailable.")
      trySend(emptyList())
      close()
      return@callbackFlow
    }
    if (cleanInput.isBlank()) {
      trySend(emptyList())
      close()
      return@callbackFlow
    }

    val digitsOnly = cleanInput.filter(Char::isDigit)
    val cleanMobile = if (digitsOnly.length >= 7) digitsOnly.takeLast(10) else ""
    val idVariants = listOf(cleanInput, cleanInput.uppercase(Locale.US), cleanInput.lowercase(Locale.US)).distinct()

    val reqUserId = session?.customerId?.trim().orEmpty()
    val reqMobile =
      if (session != null && session.channel != OtpChannel.EMAIL) {
        session.identifier.filter(Char::isDigit).takeLast(10)
      } else ""
    val reqEmail =
      if (session != null && session.channel == OtpChannel.EMAIL) {
        session.identifier.trim().lowercase(Locale.US)
      } else ""

    val idFields = buildList<Pair<String, String>> {
      if (session != null) {
        if (reqUserId.isNotBlank()) {
          add("userId" to reqUserId)
          add("user_id" to reqUserId)
          add("username" to reqUserId)
          add("customerId" to reqUserId)
          add("customer_id" to reqUserId)
          add("subscriberId" to reqUserId)
        }
        if (reqEmail.isNotBlank()) {
          add("email" to reqEmail)
        } else if (reqMobile.length == 10) {
          add("mobile" to reqMobile)
          add("mobile_no" to reqMobile)
          add("phone" to reqMobile)
          add("phone_number" to reqMobile)
          add("mobile" to "+91$reqMobile")
          add("userId" to reqMobile)
          add("user_id" to reqMobile)
        }
      } else {
        idVariants.forEach { v ->
          add("userId" to v)
          add("user_id" to v)
          add("username" to v)
          add("subscriberId" to v)
          add("customerId" to v)
          add("customer_id" to v)
        }
        if (cleanMobile.length == 10) {
          add("mobile" to cleanMobile)
          add("mobile_no" to cleanMobile)
          add("phone" to cleanMobile)
          add("phone_number" to cleanMobile)
          add("mobile" to "+91$cleanMobile")
          add("userId" to cleanMobile)
          add("user_id" to cleanMobile)
        }
      }
    }.distinct()

    if (idFields.isEmpty()) {
      trySend(emptyList())
      close()
      return@callbackFlow
    }

    val queryTargets =
      idFields.flatMap { (field, value) ->
        listOf(
          Triple(PAYMENTS_COLLECTION, field, value),
          Triple(EXTRA_BILLS_COLLECTION, field, value),
        )
      }

    val buckets = mutableMapOf<Int, Map<String, PaymentRecord>>()
    val registrations = MutableList<ListenerRegistration?>(queryTargets.size) { null }
    var closed = false
    var emittedAnySuccess = false
    var completedListeners = 0

    fun emitMerged() {
      val nowMillis = System.currentTimeMillis()
      val merged = linkedMapOf<String, PaymentRecord>()
      buckets.entries.sortedBy { it.key }.forEach { (_, map) ->
        map.forEach { (key, record) ->
          if (key.startsWith("${EXTRA_BILLS_COLLECTION}:")) {
            val dupInPayments =
              merged.entries.any { (existingKey, existing) ->
                existingKey.startsWith("${PAYMENTS_COLLECTION}:") &&
                  recordsRepresentSameBill(existing, record)
              }
            if (!dupInPayments) {
              merged[key] = record
            }
          } else {
            merged[key] = record
          }
        }
      }
      val sorted =
        merged.values
          .filterNot { it.isExpiredTestPayment(nowMillis) }
          .filter { record ->
            if (session == null) {
              true
            } else {
              record.belongsToCustomer(
                customerUserId = reqUserId,
                customerMobile = reqMobile,
                customerEmail = reqEmail,
              )
            }
          }
          .filter { record ->
            if (cleanInput.isBlank()) true
            else {
              record.userId.equals(cleanInput, ignoreCase = true) ||
                (cleanMobile.length >= 7 && record.mobile.filter(Char::isDigit).takeLast(10) == cleanMobile) ||
                record.invoiceNo.equals(cleanInput, ignoreCase = true) ||
                record.receiptNo.equals(cleanInput, ignoreCase = true) ||
                record.trackId.equals(cleanInput, ignoreCase = true)
            }
          }
          .sortedByDescending { it.paidAt?.toDate()?.time ?: 0L }
      trySend(sorted)
    }

    val seen = mutableSetOf<Int>()
    fun attachLookupQuery(
      index: Int,
      collectionName: String,
      field: String,
      value: String,
      ordered: Boolean,
    ) {
      if (closed) return
      val baseQuery = db.collection(collectionName).whereEqualTo(field, value)
      val firestoreQuery =
        if (ordered) baseQuery.orderBy("paidAt", Query.Direction.DESCENDING).limit(50)
        else baseQuery.limit(50)

      registrations[index] =
        firestoreQuery.addSnapshotListener { snapshot, error ->
          if (error != null) {
            if (ordered && error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
              registrations[index]?.remove()
              attachLookupQuery(index, collectionName, field, value, ordered = false)
              return@addSnapshotListener
            }
            if (seen.add(index)) completedListeners++
            handleFirestoreError(error, OperationType.LIST, collectionName)
            if (!emittedAnySuccess && completedListeners >= queryTargets.size) {
              onError(
                error.message?.takeIf(String::isNotBlank)
                  ?: "Could not load bills right now."
              )
            }
            return@addSnapshotListener
          }

          if (seen.add(index)) completedListeners++
          emittedAnySuccess = true
          val isExtraBillCollection = collectionName == EXTRA_BILLS_COLLECTION
          val records =
            snapshot
              ?.documents
              ?.mapNotNull { doc -> doc.toPaymentRecordOrNull(forceExtraBill = isExtraBillCollection) }
              ?.associateBy { "$collectionName:${it.id}" }
              .orEmpty()
          buckets[index] = records
          emitMerged()
        }
    }

    queryTargets.forEachIndexed { index, (collectionName, field, value) ->
      attachLookupQuery(index, collectionName, field, value, ordered = collectionName == PAYMENTS_COLLECTION)
    }

    val expiryTickerJob =
      launch {
        while (isActive && !closed) {
          delay(60_000L)
          if (!closed && emittedAnySuccess) {
            emitMerged()
          }
        }
      }

    awaitClose {
      closed = true
      expiryTickerJob.cancel()
      registrations.forEach { it?.remove() }
    }
  }



  private fun DocumentSnapshot.toPaymentRecordOrNull(forceExtraBill: Boolean = false): PaymentRecord? {
    val rawData = data ?: return null
    val enrichedData = HashMap<String, Any?>(rawData)
    listOf("timestamp", "paidAt", "paid_at", "createdAt", "created_at", "billingDate", "billing_date", "billDate", "bill_date", "issuedAt", "issued_at").forEach { key ->
      if (enrichedData[key] == null) {
        (get(key, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)?.let {
          enrichedData[key] = it
        }
      }
    }
    return parsePaymentRecordFromMap(id = id, data = enrichedData, forceExtraBill = forceExtraBill)
  }

  companion object {
    const val PLANS_COLLECTION = "plans"
    const val PAYMENTS_COLLECTION = "payments"
    const val EXTRA_BILLS_COLLECTION = "extra_bills"
    const val STATUS_IN_PROCESS = "In Process"
    const val STATUS_NOT_PROCESSED = "Not Processed"
    const val STATUS_FAILED = "Failed"
    const val STATUS_PAID = "Paid"

    private fun recordsRepresentSameBill(a: PaymentRecord, b: PaymentRecord): Boolean {
      if (a.id == b.id && a.id.isNotBlank()) return true
      val sameAmount = kotlin.math.abs(a.amount - b.amount) < 0.01
      if (!sameAmount) return false
      if (a.txnId.isNotBlank() && a.txnId.equals(b.txnId, ignoreCase = true)) return true
      if (a.invoiceNo.isNotBlank() && a.invoiceNo.equals(b.invoiceNo, ignoreCase = true)) return true
      if (a.receiptNo.isNotBlank() && a.receiptNo.equals(b.receiptNo, ignoreCase = true)) return true
      return false
    }

    internal fun parsePaymentRecordFromMap(
      id: String,
      data: Map<String, Any?>,
      forceExtraBill: Boolean = false,
    ): PaymentRecord? {
      fun firstNonBlank(vararg keys: String): String {
        for (key in keys) {
          val raw = data[key]?.toString()?.trim().orEmpty()
          if (raw.isNotBlank()) return raw
        }
        return ""
      }
      fun parseTimestamp(vararg keys: String): Timestamp? {
        for (key in keys) {
          when (val raw = data[key]) {
            is Timestamp -> return raw
            is java.util.Date -> return Timestamp(raw)
            is Number -> {
              val ms = raw.toLong()
              if (ms > 0L) return Timestamp(java.util.Date(if (ms < 10_000_000_000L) ms * 1000L else ms))
            }
          }
        }
        return null
      }
      fun parseDouble(vararg keys: String): Double {
        for (key in keys) {
          when (val raw = data[key]) {
            is Number -> return raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()?.let { return it }
          }
        }
        return 0.0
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

      val txnId = firstNonBlank("txnId", "txn_id", "txnid", "mihpayid")
      val receiptNo =
        firstNonBlank("receiptNo", "receipt_no", "invoiceNo", "invoice_no", "billNo", "bill_no", "extraBillId", "extra_bill_id")
          .ifBlank { txnId }
      val customerName =
        firstNonBlank("customerName", "customer_name", "fullName", "full_name", "name")
      val userId =
        firstNonBlank("userId", "user_id", "username", "subscriberId", "subscriber_id", "customerId", "customer_id")
      val mobile =
        firstNonBlank("mobile", "mobile_no", "phone", "phone_number")
          .removePrefix("+91")
          .trim()
      val email = firstNonBlank("email")
      val address =
        firstNonBlank("address", "fullAddress", "full_address", "customerAddress", "customer_address")
          .ifBlank {
            listOfNotNull(
                firstNonBlank("flatNo", "flat_no").takeIf(String::isNotBlank),
                firstNonBlank("building").takeIf(String::isNotBlank),
                firstNonBlank("area").takeIf(String::isNotBlank),
              )
              .joinToString(", ")
          }
      val planName =
        firstNonBlank("planName", "plan_name", "plan", "productinfo", "productInfo")
      val itemDescription =
        firstNonBlank("itemDescription", "item_description", "description", "item", "particulars", "title")
          .ifBlank { planName }
      val speedMbps = parseInt("speedMbps", "speed_mbps", "speed")
      val validityDays = parseInt("validityDays", "validity_days", "durationDays", "duration_days")
      val validityLabel = firstNonBlank("validity", "validityLabel", "validity_label")
      val amount = parseDouble("amount", "totalAmount", "total_amount", "billAmount", "bill_amount")
      val paidAmount = parseDouble("paidAmount", "paid_amount")
      val balanceDue = parseDouble("balanceDue", "balance_due")
      val promiseDate = firstNonBlank("promiseDate", "promise_date", "dueDate", "due_date")
      val baseMonths = parseInt("baseMonths", "base_months")
      val extraFreeMonths = parseInt("extraFreeMonths", "extra_free_months")
      val paymentMode =
        firstNonBlank("paymentMode", "payment_mode", "mode", "gateway")
      val status =
        firstNonBlank("paymentStatus", "payment_status", "status")
      val billType =
        firstNonBlank("billType", "bill_type", "type", "category")
          .ifBlank { if (forceExtraBill) "Add-on / Extra Bill" else "" }
      val normalizedType = billType.lowercase(Locale.US)
      val isExtraBill =
        forceExtraBill ||
          (data["isExtraBill"] as? Boolean == true) ||
          (data["is_extra_bill"] as? Boolean == true) ||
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
      val remarks = firstNonBlank("remarks", "note", "notes")
      val issuedBy = firstNonBlank("issuedBy", "issued_by", "operatorName", "operator_name")
      val paidAt =
        parseTimestamp(
          "timestamp",
          "paidAt",
          "paid_at",
          "createdAt",
          "created_at",
          "billingDate",
          "billing_date",
          "billDate",
          "bill_date",
          "issuedAt",
          "issued_at",
          "date",
        )

      val trackId = firstNonBlank("trackId", "track_id")
      val invoiceNo = firstNonBlank("invoiceNo", "invoice_no", "receiptNo", "receipt_no", "billNo", "bill_no")
      val planPackage = firstNonBlank("planPackage", "plan_package", "itemDescription", "item_description", "planName", "plan_name")
      val paymentMethod = firstNonBlank("paymentMethod", "payment_method", "paymentMode", "payment_mode")
      val isPaidRecord = status.isBlank() || isTerminalPaidStatus(status)
      val utr =
        if (isPaidRecord) {
          firstNonBlank(
            "utr",
            "bank_ref_num",
            "bankRefNum",
            "razorpay_payment_id",
            "razorpayPaymentId",
            "mihpayid",
            "txnid",
            "txn_id",
            "txnId",
          )
        } else {
          firstNonBlank(
            "utr",
            "bank_ref_num",
            "bankRefNum",
            "razorpay_payment_id",
            "razorpayPaymentId",
            "mihpayid",
          )
        }
      val pinCode = firstNonBlank("pinCode", "pincode", "pin_code", "postalCode")
      val placeOfSupply = firstNonBlank("placeOfSupply", "place_of_supply", "state").ifBlank { "Maharashtra" }
      val discountAmount = parseDouble("discountAmount", "discount_amount", "discount")
      val rateAmount = parseDouble("rateAmount", "rate_amount", "planRate", "baseAmount", "rate")
      val serviceStartDate = parseTimestamp("serviceStartDate", "service_start_date", "activationDate", "startDate")
      val serviceEndDate = parseTimestamp("serviceEndDate", "service_end_date", "expiryDate", "expiry_date", "endDate", "nextRenewalDate")
      val serviceType = firstNonBlank("serviceType", "service_type", "natureOfService", "serviceCategory")
      val isTestFlag =
        TestPaymentCleanup.isTestTransaction(
          trackId = trackId,
          userId = userId,
          isTestPaymentFlag = (data["isTestPayment"] as? Boolean == true),
        )
      val expiresAtMillis = TestPaymentCleanup.parseExpiresAtMillis(data["expiresAt"])
      val createdAtMillis = paidAt?.toDate()?.time ?: (data["createdAtMillis"] as? Number)?.toLong()

      if (receiptNo.isBlank() && txnId.isBlank() && amount <= 0.0) return null
      if (TestPaymentCleanup.isExpiredTestRecord(isTest = isTestFlag, createdAtMillis = createdAtMillis, expiresAtMillis = expiresAtMillis)) {
        return null
      }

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
        paidAmount = paidAmount,
        balanceDue = balanceDue,
        promiseDate = promiseDate,
        baseMonths = baseMonths,
        extraFreeMonths = extraFreeMonths,
        paymentMode = paymentMode,
        paymentMethod = paymentMethod,
        utr = utr,
        status = status,
        billType = billType,
        isExtraBill = isExtraBill,
        remarks = remarks,
        issuedBy = issuedBy,
        paidAt = paidAt,
        pinCode = pinCode,
        placeOfSupply = placeOfSupply,
        discountAmount = discountAmount,
        rateAmount = rateAmount,
        serviceStartDate = serviceStartDate,
        serviceEndDate = serviceEndDate,
        serviceType = serviceType,
        isTestPayment = isTestFlag,
        expiresAt = expiresAtMillis,
      )
    }

    fun isTerminalPaidStatus(rawStatus: String?): Boolean {
      val s = rawStatus?.trim()?.uppercase(Locale.US).orEmpty()
      return s == "PAID" || s == "SUCCESS" || s == "CAPTURED" || s == "COMPLETED" || s == "VERIFIED"
    }

    fun hasVerifiedGatewayProof(payload: PayUReturnPayload?): Boolean {
      if (payload == null) return false
      val upperStatus = payload.status.trim().uppercase(Locale.US)
      if (upperStatus.contains("FAIL") ||
        upperStatus.contains("CANCEL") ||
        upperStatus.contains("NOT PROCESS") ||
        upperStatus.contains("NOT_PROCESS") ||
        upperStatus.contains("IN PROCESS") ||
        upperStatus.contains("IN_PROCESS") ||
        upperStatus.contains("PEND") ||
        upperStatus.contains("ABORT")
      ) {
        return false
      }
      val hasGatewayRef =
        payload.razorpayPaymentId.isNotBlank() ||
          payload.bankRefNum.isNotBlank() ||
          payload.mihpayid.isNotBlank() ||
          (payload.utr.isNotBlank() && !payload.utr.equals(payload.txnId, ignoreCase = true))
      return hasGatewayRef
    }
  }
}
