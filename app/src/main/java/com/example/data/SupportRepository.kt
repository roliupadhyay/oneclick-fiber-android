package com.example.data

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

object SupportCategories {
  val OPTIONS =
    listOf(
      "No Internet",
      "LOS Red Light",
      "Slow Speed",
      "Frequent Disconnection",
      "Billing / Payment",
      "Other Issue",
    )
}

class SupportRepository(
  private val firestore: FirebaseFirestore?,
  private val activityRepository: ActivityAndServiceRepository? = null,
) {

  suspend fun createSupportTicket(
    session: VerifiedCustomerSession,
    customerName: String,
    mobile: String,
    category: String,
    description: String,
  ): Result<String> {
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val cleanMobile =
      mobile.filter(Char::isDigit).takeLast(10).ifBlank {
        if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
        else ""
      }
    val cleanEmail = if (session.channel == OtpChannel.EMAIL) session.identifier.trim() else ""
    val cleanUserId = session.customerId?.trim().orEmpty()
    val ticketNo = "TKT-${System.currentTimeMillis().toString().takeLast(6)}-${Random.nextInt(100, 999)}"

    return try {
      val payload =
        hashMapOf<String, Any>(
          "ticketNo" to ticketNo,
          "category" to category.trim(),
          "description" to description.trim(),
          "customerName" to customerName.trim(),
          "userId" to cleanUserId,
          "mobile" to cleanMobile,
          "email" to cleanEmail,
          "status" to "Open",
          "source" to KycDocumentTypes.APP_SOURCE,
          "timestamp" to FieldValue.serverTimestamp(),
        )
      val ref = db.collection(TICKETS_COLLECTION).add(payload).await()

      activityRepository?.logActivity(
        type = TYPE_SUPPORT_TICKET,
        customerName = customerName,
        userId = cleanUserId,
        mobile = cleanMobile,
        email = cleanEmail,
        details = "$ticketNo ($category): ${description.trim().take(100)}",
        status = "Open",
      )
      Result.success(ticketNo.ifBlank { ref.id })
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, TICKETS_COLLECTION)
      Result.failure(e)
    }
  }

  fun observeMyTickets(session: VerifiedCustomerSession): Flow<List<SupportTicket>> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(emptyList())
        awaitClose {}
        return@callbackFlow
      }

      val filters = buildList<Pair<String, String>> {
        val cid = session.customerId?.trim().orEmpty()
        if (cid.isNotBlank()) add("userId" to cid)
        if (session.channel == OtpChannel.EMAIL) {
          val email = session.identifier.trim().lowercase(Locale.US)
          if (email.isNotBlank()) add("email" to email)
        } else {
          val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
          if (mobile.length == 10) add("mobile" to mobile)
        }
      }.distinct()

      if (filters.isEmpty()) {
        trySend(emptyList())
        awaitClose {}
        return@callbackFlow
      }

      val buckets = mutableMapOf<Int, Map<String, SupportTicket>>()
      val registrations = mutableListOf<ListenerRegistration>()

      filters.forEachIndexed { idx, (field, value) ->
        val reg =
          db.collection(TICKETS_COLLECTION)
            .whereEqualTo(field, value)
            .limit(40)
            .addSnapshotListener { snapshot, error ->
              if (error != null) {
                handleFirestoreError(error, OperationType.LIST, TICKETS_COLLECTION)
                trySend(emptyList())
                return@addSnapshotListener
              }
              val items =
                snapshot?.documents?.mapNotNull { it.toSupportTicketOrNull() }
                  ?.associateBy { it.id }
                  .orEmpty()
              buckets[idx] = items
              val merged = linkedMapOf<String, SupportTicket>()
              buckets.values.forEach { merged.putAll(it) }
              trySend(merged.values.sortedByDescending { it.timestamp?.toDate()?.time ?: 0L })
            }
        registrations.add(reg)
      }

      awaitClose { registrations.forEach { it.remove() } }
    }

  private fun DocumentSnapshot.toSupportTicketOrNull(): SupportTicket? {
    val data = data ?: return null
    val category = (data["category"] as? String)?.trim().orEmpty()
    val description = (data["description"] as? String)?.trim().orEmpty()
    if (category.isBlank() && description.isBlank()) return null

    return SupportTicket(
      id = id,
      ticketNo = (data["ticketNo"] as? String)?.trim().orEmpty().ifBlank { id.take(8).uppercase(Locale.US) },
      category = category.ifBlank { "Support Issue" },
      description = description,
      customerName = (data["customerName"] as? String)?.trim().orEmpty(),
      userId = (data["userId"] as? String)?.trim().orEmpty(),
      mobile = (data["mobile"] as? String)?.trim().orEmpty(),
      email = (data["email"] as? String)?.trim().orEmpty(),
      status = (data["status"] as? String)?.trim().orEmpty().ifBlank { "Open" },
      technicianNote = ((data["technicianNote"] as? String) ?: (data["remark"] as? String)).orEmpty().trim(),
      timestamp = get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp,
    )
  }

  companion object {
    const val TICKETS_COLLECTION = "support_tickets"
    const val TYPE_SUPPORT_TICKET = "SUPPORT_TICKET"
    const val TYPE_REFERRAL_SHARED = "REFERRAL_SHARED"
  }
}
