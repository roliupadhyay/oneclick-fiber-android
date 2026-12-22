package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
  @DocumentId val id: String = "",
  val receiptNo: String = "",
  val txnId: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val planName: String = "",
  val speedMbps: Int = 0,
  val validityDays: Int = 0,
  val amount: Double = 0.0,
  val paymentMode: String = "",
  val status: String = "",
  val paidAt: Timestamp? = null,
) {
  val displayReceiptId: String
    get() = receiptNo.ifBlank { txnId.ifBlank { id } }

  val displayAmountFormatted: String
    get() =
      if (amount % 1.0 == 0.0) {
        "₹${amount.toLong()}.00"
      } else {
        "₹${"%.2f".format(amount)}"
      }

  val displayPlanAndValidity: String
    get() {
      val basePlan =
        planName.ifBlank {
          if (speedMbps > 0) "$speedMbps Mbps Fiber" else "OneClick Fiber Plan"
        }
      return if (validityDays > 0 && !basePlan.contains("day", ignoreCase = true)) {
        "$basePlan ($validityDays Days)"
      } else {
        basePlan
      }
    }
}
