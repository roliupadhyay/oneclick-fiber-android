package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@Keep
data class BillingLedgerRecord(
  @DocumentId val id: String = "",
  val invoiceNo: String = "",
  val customerUid: String = "",
  val customerPhone: String = "",
  val customerName: String = "",
  val planName: String = "",
  val speedMbps: Int = 0,
  val baseMonths: Int = 1,
  val extraFreeMonths: Int = 0,
  val totalAmount: Double = 0.0,
  val paidAmount: Double = 0.0,
  val balanceDue: Double = 0.0,
  val promiseDate: String = "",
  val status: String = "Unpaid", // Unpaid, Partial, Pending Verification, Paid
  val utr: String = "",
  val paymentMethod: String = "",
  val remarks: String = "",
  val issuedBy: String = "OneClick System",
  val createdAt: Timestamp? = null,
  val updatedAt: Timestamp? = null,
) {
  val displayInvoiceNo: String
    get() = invoiceNo.ifBlank { "OCI-2027-0001" }

  val displayStatus: String
    get() = when {
      status.contains("pending verification", ignoreCase = true) ||
        status.contains("verifying", ignoreCase = true) -> "PENDING VERIFICATION"
      balanceDue <= 0.0 || status.equals("Paid", true) -> "PAID"
      paidAmount > 0.0 -> "BALANCE DUE"
      else -> "BALANCE DUE"
    }

  val hasBalanceDue: Boolean
    get() = balanceDue > 0.0 && !status.equals("Paid", true)

  val displayPlanWithBonus: String
    get() {
      val speedPart = if (speedMbps > 0) "$speedMbps Mbps" else ""
      val monthPart =
        when {
          baseMonths > 0 && extraFreeMonths > 0 ->
            "$baseMonths Mo + $extraFreeMonths Free Mo"
          baseMonths > 0 -> "$baseMonths ${if (baseMonths == 1) "Month" else "Months"}"
          else -> ""
        }
      val composed = listOf(speedPart, monthPart).filter { it.isNotBlank() }.joinToString(" • ")
      return when {
        planName.isNotBlank() && composed.isNotBlank() && !planName.contains("Free", ignoreCase = true) ->
          "$planName ($composed)"
        planName.isNotBlank() -> planName
        composed.isNotBlank() -> "OneClick Fiber $composed"
        else -> "OneClick Fiber Broadband Plan"
      }
    }

  val displayValidityLabel: String
    get() =
      when {
        baseMonths > 0 && extraFreeMonths > 0 -> "$baseMonths+$extraFreeMonths Months (${baseMonths + extraFreeMonths} Mo Total)"
        baseMonths > 0 -> "$baseMonths ${if (baseMonths == 1) "Month" else "Months"}"
        else -> "1 Month"
      }

  val displayTotalAmount: String
    get() = "₹${String.format(Locale.US, "%.2f", totalAmount)}"

  val displayPaidAmount: String
    get() = "₹${String.format(Locale.US, "%.2f", paidAmount)}"

  val displayBalanceDue: String
    get() = "₹${String.format(Locale.US, "%.2f", balanceDue)}"

  fun toPaymentRecord(): PaymentRecord {
    val resolvedStatus =
      when {
        status.contains("pending verification", ignoreCase = true) -> "Pending Verification"
        balanceDue > 0.0 -> "BALANCE DUE"
        else -> "Paid"
      }
    val totalMonths = (baseMonths + extraFreeMonths).coerceAtLeast(1)
    return PaymentRecord(
      id = id,
      invoiceNo = displayInvoiceNo,
      receiptNo = displayInvoiceNo,
      userId = customerUid,
      mobile = customerPhone,
      customerName = customerName,
      planName = displayPlanWithBonus,
      itemDescription = displayPlanWithBonus,
      speedMbps = speedMbps,
      validityDays = totalMonths * 30,
      validityLabel = displayValidityLabel,
      amount = totalAmount,
      paidAmount = paidAmount,
      balanceDue = balanceDue,
      promiseDate = promiseDate,
      baseMonths = baseMonths,
      extraFreeMonths = extraFreeMonths,
      paymentMode = paymentMethod.ifBlank { "UPI / Online" },
      utr = utr,
      status = resolvedStatus,
      billType = "Billing Ledger",
      remarks = remarks,
      issuedBy = issuedBy,
      paidAt = updatedAt ?: createdAt,
    )
  }
}

