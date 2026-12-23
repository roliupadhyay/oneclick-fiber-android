package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
  @DocumentId val id: String = "",
  val receiptNo: String = "",
  val txnId: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val planPackage: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val email: String = "",
  val address: String = "",
  val planName: String = "",
  val itemDescription: String = "",
  val speedMbps: Int = 0,
  val validityDays: Int = 0,
  val validityLabel: String = "",
  val amount: Double = 0.0,
  val paymentMode: String = "",
  val paymentMethod: String = "",
  val utr: String = "",
  val status: String = "",
  val billType: String = "",
  val isExtraBill: Boolean = false,
  val remarks: String = "",
  val issuedBy: String = "",
  val paidAt: Timestamp? = null,
) {
  val displayTrackId: String
    get() = trackId.ifBlank { "RENEW/${String.format(Locale.US, "%05d", Math.abs(id.hashCode()) % 90000 + 10000)}" }

  val displayInvoiceNo: String
    get() = invoiceNo.ifBlank { "OCF-INV-${String.format(Locale.US, "%06d", Math.abs(id.hashCode()) % 900000 + 100000)}" }

  val displayReceiptId: String
    get() = displayInvoiceNo.ifBlank { receiptNo.ifBlank { txnId.ifBlank { id } } }

  val displayAmountFormatted: String
    get() =
      if (amount % 1.0 == 0.0) {
        "₹${amount.toLong()}.00"
      } else {
        "₹${String.format(Locale.US, "%.2f", amount)}"
      }

  val displayItemDescription: String
    get() =
      itemDescription.ifBlank {
        planName.ifBlank {
          if (speedMbps > 0) "$speedMbps Mbps Unlimited Fiber Broadband"
          else if (isExtraBill) "Broadband Service / Add-on Charge"
          else "OneClick Fiber Broadband Plan"
        }
      }

  val displayValidity: String
    get() =
      when {
        validityLabel.isNotBlank() -> validityLabel.trim()
        validityDays > 0 -> "$validityDays Days"
        isExtraBill -> "One-Time Charge"
        else -> "Standard Billing Cycle"
      }

  val displayPlanAndValidity: String
    get() {
      val base = displayItemDescription
      val validity =
        when {
          validityLabel.isNotBlank() -> validityLabel.trim()
          validityDays > 0 -> "$validityDays Days"
          else -> ""
        }
      return if (validity.isNotBlank() && !base.contains(validity, ignoreCase = true) && !base.contains("day", ignoreCase = true)) {
        "$base ($validity)"
      } else {
        base
      }
    }

  val displayPaymentMode: String
    get() = paymentMode.ifBlank { "PayU / Online" }

  val displayTxnId: String
    get() = txnId.trim().ifBlank { displayReceiptId.ifBlank { "—" } }

  val displayUtr: String
    get() = utr.trim().ifBlank { txnId.trim().ifBlank { displayReceiptId.ifBlank { "—" } } }

  val displayBillCategoryLabel: String
    get() =
      when {
        isExtraBill && billType.isNotBlank() -> billType.trim()
        isExtraBill -> "Operator-Issued Extra Bill"
        billType.isNotBlank() -> billType.trim()
        else -> "Fiber Broadband Plan"
      }

  val displayStatusLabel: String
    get() = status.ifBlank { "VERIFIED" }.uppercase(Locale.US)

  val isPendingStatus: Boolean
    get() {
      val normalized = status.lowercase(Locale.US)
      return normalized.contains("pending") ||
        normalized.contains("unpaid") ||
        normalized.contains("due") ||
        normalized.contains("await")
    }
}
