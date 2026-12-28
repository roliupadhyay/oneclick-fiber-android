package com.example.payment

enum class PaymentGateway(
  val id: String,
  val displayName: String,
  val shortName: String,
  val subtitle: String,
  val badge: String,
) {
  PAYU(
    id = "payu",
    displayName = "PayU",
    shortName = "PayU",
    subtitle = "GPay, PhonePe, Cards, NetBanking",
    badge = "UPI & Cards",
  ),
  ZAAKPAY(
    id = "zaakpay",
    displayName = "Zaakpay",
    shortName = "Zaakpay",
    subtitle = "UPI, Debit/Credit Cards & Wallets",
    badge = "Instant",
  ),
  PAYTM(
    id = "paytm",
    displayName = "Paytm",
    shortName = "Paytm",
    subtitle = "Paytm UPI, Wallet & Cards",
    badge = "Fast",
  ),
  EASEBUZZ(
    id = "easebuzz",
    displayName = "Easebuzz / Direct UPI",
    shortName = "Easebuzz",
    subtitle = "Direct UPI Apps & Instant Checkout",
    badge = "Direct UPI",
  ),
  RAZORPAY(
    id = "razorpay",
    displayName = "Razorpay",
    shortName = "Razorpay",
    subtitle = "UPI, Cards, NetBanking & Wallets",
    badge = "Live",
  ),
  UPI_QR(
    id = "upi_qr",
    displayName = "UPI QR",
    shortName = "UPI QR",
    subtitle = "Scan & Pay via GPay, PhonePe, Paytm",
    badge = "QR Code",
  ),
}

data class GatewayModeConfig(
  val enabled: Boolean = false,
  val upi: Boolean = true,
  val debitCard: Boolean = true,
  val creditCard: Boolean = true,
  val netBanking: Boolean = true,
  val payLater: Boolean = false,
) {
  fun enabledModeLabels(): List<String> = buildList {
    if (upi) add("UPI")
    if (debitCard) add("Debit Card")
    if (creditCard) add("Credit Card")
    if (netBanking) add("NetBanking")
    if (payLater) add("Pay Later")
  }

  /**
   * Builds PayU `enforce_paymethod` pipe-delimited string matching the active mode flags.
   * Returns null if no payment mode is enabled.
   */
  fun payUEnforcePayMethod(): String? {
    val tokens = buildList {
      if (upi) add("upi")
      if (debitCard) add("debitcard")
      if (creditCard) add("creditcard")
      if (netBanking) add("netbanking")
      if (payLater) add("BNPL|lazypay")
    }
    return tokens.takeIf { it.isNotEmpty() }?.joinToString("|")
  }

  fun modeSummary(fallback: String): String {
    val labels = enabledModeLabels()
    return if (labels.isEmpty()) fallback else labels.joinToString(" • ")
  }
}

data class PaymentGatewaysConfig(
  val payu: GatewayModeConfig = GatewayModeConfig(enabled = true),
  val paytm: GatewayModeConfig = GatewayModeConfig(enabled = false),
  val zaakpay: GatewayModeConfig = GatewayModeConfig(enabled = false),
  val easebuzz: GatewayModeConfig = GatewayModeConfig(enabled = false),
  val razorpay: GatewayModeConfig = GatewayModeConfig(enabled = false),
  val upiQr: GatewayModeConfig = GatewayModeConfig(enabled = false),
  val payuEndpoint: String? = null,
  val zaakpayEndpoint: String? = null,
  val paytmEndpoint: String? = null,
  val easebuzzEndpoint: String? = null,
  val razorpayEndpoint: String? = null,
  val razorpayVerifyEndpoint: String? = null,
  val razorpayKeyId: String? = null,
  val payuMerchantKey: String? = null,
  val upiId: String? = null,
) {
  val payuEnabled: Boolean get() = payu.enabled
  val paytmEnabled: Boolean get() = paytm.enabled
  val easebuzzEnabled: Boolean get() = easebuzz.enabled
  val zaakpayEnabled: Boolean get() = zaakpay.enabled
  val razorpayEnabled: Boolean get() = razorpay.enabled
  val upiQrEnabled: Boolean get() = upiQr.enabled

  fun configFor(gateway: PaymentGateway): GatewayModeConfig =
    when (gateway) {
      PaymentGateway.PAYU -> payu
      PaymentGateway.PAYTM -> paytm
      PaymentGateway.ZAAKPAY -> zaakpay
      PaymentGateway.EASEBUZZ -> easebuzz
      PaymentGateway.RAZORPAY -> razorpay
      PaymentGateway.UPI_QR -> upiQr
    }

  fun isEnabled(gateway: PaymentGateway): Boolean = configFor(gateway).enabled

  /**
   * Returns ONLY gateways where `enabled == true` in Firestore `app_config/payment_gateways`.
   * Any gateway with `enabled == false` is strictly omitted and hidden from customers.
   */
  fun enabledGateways(): List<PaymentGateway> =
    listOf(
      PaymentGateway.RAZORPAY,
      PaymentGateway.PAYU,
      PaymentGateway.ZAAKPAY,
      PaymentGateway.PAYTM,
      PaymentGateway.EASEBUZZ,
      PaymentGateway.UPI_QR,
    ).filter(::isEnabled)

  fun resolveSelectedGateway(current: PaymentGateway?): PaymentGateway? {
    val enabled = enabledGateways()
    if (enabled.isEmpty()) return null
    return if (current != null && current in enabled) current else enabled.first()
  }

  fun endpointFor(gateway: PaymentGateway): String? =
    when (gateway) {
      PaymentGateway.PAYU -> payuEndpoint
      PaymentGateway.ZAAKPAY -> zaakpayEndpoint
      PaymentGateway.PAYTM -> paytmEndpoint
      PaymentGateway.EASEBUZZ -> easebuzzEndpoint
      PaymentGateway.RAZORPAY -> razorpayEndpoint
      PaymentGateway.UPI_QR -> null
    }
}
