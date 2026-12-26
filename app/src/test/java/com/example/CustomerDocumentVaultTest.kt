package com.example

import com.example.data.CustomerVaultParser
import com.example.notifications.NoticeAttachmentDownloader
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CustomerDocumentVaultTest {

  @Test
  fun parseVisibleDocuments_filtersVisibilityAndNonHttpsUrls() {
    val data =
      mapOf<String, Any>(
        "documents" to
          listOf(
            mapOf(
              "id" to "doc_aadhaar",
              "title" to "Aadhaar Card",
              "fileName" to "1735200000_aadhaar.pdf",
              "fileUrl" to "https://firebasestorage.googleapis.com/v0/b/oneclick-internet.appspot.com/o/customer_docs%2Fcust1%2Faadhaar.pdf?alt=media",
              "uploadedBy" to "AdminSync",
              "uploadedAt" to Timestamp(Date(1_735_200_000_000L)),
              "visibleToCustomer" to true,
            ),
            mapOf(
              "id" to "doc_internal",
              "title" to "Internal Note",
              "fileName" to "note.pdf",
              "fileUrl" to "https://firebasestorage.googleapis.com/v0/b/oneclick-internet.appspot.com/o/note.pdf",
              "uploadedBy" to "Operator",
              "uploadedAt" to 1_735_300_000_000L,
              "visibleToCustomer" to false,
            ),
            mapOf(
              "id" to "doc_missing_flag",
              "title" to "Unflagged PDF",
              "fileName" to "unflagged.pdf",
              "fileUrl" to "https://firebasestorage.googleapis.com/v0/b/oneclick-internet.appspot.com/o/unflagged.pdf",
            ),
            mapOf(
              "id" to "doc_http",
              "title" to "Insecure PDF",
              "fileName" to "bad.pdf",
              "fileUrl" to "http://example.com/bad.pdf",
              "visibleToCustomer" to true,
            ),
            mapOf(
              "id" to "doc_js",
              "title" to "Bad Scheme",
              "fileName" to "bad.pdf",
              "fileUrl" to "javascript:alert(1)",
              "visibleToCustomer" to true,
            ),
          )
      )

    val result = CustomerVaultParser.parseVisibleDocuments("cust1", data)
    assertEquals(1, result.size)
    val doc = result.first()
    assertEquals("doc_aadhaar", doc.id)
    assertEquals("AADHAAR", doc.categoryLabel)
    assertTrue(doc.isPdf)
    assertEquals("AdminSync", doc.uploaderLabel)
  }

  @Test
  fun parseVisibleDocuments_deduplicatesAndSortsNewestFirst() {
    val data =
      mapOf<String, Any>(
        "documents" to
          listOf(
            mapOf(
              "id" to "doc_pan",
              "title" to "PAN Card Old",
              "fileName" to "pan_old.pdf",
              "fileUrl" to "https://example.com/pan_old.pdf",
              "uploadedAt" to "2026-12-01T10:00:00Z",
              "visibleToCustomer" to true,
            ),
            mapOf(
              "id" to "doc_pan",
              "title" to "PAN Card New",
              "fileName" to "pan_new.pdf",
              "fileUrl" to "https://example.com/pan_new.pdf",
              "uploadedAt" to "2026-12-20T10:00:00Z",
              "visibleToCustomer" to true,
            ),
            mapOf(
              "id" to "doc_caf",
              "title" to "CAF Form",
              "fileName" to "caf.pdf",
              "fileUrl" to "https://example.com/caf.pdf",
              "uploadedAt" to 1_798_243_200L, // seconds epoch (2026-12-26)
              "visibleToCustomer" to true,
            ),
          )
      )

    val result = CustomerVaultParser.parseVisibleDocuments("cust_2", data)
    assertEquals(2, result.size)
    assertEquals("doc_caf", result[0].id)
    assertEquals("CAF", result[0].categoryLabel)
    assertEquals("doc_pan", result[1].id)
    assertEquals("PAN", result[1].categoryLabel)
    assertEquals("PAN Card New", result[1].title)
  }

  @Test
  fun sanitizeFileName_stripsPathTraversal() {
    val sanitized =
      NoticeAttachmentDownloader.sanitizeFileName(
        attachmentName = "../../evil/dir\\kyc.pdf",
        url = "https://example.com/customer_docs/u1/kyc.pdf",
      )
    assertFalse(sanitized.contains("/"))
    assertFalse(sanitized.contains("\\"))
    assertFalse(sanitized.contains(".."))
    assertTrue(sanitized.endsWith("kyc.pdf"))
  }
}
