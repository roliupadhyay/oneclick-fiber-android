package com.example.payment

import com.example.data.PaymentRecord

data class InAppCheckoutSession(
  val title: String,
  val amount: Double,
  val htmlContent: String? = null,
  val checkoutUrl: String? = null,
  val paymentRecord: PaymentRecord? = null,
  val isBooking: Boolean = false,
  val gateway: PaymentGateway? = null,
  val baseUrl: String? = null,
  val razorpayOrderId: String? = null,
  val razorpayVerifyEndpoint: String? = null,
)
