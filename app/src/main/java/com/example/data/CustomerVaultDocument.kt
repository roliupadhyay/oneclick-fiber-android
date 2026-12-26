package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Shared Cloud PDF Document Vault record stored inside `(default)` Firestore DB
 * under `customers/{userId}.documents` and backed by Firebase Storage path
 * `customer_docs/{userId}/{timestamp}_{fileName}`.
 */
@Keep
@IgnoreExtraProperties
data class CustomerVaultDocument(
  val id: String = "",
  val title: String = "",
  val fileName: String = "",
  val fileUrl: String = "",
  val uploadedBy: String = "",
  val uploadedAt: Date? = null,
  val visibleToCustomer: Boolean = true,
  val sourceDocId: String = "",
) {
  val displayTitle: String
    get() = title.trim().ifBlank { fileName.trim().ifBlank { "Customer Document" } }

  val categoryLabel: String
    get() {
      val combined = "$title $fileName".lowercase(Locale.ROOT)
      return when {
        "aadhaar" in combined || "aadhar" in combined || "uid" in combined -> "AADHAAR"
        "pan" in combined -> "PAN"
        "caf" in combined -> "CAF"
        fileName.lowercase(Locale.ROOT).endsWith(".pdf") -> "PDF"
        else -> "DOC"
      }
    }

  val isPdf: Boolean
    get() =
      fileName.lowercase(Locale.ROOT).endsWith(".pdf") ||
        fileUrl.substringBefore('?').lowercase(Locale.ROOT).endsWith(".pdf") ||
        "application/pdf" in title.lowercase(Locale.ROOT)

  val uploaderLabel: String
    get() =
      uploadedBy.trim().ifBlank { "OneClick Support" }
}

/**
 * Combined real-time snapshot of a customer's `customers/{userId}` document
 * including visible PDF Document Vault items.
 */
data class CustomerVaultSnapshot(
  val docId: String = "",
  val userId: String = "",
  val customerName: String = "",
  val mobile: String = "",
  val email: String = "",
  val address: String = "",
  val documents: List<CustomerVaultDocument> = emptyList(),
)

/**
 * Parses and strictly validates customer-visible vault documents from a Firestore
 * `customers/{userId}` document map.
 *
 * Security invariants:
 * - Only accepts documents explicitly marked `visibleToCustomer == true`.
 * - Only accepts `https://` file URLs (rejects `http://`, `javascript:`, `file:`, `data:`).
 * - Deduplicates by `id` (or `fileUrl` fallback) and sorts newest first.
 */
object CustomerVaultParser {
  private val ARRAY_KEYS = listOf("documents", "customerDocs", "kycDocuments", "vaultDocuments")

  fun parseVisibleDocuments(
    sourceDocId: String,
    data: Map<String, Any>,
  ): List<CustomerVaultDocument> {
    val parsedByKey = linkedMapOf<String, CustomerVaultDocument>()

    for (key in ARRAY_KEYS) {
      val rawList = data[key] as? List<*> ?: continue
      rawList.forEachIndexed { index, entry ->
        val map = entry as? Map<*, *> ?: return@forEachIndexed
        val doc = parseSingleEntry(sourceDocId = sourceDocId, fallbackIndex = index, map = map)
          ?: return@forEachIndexed
        val dedupeKey = doc.id.ifBlank { doc.fileUrl }
        val existing = parsedByKey[dedupeKey]
        if (existing == null || (doc.uploadedAt?.time ?: 0L) >= (existing.uploadedAt?.time ?: 0L)) {
          parsedByKey[dedupeKey] = doc
        }
      }
    }

    return parsedByKey.values.sortedByDescending { it.uploadedAt?.time ?: 0L }
  }

  private fun parseSingleEntry(
    sourceDocId: String,
    fallbackIndex: Int,
    map: Map<*, *>,
  ): CustomerVaultDocument? {
    val visible = map["visibleToCustomer"] as? Boolean ?: false
    if (!visible) return null

    val fileUrl =
      ((map["fileUrl"] as? String) ?: (map["url"] as? String) ?: (map["downloadUrl"] as? String))
        ?.trim()
        .orEmpty()
    if (!isSafeHttpsUrl(fileUrl)) return null

    val rawFileName =
      ((map["fileName"] as? String) ?: (map["name"] as? String))
        ?.trim()
        .orEmpty()
    val urlTailName =
      runCatching {
        java.net.URLDecoder.decode(
          fileUrl.substringBefore('?').substringBefore('#').substringAfterLast('/'),
          "UTF-8",
        ).substringAfterLast('/')
      }.getOrDefault("")
    val fileName = rawFileName.ifBlank { urlTailName }.ifBlank { "document_${fallbackIndex + 1}.pdf" }

    val title =
      ((map["title"] as? String) ?: (map["label"] as? String) ?: (map["docType"] as? String))
        ?.trim()
        .orEmpty()
        .ifBlank { fileName }

    val id =
      ((map["id"] as? String) ?: (map["docId"] as? String))
        ?.trim()
        .orEmpty()
        .ifBlank { "${sourceDocId}_${fileUrl.hashCode().toUInt().toString(16)}" }

    val uploadedBy =
      ((map["uploadedBy"] as? String) ?: (map["addedBy"] as? String))
        ?.trim()
        .orEmpty()

    val uploadedAt = parseUploadedDate(map["uploadedAt"] ?: map["createdAt"])

    return CustomerVaultDocument(
      id = id,
      title = title,
      fileName = fileName,
      fileUrl = fileUrl,
      uploadedBy = uploadedBy,
      uploadedAt = uploadedAt,
      visibleToCustomer = true,
      sourceDocId = sourceDocId,
    )
  }

  internal fun isSafeHttpsUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    if (trimmed.length > 2048) return false
    return runCatching {
      val uri = java.net.URI(trimmed)
      uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
  }

  private fun parseUploadedDate(raw: Any?): Date? =
    when (raw) {
      is Timestamp -> raw.toDate()
      is Date -> raw
      is Number -> {
        val v = raw.toLong()
        if (v <= 0L) null else if (v < 10_000_000_000L) Date(v * 1000L) else Date(v)
      }
      is String -> parseIsoDate(raw.trim())
      else -> null
    }

  private fun parseIsoDate(raw: String): Date? {
    if (raw.isBlank()) return null
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd",
      )
    for (pattern in patterns) {
      val parsed =
        runCatching {
          SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
          }.parse(raw)
        }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }
}
