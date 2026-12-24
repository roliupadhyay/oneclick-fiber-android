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

data class SupportTicketCreatedResult(
  val ticketNo: String,
  val completionOtp: String,
  val trackId: String = "",
  val invoiceNo: String = "",
)

class SupportRepository(
  private val firestore: FirebaseFirestore?,
  private val activityRepository: ActivityAndServiceRepository? = null,
) {

  suspend fun createSupportTicket(
    session: VerifiedCustomerSession?,
    customerName: String,
    mobile: String,
    category: String,
    description: String,
  ): Result<SupportTicketCreatedResult> {
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val cleanMobile =
      mobile.filter(Char::isDigit).takeLast(10).ifBlank {
        if (session != null && session.channel != OtpChannel.EMAIL) {
          session.identifier.filter(Char::isDigit).takeLast(10)
        } else {
          ""
        }
      }
    val cleanEmail =
      if (session?.channel == OtpChannel.EMAIL) session.identifier.trim() else ""
    val cleanUserId = session?.customerId?.trim().orEmpty()
    val ticketNo = "TKT-${System.currentTimeMillis().toString().takeLast(6)}-${Random.nextInt(100, 999)}"
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_COMP)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()
    val completionOtp = TechnicianTrackingHelper.generateCompletionOtp()

    return try {
      val payload =
        hashMapOf<String, Any>(
          "ticketNo" to ticketNo,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "category" to category.trim(),
          "description" to description.trim(),
          "customerName" to customerName.trim(),
          "userId" to cleanUserId,
          "mobile" to cleanMobile,
          "email" to cleanEmail,
          "status" to "Open",
          "technicianStatus" to ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
          "completionOtp" to completionOtp,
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
      Result.success(
        SupportTicketCreatedResult(
          ticketNo = ticketNo.ifBlank { ref.id },
          completionOtp = completionOtp,
          trackId = trackId,
          invoiceNo = invoiceNo,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, TICKETS_COLLECTION)
      Result.failure(e)
    }
  }

  /**
   * 1-tap instant complaint ticket from the Home Screen 2-step Self-Check card.
   * Writes directly to `(default)` Firestore `tickets` collection (project `oneclick-internet`)
   * with `COMP/XXXXX` Track ID, 4-digit Safe Closure OTP, and `OneClickAdmin_Sync` lock-screen alert flags.
   */
  suspend fun createInstantComplaintTicket(
    session: VerifiedCustomerSession?,
    customerName: String,
    userId: String,
    mobile: String,
    email: String,
    category: String,
    description: String,
    priority: String = "High",
  ): Result<SupportTicketCreatedResult> {
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val cleanMobile =
      mobile.filter(Char::isDigit).takeLast(10).ifBlank {
        if (session != null && session.channel != OtpChannel.EMAIL) {
          session.identifier.filter(Char::isDigit).takeLast(10)
        } else {
          ""
        }
      }
    val cleanEmail =
      email.trim().ifBlank {
        if (session?.channel == OtpChannel.EMAIL) session.identifier.trim() else ""
      }
    val cleanUserId = userId.trim().ifBlank { session?.customerId?.trim().orEmpty() }
    val resolvedName =
      customerName.trim().ifBlank {
        cleanUserId.ifBlank {
          cleanMobile.takeIf { it.isNotBlank() }?.let { "Subscriber $it" } ?: "OneClick Subscriber"
        }
      }
    val ticketNo = "TKT-${System.currentTimeMillis().toString().takeLast(6)}-${Random.nextInt(100, 999)}"
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_COMP)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()
    val completionOtp = TechnicianTrackingHelper.generateCompletionOtp()

    val alertTitle = "🚨 $priority Complaint: $category ($trackId)"
    val alertBody =
      "$resolvedName${if (cleanMobile.isNotBlank()) " • $cleanMobile" else ""} reported $category. Safe Closure OTP: $completionOtp"

    return try {
      val payload =
        hashMapOf<String, Any>(
          "ticketNo" to ticketNo,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "category" to category.trim(),
          "issueType" to category.trim(),
          "description" to description.trim(),
          "priority" to priority,
          "customerName" to resolvedName,
          "userId" to cleanUserId,
          "mobile" to cleanMobile,
          "email" to cleanEmail,
          "status" to "Open",
          "technicianStatus" to ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
          "completionOtp" to completionOtp,
          "safeClosureOtp" to completionOtp,
          "notifyAdmin" to true,
          "adminAlertSent" to true,
          "alertTarget" to "AdminSync",
          "alertType" to "LOCK_SCREEN_ALERT",
          "alertTitle" to alertTitle,
          "alertBody" to alertBody,
          "source" to KycDocumentTypes.APP_SOURCE,
          "selfCheckCompleted" to true,
          "timestamp" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      val ref = db.collection(LEGACY_TICKETS_COLLECTION).add(payload).await()

      activityRepository?.logActivity(
        type = TYPE_SUPPORT_TICKET,
        customerName = resolvedName,
        userId = cleanUserId,
        mobile = cleanMobile,
        email = cleanEmail,
        details = "[ADMINSYNC ALERT] $trackId ($category) • Safe Closure OTP: $completionOtp • ${description.trim().take(120)}",
        status = "Open",
      )

      Result.success(
        SupportTicketCreatedResult(
          ticketNo = ticketNo.ifBlank { ref.id },
          completionOtp = completionOtp,
          trackId = trackId,
          invoiceNo = invoiceNo,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, LEGACY_TICKETS_COLLECTION)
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

      val collections = listOf(TICKETS_COLLECTION, LEGACY_TICKETS_COLLECTION)
      val buckets = mutableMapOf<String, Map<String, SupportTicket>>()
      val registrations = mutableListOf<ListenerRegistration>()

      collections.forEach { collectionName ->
        filters.forEach { (field, value) ->
          val key = "$collectionName:$field:$value"
          val reg =
            db.collection(collectionName)
              .whereEqualTo(field, value)
              .limit(40)
              .addSnapshotListener { snapshot, error ->
                if (error != null) {
                  handleFirestoreError(error, OperationType.LIST, collectionName)
                  return@addSnapshotListener
                }
                val items =
                  snapshot?.documents?.mapNotNull { it.toSupportTicketOrNull() }
                    ?.associateBy { "${collectionName}_${it.id}" }
                    .orEmpty()
                buckets[key] = items
                val merged = linkedMapOf<String, SupportTicket>()
                buckets.values.forEach { merged.putAll(it) }
                trySend(
                  merged.values
                    .distinctBy { it.ticketNo.ifBlank { it.id } }
                    .sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                )
              }
          registrations.add(reg)
        }
      }

      awaitClose { registrations.forEach { it.remove() } }
    }

  private fun DocumentSnapshot.toSupportTicketOrNull(): SupportTicket? {
    val data = data ?: return null
    val category = (data["category"] as? String)?.trim().orEmpty()
    val description = (data["description"] as? String)?.trim().orEmpty()
    if (category.isBlank() && description.isBlank()) return null

    val techName =
      ((data["technicianName"] as? String) ?: (data["assignedTechnician"] as? String))
        ?.trim()
        .orEmpty()
    val techStatus =
      (data["technicianStatus"] as? String)?.trim().orEmpty().ifBlank {
        ConnectionBooking.STATUS_AWAITING_TECHNICIAN
      }
    val completionOtp =
      ((data["completionOtp"] as? String) ?: (data["completionOtp"] as? Number)?.toString())
        ?.trim()
        .orEmpty()

    return SupportTicket(
      id = id,
      ticketNo = (data["ticketNo"] as? String)?.trim().orEmpty().ifBlank { id.take(8).uppercase(Locale.US) },
      trackId = (data["trackId"] as? String)?.trim().orEmpty().ifBlank { "COMP/${id.takeLast(5).uppercase(Locale.US)}" },
      invoiceNo = (data["invoiceNo"] as? String)?.trim().orEmpty().ifBlank { "OCF-INV-${id.takeLast(6).uppercase(Locale.US)}" },
      category = category.ifBlank { "Support Issue" },
      description = description,
      customerName = (data["customerName"] as? String)?.trim().orEmpty(),
      userId = (data["userId"] as? String)?.trim().orEmpty(),
      mobile = (data["mobile"] as? String)?.trim().orEmpty(),
      email = (data["email"] as? String)?.trim().orEmpty(),
      status = (data["status"] as? String)?.trim().orEmpty().ifBlank { "Open" },
      technicianStatus = techStatus,
      technicianName = techName,
      technicianPhone = (data["technicianPhone"] as? String)?.trim().orEmpty(),
      technicianNote = ((data["technicianNote"] as? String) ?: (data["remark"] as? String)).orEmpty().trim(),
      completionOtp = completionOtp,
      timestamp = get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp,
    )
  }

  companion object {
    const val TICKETS_COLLECTION = "support_tickets"
    const val LEGACY_TICKETS_COLLECTION = "tickets"
    const val TYPE_SUPPORT_TICKET = "SUPPORT_TICKET"
    const val TYPE_REFERRAL_SHARED = "REFERRAL_SHARED"
  }
}
