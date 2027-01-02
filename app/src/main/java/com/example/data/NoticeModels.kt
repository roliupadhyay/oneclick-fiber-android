package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class AppNotice(
  @DocumentId val id: String = "",
  val title: String = "",
  val body: String = "",
  val category: String = "",
  val priority: String = "normal",
  val createdAt: Timestamp? = null,
  val active: Boolean = true,
  val targetUserId: String = "",
  val area: String = "",
  val type: String = "",
  val titleEn: String = "",
  val titleMr: String = "",
  val messageEn: String = "",
  val messageMr: String = "",
  val attachmentUrl: String = "",
  val attachmentName: String = "",
) {
  /** True when the notice carries a valid HTTP/HTTPS attachment URL. */
  val hasAttachment: Boolean
    get() {
      val trimmed = attachmentUrl.trim()
      return trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true)
    }

  /** Clean display filename for an attached PDF, APK, or document. */
  val resolvedAttachmentName: String
    get() =
      if (!hasAttachment) {
        ""
      } else {
        attachmentName.trim().ifBlank {
          attachmentUrl
            .trim()
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('/')
            .takeIf { it.isNotBlank() && it.contains('.') }
            ?: "OneClick_Attachment"
        }
      }

  /** Primary display title preferring explicit English title, falling back cleanly. */
  val displayTitleEn: String
    get() = titleEn.ifBlank { title }.ifBlank { "OneClick Fiber Alert" }

  /** Primary display body preferring explicit English message, falling back cleanly. */
  val displayMessageEn: String
    get() = messageEn.ifBlank { body }

  /** True when the notice carries distinct Marathi copy alongside English. */
  val hasMarathi: Boolean
    get() = titleMr.isNotBlank() || messageMr.isNotBlank()

  /** Combined notification title suitable for lock-screen push alerts. */
  val notificationTitle: String
    get() =
      when {
        titleEn.isNotBlank() && titleMr.isNotBlank() -> "$titleEn | $titleMr"
        titleEn.isNotBlank() -> titleEn
        titleMr.isNotBlank() -> titleMr
        else -> title.ifBlank { "OneClick Fiber Alert" }
      }

  /** Combined notification body suitable for lock-screen push alerts. */
  val notificationBody: String
    get() =
      when {
        messageEn.isNotBlank() && messageMr.isNotBlank() -> "$messageEn\n$messageMr"
        messageEn.isNotBlank() -> messageEn
        messageMr.isNotBlank() -> messageMr
        body.isNotBlank() -> body
        resolvedAttachmentName.isNotBlank() -> "📎 $resolvedAttachmentName"
        else -> ""
      }

  /** Single-line ticker text formatted as "📢 {Area}: {Title} — {Message}" for the Home marquee strip. */
  val marqueeSegmentText: String
    get() {
      val cleanArea = area.trim().ifBlank { "Kalyan East" }
      val cleanTitle = displayTitleEn.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
      val enBody = displayMessageEn.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
      val mrBody = messageMr.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
      val cleanMessage =
        when {
          enBody.isNotBlank() && mrBody.isNotBlank() && !enBody.equals(mrBody, ignoreCase = true) ->
            "$enBody / $mrBody"
          enBody.isNotBlank() -> enBody
          mrBody.isNotBlank() -> mrBody
          resolvedAttachmentName.isNotBlank() -> "📎 $resolvedAttachmentName"
          else -> ""
        }
      return if (cleanMessage.isNotBlank()) {
        "📢 $cleanArea: $cleanTitle — $cleanMessage"
      } else {
        "📢 $cleanArea: $cleanTitle"
      }
    }

  /** Returns true when this notice is targeted at a single customer User ID. */
  val isTargeted: Boolean
    get() = normalizedTargetUserId.isNotEmpty()

  /** Normalized target User ID; empty for All Customers broadcasts. */
  val normalizedTargetUserId: String
    get() {
      val t = targetUserId.trim()
      return if (
        t.isEmpty() ||
          t.equals("all", ignoreCase = true) ||
          t.equals("all_customers", ignoreCase = true) ||
          t.equals("all customers", ignoreCase = true) ||
          t.equals("broadcast", ignoreCase = true) ||
          t.equals("everyone", ignoreCase = true)
      ) {
        ""
      } else {
        t
      }
    }

  /**
   * Returns true if this active notice should be visible to a customer holding [customerIds].
   * Broadcast notices (blank / "all" `targetUserId`) are visible to all customers.
   */
  fun isVisibleTo(customerIds: Set<String>): Boolean {
    if (!active) return false
    val target = normalizedTargetUserId
    if (target.isEmpty()) return true
    val targetDigits = target.filter(Char::isDigit).takeLast(10)
    return customerIds.any { id ->
      val clean = id.trim()
      clean.equals(target, ignoreCase = true) ||
        (targetDigits.length == 10 && clean.filter(Char::isDigit).takeLast(10) == targetDigits)
    }
  }
}

