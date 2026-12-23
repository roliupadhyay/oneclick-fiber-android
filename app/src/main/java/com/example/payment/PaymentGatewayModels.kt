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
}

data class PaymentGatewaysConfig(
  val payuEnabled: Boolean = true,
  val paytmEnabled: Boolean = false,
  val easebuzzEnabled: Boolean = false,
  val zaakpayEnabled: Boolean = false,
  val payuEndpoint: String? = null,
  val zaakpayEndpoint: String? = null,
  val paytmEndpoint: String? = null,
  val easebuzzEndpoint: String? = null,
  val upiId: String? = null,
) {
  fun isEnabled(gateway: PaymentGateway): Boolean =
    when (gateway) {
      PaymentGateway.PAYU -> payuEnabled
      PaymentGateway.PAYTM -> paytmEnabled
      PaymentGateway.EASEBUZZ -> easebuzzEnabled
      PaymentGateway.ZAAKPAY -> zaakpayEnabled
    }

  /**
   * Returns ONLY gateways set to `true` (`Unhidden`) in Firestore `app_config/payment_gateways`.
   * Any gateway set to `false` is strictly omitted and hidden from customers.
   */
  fun enabledGateways(): List<PaymentGateway> =
    listOf(
      PaymentGateway.PAYU,
      PaymentGateway.ZAAKPAY,
      PaymentGateway.PAYTM,
      PaymentGateway.EASEBUZZ,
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
    }
}
