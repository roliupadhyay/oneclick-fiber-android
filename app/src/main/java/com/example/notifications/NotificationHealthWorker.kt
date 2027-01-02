package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.auth.SessionStorage
import com.example.data.OneClickLinks
import com.example.firebase.FirebaseProvider
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Query
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.tasks.await

/**
 * Periodic WorkManager health check keeping the high-priority notification channel,
 * FCM topic subscriptions (`all_customers` + `customer_{userId}`), and background
 * notice delivery alive even after app swipe-close or device reboot.
 */
class NotificationHealthWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    return try {
      val context = applicationContext
      NotificationHelper.ensureHighPriorityChannel(context)
      FirebaseProvider.ensureInitialized(context)

      val savedSession = runCatching { SessionStorage.load(context) }.getOrNull()
      val userId =
        savedSession?.customerId?.takeIf { it.isNotBlank() } ?: savedSession?.identifier
      FirebaseProvider.syncCustomerTopics(
        context = context,
        userId = userId,
        forceRetry = true,
      )

      val targetCandidates =
        setOfNotNull(
          savedSession?.customerId?.trim()?.takeIf { it.isNotBlank() },
          savedSession?.identifier?.trim()?.takeIf { it.isNotBlank() },
        )
      checkForNewNoticesWhileClosed(context, targetCandidates)
      Result.success()
    } catch (e: Exception) {
      Log.w(TAG, "Health check skipped safely: ${e.message}")
      Result.retry()
    }
  }

  private suspend fun checkForNewNoticesWhileClosed(
    context: Context,
    targetCandidates: Set<String>,
  ) {
    val db = FirebaseProvider.firestoreOrNull(context) ?: return
    val prefs =
      runCatching { context.getSharedPreferences(HOME_HUB_PREFS, Context.MODE_PRIVATE) }
        .getOrNull() ?: return

    val snapshot =
      runCatching {
        db.collection(OneClickLinks.NOTICES_COLLECTION)
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(50)
          .get()
          .await()
      }.getOrElse {
        runCatching {
          db.collection(OneClickLinks.SERVICE_NOTICES_COLLECTION)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .get()
            .await()
        }.getOrElse {
          runCatching {
            db.collection(OneClickLinks.SERVICE_NOTICES_COLLECTION).limit(50).get().await()
          }.getOrNull()
        }
      } ?: return

    val existingIds =
      runCatching { prefs.getStringSet(KEY_NOTIFIED_NOTICE_IDS, emptySet())?.toMutableSet() }
        .getOrNull() ?: mutableSetOf()

    // First-ever seed: mark existing notices as seen to prevent alert spam
    if (existingIds.isEmpty()) {
      snapshot.documents.forEach { if (it.id.isNotBlank()) existingIds.add(it.id) }
      runCatching {
        prefs.edit().putStringSet(KEY_NOTIFIED_NOTICE_IDS, existingIds).apply()
      }
      return
    }

    val docs =
      snapshot.documents.sortedByDescending { doc ->
        (doc.get("createdAt") as? Timestamp)?.toDate()?.time
          ?: (doc.get("timestamp") as? Timestamp)?.toDate()?.time
          ?: 0L
      }

    var updated = false
    for (doc in docs) {
      if (doc.id.isBlank()) continue
      val statusStr = doc.getString("status")?.trim()?.lowercase().orEmpty()
      val isInactive =
        statusStr in setOf("inactive", "off", "disabled", "deleted", "archived", "hidden", "expired") ||
          doc.getBoolean("active") == false ||
          doc.getBoolean("isActive") == false ||
          doc.getBoolean("enabled") == false ||
          doc.getBoolean("visible") == false
      if (isInactive) {
        NotificationHelper.cancelAlert(context, "notice_${doc.id}")
        if (existingIds.remove(doc.id)) updated = true
        continue
      }
      if (doc.id in existingIds) continue

      val rawTarget =
        listOf("targetUserId", "targetUser", "userId", "subscriberId", "customerId")
          .firstNotNullOfOrNull { key -> doc.getString(key)?.trim()?.takeIf(String::isNotBlank) }
          .orEmpty()
      val isBroadcast =
        rawTarget.isEmpty() ||
          rawTarget.equals("all", ignoreCase = true) ||
          rawTarget.equals("all_customers", ignoreCase = true) ||
          rawTarget.equals("all customers", ignoreCase = true) ||
          rawTarget.equals("broadcast", ignoreCase = true) ||
          rawTarget.equals("everyone", ignoreCase = true)
      if (!isBroadcast) {
        val targetDigits = rawTarget.filter(Char::isDigit).takeLast(10)
        val matches = targetCandidates.any { candidate ->
          val clean = candidate.trim()
          clean.equals(rawTarget, ignoreCase = true) ||
            (targetDigits.length == 10 && clean.filter(Char::isDigit).takeLast(10) == targetDigits)
        }
        if (!matches) continue
      }

      val titleEn = doc.getString("titleEn")?.trim().orEmpty()
      val titleMr = doc.getString("titleMr")?.trim().orEmpty()
      val legacyTitle = doc.getString("title")?.trim().orEmpty()
      val title =
        when {
          titleEn.isNotBlank() && titleMr.isNotBlank() -> "$titleEn | $titleMr"
          titleEn.isNotBlank() -> titleEn
          titleMr.isNotBlank() -> titleMr
          else -> legacyTitle.ifBlank { "OneClick Fiber Alert" }
        }

      val messageEn = doc.getString("messageEn")?.trim().orEmpty()
      val messageMr = doc.getString("messageMr")?.trim().orEmpty()
      val legacyBody =
        doc.getString("body")?.trim().orEmpty()
          .ifBlank { doc.getString("message")?.trim().orEmpty() }
          .ifBlank { doc.getString("description")?.trim().orEmpty() }
      val attachmentName =
        listOf("attachmentName", "fileName", "documentName")
          .firstNotNullOfOrNull { key -> doc.getString(key)?.trim()?.takeIf(String::isNotBlank) }
          .orEmpty()
      val body =
        when {
          messageEn.isNotBlank() && messageMr.isNotBlank() -> "$messageEn\n$messageMr"
          messageEn.isNotBlank() -> messageEn
          messageMr.isNotBlank() -> messageMr
          legacyBody.isNotBlank() -> legacyBody
          attachmentName.isNotBlank() -> "📎 $attachmentName"
          else -> ""
        }

      if (title.isNotBlank() || body.isNotBlank()) {
        NotificationHelper.showHighPriorityAlert(
          context = context,
          title = title,
          body = body.ifBlank { title },
          notificationKey = "notice_${doc.id}",
          wakeScreen = true,
        )
      }
      existingIds.add(doc.id)
      updated = true
    }

    if (updated) {
      val bounded =
        if (existingIds.size > 200) existingIds.toList().takeLast(200).toSet() else existingIds
      runCatching { prefs.edit().putStringSet(KEY_NOTIFIED_NOTICE_IDS, bounded).apply() }
    }
  }

  companion object {
    private const val TAG = "NotificationHealthWkr"
    private const val UNIQUE_WORK_NAME = "oneclick_notification_health_check"
    private const val HOME_HUB_PREFS = "oneclick_home_hub_prefs"
    private const val KEY_NOTIFIED_NOTICE_IDS = "notified_notice_ids"

    fun schedulePeriodicHealthCheck(context: Context) {
      runCatching {
        val appContext = context.applicationContext ?: context
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request =
          PeriodicWorkRequestBuilder<NotificationHealthWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext)
          .enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
          )
      }.onFailure { error ->
        Log.w(TAG, "Unable to schedule periodic health check: ${error.message}")
      }
    }
  }
}