@Keep
@IgnoreExtraProperties
data class AppUpdateConfig(
  val versionCode: Int = 0,
  val versionLabel: String = "",
  val apkUrl: String = "",
  val releaseNotes: String = "",
  val updatedAt: Timestamp? = null,
  val buildNumber: Int = 0,
) {
  /** Monotonic effective version code using `maxOf(versionCode, 100 + buildNumber)`. */
  val effectiveVersionCode: Int
    get() = NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(versionCode, buildNumber)
}

@Keep
@IgnoreExtraProperties
data class PromoBannerConfig(
  val imageUrl: String = "",
  val active: Boolean = false,
  val actionType: String = ACTION_BOOK_CONNECTION,
) {
  /** True only when the operator activated a remote banner with a valid HTTP/HTTPS poster URL. */
  val shouldUseRemotePoster: Boolean
    get() {
      val trimmed = imageUrl.trim()
      return active &&
        (trimmed.startsWith("https://", ignoreCase = true) ||
          trimmed.startsWith("http://", ignoreCase = true))
    }

  companion object {
    const val ACTION_BOOK_CONNECTION = "BOOK_CONNECTION"
  }
}

object OneClickLinks {
  const val APP_UPDATE_API_URL =
    "https://oneclickinternetbroadbandservices.com/api/app-update?app=customer"
  const val DEFAULT_APK_UPDATE_URL =
    "https://github.com/roliupadhyay/oneclick-fiber-android/releases/latest/download/OneClickFiber-latest.apk"
  const val GITHUB_LATEST_RELEASE_API =
    "https://api.github.com/repos/roliupadhyay/oneclick-fiber-android/releases/latest"
  const val SUPPORT_WHATSAPP_NUMBER = "917208749934"
  const val SUPPORT_PHONE_RAW = "7208749934"
  const val SUPPORT_WHATSAPP_DISPLAY = "+91 7208749934"
  const val SUPPORT_EMAIL = "support@oneclickinternetbroadbandservices.com"
  const val SUPPORT_WHATSAPP_PREFILL = "Hello OneClick Internet Broadband, I need support."
  const val SUPPORT_EMAIL_SUBJECT = "OneClick Fiber Support Request"
  const val FCM_TOPIC_ALL_CUSTOMERS = "all_customers"
  const val GOOGLE_REVIEWS_URL = "https://share.google/aIKSZfDkHM8kPh8c7"
  const val WEBSITE_URL = "https://oneclickinternetbroadbandservices.com"
  const val UPDATE_CONFIG_COLLECTION = "app_config"
  const val UPDATE_CONFIG_FALLBACK_DOCUMENT = "android_update"
  const val UPDATE_CONFIG_DOCUMENT = "customer_android_update"
  const val PROMO_BANNERS_DOCUMENT = "promo_banners"
  const val NOTICES_COLLECTION = "notices"
  const val SERVICE_NOTICES_COLLECTION = "service_notices"
}
