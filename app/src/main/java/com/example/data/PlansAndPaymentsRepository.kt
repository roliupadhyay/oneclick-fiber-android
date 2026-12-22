package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class PlansAndPaymentsRepository(private val firestore: FirebaseFirestore) {

  fun observeRemotePlans(): Flow<List<FiberPlan>> = callbackFlow {
    val registration =
      firestore
        .collection(PLANS_COLLECTION)
        .limit(100)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.LIST, PLANS_COLLECTION)
            trySend(emptyList())
            return@addSnapshotListener
          }
          val plans =
            snapshot?.documents?.mapNotNull { doc -> doc.toFiberPlanOrNull() }.orEmpty()
          trySend(plans)
        }
    awaitClose { registration.remove() }
  }

  suspend fun searchPayments(rawQuery: String): Result<List<PaymentRecord>> {
    val query = rawQuery.trim()
    if (query.isBlank()) return Result.success(emptyList())

    val digitsOnly = query.filter(Char::isDigit).takeLast(10)
    val isIndianMobile = digitsOnly.length == 10 && digitsOnly.matches(Regex("^[6-9][0-9]{9}$"))

    return try {
      val matches = linkedMapOf<String, PaymentRecord>()

      val lookups = mutableListOf<Pair<String, String>>()
      lookups.add("txnId" to query)
      lookups.add("txnid" to query)
      lookups.add("receiptNo" to query)
      lookups.add("mihpayid" to query)
      lookups.add("userId" to query)
      lookups.add("username" to query)
      if (isIndianMobile) {
        lookups.add("mobile" to digitsOnly)
        lookups.add("phone" to digitsOnly)
        lookups.add("mobile" to "+91$digitsOnly")
      }

      var lastPermissionError: Exception? = null
      for ((field, value) in lookups) {
        try {
          val snap =
            firestore
              .collection(PAYMENTS_COLLECTION)
              .whereEqualTo(field, value)
              .limit(20)
              .get()
              .await()
          snap.documents.forEach { doc ->
            doc.toPaymentRecordOrNull()?.let { matches[doc.id] = it }
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.LIST, PAYMENTS_COLLECTION)
          lastPermissionError = e
        }
      }

      if (matches.isEmpty() && lastPermissionError != null) {
        Result.failure(lastPermissionError)
      } else {
        Result.success(
          matches.values.sortedByDescending { it.paidAt?.toDate()?.time ?: 0L }
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, PAYMENTS_COLLECTION)
      Result.failure(e)
    }
  }

  private fun DocumentSnapshot.toFiberPlanOrNull(): FiberPlan? {
    val data = data ?: return null
    val speed =
      (data["speedMbps"] as? Number)?.toInt()
        ?: (data["speed"] as? Number)?.toInt()
        ?: 0
    val days =
      (data["durationDays"] as? Number)?.toInt()
        ?: (data["validityDays"] as? Number)?.toInt()
        ?: (data["days"] as? Number)?.toInt()
        ?: 0
    val price =
      (data["priceInr"] as? Number)?.toInt()
        ?: (data["price"] as? Number)?.toInt()
        ?: (data["amount"] as? Number)?.toInt()
    if (speed <= 0 || days <= 0 || price == null || price <= 0) return null

    val isPopular = data["popular"] as? Boolean ?: false
    val dataPolicy = (data["dataPolicy"] as? String)?.trim().orEmpty().ifBlank { "Unlimited Data" }
    val taxNote =
      (data["taxNote"] as? String)?.trim().orEmpty().ifBlank { "Final Price • No Extra GST" }
    val rawHighlights =
      (data["highlights"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()

    return FiberPlan(
      id = id,
      speedMbps = speed,
      durationDays = days,
      priceInr = price,
      isPopular = isPopular,
      dataPolicy = dataPolicy,
      taxNote = taxNote,
      highlights =
        rawHighlights.ifEmpty {
          listOf(
            "True FTTH Fiber • $dataPolicy",
            taxNote,
            "Free standard installation & router terms as per plan",
          )
        },
    )
  }

  private fun DocumentSnapshot.toPaymentRecordOrNull(): PaymentRecord? {
    val data = data ?: return null
    val txnId =
      ((data["txnId"] as? String) ?: (data["txnid"] as? String) ?: (data["mihpayid"] as? String))
        ?.trim()
        .orEmpty()
    val receiptNo =
      ((data["receiptNo"] as? String) ?: (data["invoiceNo"] as? String) ?: txnId)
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
    val planName =
      ((data["planName"] as? String) ?: (data["plan"] as? String) ?: (data["productinfo"] as? String))
        ?.trim()
        .orEmpty()
    val speedMbps = (data["speedMbps"] as? Number)?.toInt() ?: (data["speed"] as? Number)?.toInt() ?: 0
    val validityDays =
      (data["validityDays"] as? Number)?.toInt() ?: (data["durationDays"] as? Number)?.toInt() ?: 0
    val amount =
      (data["amount"] as? Number)?.toDouble()
        ?: (data["amount"] as? String)?.toDoubleOrNull()
        ?: 0.0
    val paymentMode =
      ((data["paymentMode"] as? String) ?: (data["mode"] as? String) ?: (data["gateway"] as? String))
        ?.trim()
        .orEmpty()
    val status = (data["status"] as? String)?.trim().orEmpty()
    val paidAt =
      (get("paidAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)

    if (receiptNo.isBlank() && txnId.isBlank() && amount <= 0.0) return null

    return PaymentRecord(
      id = id,
      receiptNo = receiptNo,
      txnId = txnId,
      customerName = customerName,
      userId = userId,
      mobile = mobile,
      planName = planName,
      speedMbps = speedMbps,
      validityDays = validityDays,
      amount = amount,
      paymentMode = paymentMode,
      status = status,
      paidAt = paidAt,
    )
  }

  companion object {
    const val PLANS_COLLECTION = "plans"
    const val PAYMENTS_COLLECTION = "payments"
  }
}