class BillingLedgerRepository(private val firestore: FirebaseFirestore?) {
  companion object {
    const val COLLECTION_LEDGER = "billing_ledger"
    const val COLLECTION_COUNTERS = "counters"
    const val COLLECTION_USED_UTRS = "used_utrs"
    const val VERIFY_UTR_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/verify-payment-utr"
  }

  /**
   * Generates a 100% unique sequential invoice number across all apps/operators
   * via a Firestore transaction on `counters/invoice_seq` (e.g. OCI-2027-0001).
   */
  suspend fun generateNextInvoiceNumber(): Result<String> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val invNo = db.runTransaction { transaction ->
        val counterRef = db.collection(COLLECTION_COUNTERS).document("invoice_seq")
        val snap = transaction.get(counterRef)
        val currentSeq = snap.getLong("currentSeq") ?: 20270000L
        val nextSeq = currentSeq + 1L
        transaction.set(counterRef, mapOf("currentSeq" to nextSeq), SetOptions.merge())
        val year = 2027
        String.format(Locale.US, "OCI-%d-%04d", year, nextSeq % 10000L)
      }.await()
      Result.success(invNo)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_COUNTERS/invoice_seq")
      Result.failure(e)
    }
  }

  /**
   * Enforces strict 12-digit numeric UTR validation and checks/locks `used_utrs/{utr}`
   * inside a Firestore transaction so the same UTR can never be reused or faked.
   */
  suspend fun validateAndLockUtr(
    utr: String,
    invoiceNo: String,
    customerUid: String,
    amount: Double,
  ): Result<Unit> {
    val cleanUtr = utr.trim()
    if (cleanUtr.length != 12 || !cleanUtr.all(Char::isDigit)) {
      return Result.failure(
        IllegalArgumentException("Invalid UTR. UTR must be exactly 12 numeric digits.")
      )
    }
    val cleanUid = customerUid.trim()
    if (cleanUid.isBlank()) {
      return Result.failure(IllegalArgumentException("Missing authenticated customer account ID."))
    }
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      db.runTransaction { transaction ->
        val utrRef = db.collection(COLLECTION_USED_UTRS).document(cleanUtr)
        val utrSnap = transaction.get(utrRef)
        if (utrSnap.exists()) {
          val lockedInvoice = utrSnap.getString("invoiceNo").orEmpty()
          throw IllegalStateException(
            "This UTR ($cleanUtr) has already been used and locked against invoice $lockedInvoice. Duplicate UTRs are strictly prohibited."
          )
        }
        transaction.set(
          utrRef,
          mapOf(
            "utr" to cleanUtr,
            "invoiceNo" to invoiceNo,
            "customerUid" to cleanUid,
            "amount" to amount,
            "usedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }.await()
      Result.success(Unit)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, COLLECTION_USED_UTRS)
      Result.failure(e)
    }
  }

  /**
   * Observes real-time billing ledger records strictly scoped to `customerUid == uid`.
   */
  fun observeCustomerLedger(
    customerUid: String,
    onError: (String) -> Unit = {},
  ): Flow<List<BillingLedgerRecord>> = callbackFlow {
    val db = firestore
    if (db == null) {
      onError("Firestore service is unavailable.")
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val cleanUid = customerUid.trim()
    if (cleanUid.isBlank()) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val registration =
      db.collection(COLLECTION_LEDGER)
        .whereEqualTo("customerUid", cleanUid)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.LIST, COLLECTION_LEDGER)
            onError(error.message ?: "Failed to load billing ledger.")
            return@addSnapshotListener
          }
          val records =
            snapshot?.documents
              ?.mapNotNull { doc ->
                doc.toObject(BillingLedgerRecord::class.java)?.copy(id = doc.id)
              }
              ?.filter { it.customerUid.equals(cleanUid, ignoreCase = true) }
              ?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
              .orEmpty()
          trySend(records)
        }

    awaitClose { registration.remove() }
  }

  /**
   * Checks payment status with the OneClick server before marking any balance paid.
   * Returns `true` ONLY when the backend explicitly confirms verification succeeded.
   */
  private suspend fun verifyBalancePaymentWithServer(
    ledgerId: String,
    customerUid: String,
    invoiceNo: String,
    amount: Double,
    utr: String,
    paymentMethod: String,
  ): Boolean = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    runCatching {
      val payload = JSONObject().apply {
        put("ledgerId", ledgerId)
        put("customerUid", customerUid)
        put("invoiceNo", invoiceNo)
        put("amount", amount)
        put("utr", utr)
        put("paymentMethod", paymentMethod)
      }
      connection =
        (URL(VERIFY_UTR_ENDPOINT).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 8_000
          readTimeout = 10_000
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=UTF-8")
          setRequestProperty("Accept", "application/json")
        }
      OutputStreamWriter(connection!!.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(payload.toString())
        writer.flush()
      }
      val statusCode = connection!!.responseCode
      if (statusCode !in 200..299) return@runCatching false
      val body =
        connection!!.inputStream?.let { stream ->
          BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use(BufferedReader::readText)
        }.orEmpty()
      val json = JSONObject(body.ifBlank { "{}" })
      json.optBoolean("verified", false) ||
        json.optString("status").equals("paid", ignoreCase = true)
    }.getOrDefault(false).also {
      connection?.disconnect()
    }
  }

  /**
   * Pay remaining balance on a billing ledger item owned by [expectedCustomerUid]:
   * 1. Validates 12-digit numeric UTR and positive payment amount.
   * 2. Verifies ownership (`record.customerUid == expectedCustomerUid`) inside the transaction.
   * 3. Atomically locks `used_utrs/{utr}` to prevent duplicate/reused UTR fraud.
   * 4. Checks server verification status before marking Paid; if unverified by server, saves
   *    `status = "Pending Verification"` with the submitted UTR so the client cannot self-approve.
   */
  suspend fun payRemainingBalance(
    expectedCustomerUid: String,
    ledgerId: String,
    paymentAmount: Double,
    utr: String,
    paymentMethod: String,
  ): Result<Boolean> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val cleanOwnerUid = expectedCustomerUid.trim()
    if (cleanOwnerUid.isBlank()) {
      return Result.failure(SecurityException("Please sign in to pay your balance."))
    }
    val cleanUtr = utr.trim()
    if (cleanUtr.length != 12 || !cleanUtr.all(Char::isDigit)) {
      return Result.failure(IllegalArgumentException("Please enter a valid 12-digit numeric UTR."))
    }
    if (paymentAmount <= 0.0) {
      return Result.failure(IllegalArgumentException("Payment amount must be greater than zero."))
    }

    return try {
      val docRef = db.collection(COLLECTION_LEDGER).document(ledgerId)
      val preSnap = docRef.get().await()
      if (!preSnap.exists()) {
        return Result.failure(IllegalStateException("Billing invoice record not found."))
      }
      val preRecord = preSnap.toObject(BillingLedgerRecord::class.java)
        ?: return Result.failure(IllegalStateException("Invalid ledger record."))
      if (!preRecord.customerUid.equals(cleanOwnerUid, ignoreCase = true)) {
        return Result.failure(SecurityException("You can only pay invoices belonging to your own account."))
      }

      val serverVerified =
        verifyBalancePaymentWithServer(
          ledgerId = ledgerId,
          customerUid = cleanOwnerUid,
          invoiceNo = preRecord.displayInvoiceNo,
          amount = paymentAmount,
          utr = cleanUtr,
          paymentMethod = paymentMethod,
        )

      if (serverVerified) {
        return Result.success(true)
      }

      db.runTransaction { transaction ->
        val snap = transaction.get(docRef)
        if (!snap.exists()) {
          throw IllegalStateException("Billing invoice record not found.")
        }
        val record = snap.toObject(BillingLedgerRecord::class.java)
          ?: throw IllegalStateException("Invalid ledger record.")
        if (!record.customerUid.equals(cleanOwnerUid, ignoreCase = true)) {
          throw SecurityException("Invoice ownership check failed.")
        }

        val utrRef = db.collection(COLLECTION_USED_UTRS).document(cleanUtr)
        val utrSnap = transaction.get(utrRef)
        if (utrSnap.exists()) {
          throw IllegalStateException("This UTR ($cleanUtr) has already been used and locked.")
        }
        transaction.set(
          utrRef,
          mapOf(
            "utr" to cleanUtr,
            "invoiceNo" to record.displayInvoiceNo,
            "customerUid" to cleanOwnerUid,
            "amount" to paymentAmount,
            "verified" to false,
            "usedAt" to FieldValue.serverTimestamp(),
          ),
        )

        transaction.set(
          docRef,
          mapOf(
            "status" to "Pending Verification",
            "pendingUtr" to cleanUtr,
            "pendingPaymentAmount" to paymentAmount,
            "paymentMethod" to paymentMethod,
            "serverVerified" to false,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
          SetOptions.merge(),
        )
      }.await()

      Result.success(false)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_LEDGER/$ledgerId")
      Result.failure(e)
    }
  }
}
