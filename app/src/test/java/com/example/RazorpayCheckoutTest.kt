package com.example

import com.example.payment.GatewayModeConfig
import com.example.payment.PayUReturnHandler
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewayRepository
import com.example.payment.PaymentGatewaysConfig
import com.example.payment.RazorpayCheckoutClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RazorpayCheckoutTest {

  @Test
  fun paymentGatewaysConfig_includesRazorpayOnlyWhenEnabled() {
    val disabledConfig = PaymentGatewaysConfig(razorpay = GatewayModeConfig(enabled = false))
    assertFalse(PaymentGateway.RAZORPAY in disabledConfig.enabledGateways())
    assertFalse(disabledConfig.razorpayEnabled)

    val enabledConfig = PaymentGatewaysConfig(razorpay = GatewayModeConfig(enabled = true))
    assertTrue(PaymentGateway.RAZORPAY in enabledConfig.enabledGateways())
    assertTrue(enabledConfig.razorpayEnabled)
    assertEquals(PaymentGateway.RAZORPAY, enabledConfig.resolveSelectedGateway(null))
  }

  @Test
  fun parseReturnUrl_extractsRazorpaySignatureFieldsAndUtr() {
    val url =
      "oneclick://payment-result?gateway=razorpay&status=success" +
        "&txnid=OCF-RN-1001&trackId=TEST/12345&invoiceNo=OCF-INV-20261226-112233" +
        "&amount=10&firstname=ROSHAN%20UPADHYAY&userId=roshandemo&phone=7208749934" +
        "&razorpay_payment_id=pay_P123456&razorpay_order_id=order_O123456" +
        "&razorpay_signature=sig_abcdef&method=upi"

    val parsed = PayUReturnHandler.parseReturnUrl(url)
    assertNotNull(parsed)
    assertEquals("pay_P123456", parsed?.razorpayPaymentId)
    assertEquals("order_O123456", parsed?.razorpayOrderId)
    assertEquals("sig_abcdef", parsed?.razorpaySignature)
    assertEquals("pay_P123456", parsed?.utr)
    assertEquals("TEST/12345", parsed?.trackId)
    assertEquals("OCF-INV-20261226-112233", parsed?.invoiceNo)
    assertEquals("SUCCESS", parsed?.status)
    assertEquals("Razorpay (UPI)", parsed?.paymentMode)
  }

  @Test
  fun parseReturnUrl_recognizesHttpsRazorpayCallback() {
    val url =
      "https://oneclickinternetbroadbandservices.com/api/razorpay/success" +
        "?razorpay_payment_id=pay_9988&razorpay_order_id=order_7766&razorpay_signature=sig_5544" +
        "&amount=499&phone=9876543210&status=success"

    val parsed = PayUReturnHandler.parseReturnUrl(url)
    assertNotNull(parsed)
    assertEquals("pay_9988", parsed?.razorpayPaymentId)
    assertEquals("order_7766", parsed?.razorpayOrderId)
    assertEquals("Razorpay", parsed?.paymentMode)
  }

  @Test
  fun buildCheckoutHtml_embedsSafeEscapedRazorpayOptions() {
    val html =
      RazorpayCheckoutClient.buildCheckoutHtml(
        keyId = "rzp_test_placeholder",
        orderId = "order_Sample123",
        amountPaise = 1000L,
        amountInr = 10,
        currency = "INR",
        productInfo = "Gateway Live Test",
        customerName = "ROSHAN </script><script>alert(1)</script>",
        email = "test@oneclickinternetbroadbandservices.com",
        mobile = "7208749934",
        txnId = "TXN-10",
        trackId = "TEST/99999",
        invoiceNo = "OCF-INV-20261226-000001",
        userId = "roshandemo",
        udf1 = "TEST",
        udf2 = "roshandemo",
        udf3 = "",
        udf4 = "",
        udf5 = "",
        modeConfig = GatewayModeConfig(enabled = true, upi = true, debitCard = true, creditCard = false),
      )

    assertTrue(html.contains("https://checkout.razorpay.com/v1/checkout.js"))
    assertTrue(html.contains("order_Sample123"))
    assertTrue(html.contains("rzp_test_placeholder"))
    assertTrue(html.contains("oneclick:\\/\\/payment-result"))
    assertFalse(html.contains("</script><script>alert(1)</script>"))
    assertTrue(html.contains("\\u003c\\/script\\u003e"))
  }

  @Test
  fun razorpayClient_rejectsNonHttpsEndpointAndMissingSignature() = runTest {
    val orderResult =
      RazorpayCheckoutClient.createOrderSession(
        orderEndpoint = "http://insecure.example.com/api/razorpay-order",
        verifyEndpoint = "https://oneclickinternetbroadbandservices.com/api/razorpay-verify",
        txnId = "TXN-1",
        amountInr = 10,
        productInfo = "Test",
        customerName = "Tester",
        userId = "roshandemo",
        mobile = "7208749934",
        email = "test@example.com",
      )
    assertTrue(orderResult.isFailure)

    val parsedMissingSig =
      PayUReturnHandler.parseReturnUrl(
        "oneclick://payment-result?gateway=razorpay&status=success&razorpay_payment_id=pay_1&razorpay_order_id=order_1"
      )
    assertNotNull(parsedMissingSig)
    val verifyResult =
      RazorpayCheckoutClient.verifyPaymentSignature(
        verifyEndpoint = "https://oneclickinternetbroadbandservices.com/api/razorpay-verify",
        payload = parsedMissingSig!!,
      )
    assertTrue(verifyResult.isFailure)
  }

  @Test
  fun parseGatewayModeConfig_supportsDirectBooleanNestedMapAndLegacyFlag() {
    val directTrue =
      PaymentGatewayRepository.parseGatewayModeConfig(
        data = mapOf("razorpay" to true),
        nestedKey = "razorpay",
        legacyEnabledKey = "razorpayEnabled",
      )
    assertTrue(directTrue.enabled)

    // Any truthy key variant keeps gateway LIVE even if a sibling stale key is false
    val staleSiblingWithEnabledFlag =
      PaymentGatewayRepository.parseGatewayModeConfig(
        data = mapOf("razorpay" to false, "razorpayEnabled" to true),
        nestedKey = "razorpay",
        legacyEnabledKey = "razorpayEnabled",
      )
    assertTrue(staleSiblingWithEnabledFlag.enabled)

    val allDisabled =
      PaymentGatewayRepository.parseGatewayModeConfig(
        data = mapOf("razorpay" to false, "razorpayEnabled" to false, "isRazorpayEnabled" to false),
        nestedKey = "razorpay",
        legacyEnabledKey = "razorpayEnabled",
      )
    assertFalse(allDisabled.enabled)

    val nestedMap =
      PaymentGatewayRepository.parseGatewayModeConfig(
        data = mapOf("razorpay" to mapOf("enabled" to true, "upi" to true, "creditCard" to false)),
        nestedKey = "razorpay",
        legacyEnabledKey = "razorpayEnabled",
      )
    assertTrue(nestedMap.enabled)
    assertTrue(nestedMap.upi)
    assertFalse(nestedMap.creditCard)

    val legacyFlat =
      PaymentGatewayRepository.parseGatewayModeConfig(
        data = mapOf("razorpayEnabled" to true),
        nestedKey = "razorpay",
        legacyEnabledKey = "razorpayEnabled",
      )
    assertTrue(legacyFlat.enabled)
  }

  @Test
  fun resolveConfig_recognizesAllLegacyAndCanonicalVariantsAcrossAllGateways() {
    val config =
      PaymentGatewayRepository.resolveConfig(
        primaryData =
          mapOf(
            "payu" to false,
            "isPayUEnabled" to "true",
            "razorpay_enabled" to 1,
            "easebuzzActive" to "on",
            "isPaytmEnabled" to false,
            "paytm_enabled" to true,
            "zaakpay" to mapOf("active" to true, "upi" to true),
          ),
        fallbackData = null,
      )

    assertTrue(config.payuEnabled)
    assertTrue(config.razorpayEnabled)
    assertTrue(config.easebuzzEnabled)
    assertTrue(config.paytmEnabled)
    assertTrue(config.zaakpayEnabled)
    assertEquals(5, config.enabledGateways().size)
  }

  @Test
  fun resolveConfig_respectsGatewayVisibilityAndHiddenGateways() {
    val config =
      PaymentGatewayRepository.resolveConfig(
        primaryData =
          mapOf(
            "payu" to true,
            "razorpayEnabled" to true,
            "paytmEnabled" to true,
            "easebuzzEnabled" to true,
            "gatewayVisibility" to mapOf("paytm" to false),
            "hiddenGateways" to listOf("easebuzz"),
          ),
        fallbackData = null,
      )

    assertTrue(config.payuEnabled)
    assertTrue(config.razorpayEnabled)
    assertFalse(config.paytmEnabled)
    assertFalse(config.easebuzzEnabled)
    assertEquals(listOf(PaymentGateway.RAZORPAY, PaymentGateway.PAYU), config.enabledGateways())
  }

  @Test
  fun resolveConfig_usesSettingsFallbackWhenPrimaryMissingOrLacksToggleKeys() {
    val fromFallbackWhenPrimaryMissing =
      PaymentGatewayRepository.resolveConfig(
        primaryData = null,
        fallbackData = mapOf("payu_enabled" to true, "razorpay" to true),
      )
    assertEquals(2, fromFallbackWhenPrimaryMissing.enabledGateways().size)

    val fromFallbackWhenPrimaryHasOnlyMetadata =
      PaymentGatewayRepository.resolveConfig(
        primaryData = mapOf("upiId" to "oneclick@icici"),
        fallbackData = mapOf("isPayUEnabled" to true),
      )
    assertTrue(fromFallbackWhenPrimaryHasOnlyMetadata.payuEnabled)
    assertEquals("oneclick@icici", fromFallbackWhenPrimaryHasOnlyMetadata.upiId)

    // When primary explicitly pauses all gateways, do not resurrect stale fallback flags
    val explicitPauseInPrimary =
      PaymentGatewayRepository.resolveConfig(
        primaryData = mapOf("payu" to false, "razorpay" to false),
        fallbackData = mapOf("payu" to true, "razorpay" to true),
      )
    assertEquals(emptyList<PaymentGateway>(), explicitPauseInPrimary.enabledGateways())
  }
}
