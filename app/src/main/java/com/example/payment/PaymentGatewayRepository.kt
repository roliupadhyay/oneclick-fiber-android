package com.example.payment

import com.example.data.OneClickLinks
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class PaymentGatewayRepository(private val firestore: FirebaseFirestore?) {

  /**
   * Real-time listener on `app_config/payment_gateways` in `(default)` Firestore DB
   * of project `oneclick-internet`.
   * Emits ONLY gateways explicitly set to `true` (`payuEnabled`, `zaakpayEnabled`,
   * `paytmEnabled`, `easebuzzEnabled`), hiding all `false` gateways immediately.
   */
  fun observePaymentGateways(): Flow<PaymentGatewaysConfig> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(PaymentGatewaysConfig())
      awaitClose {}
      return@callbackFlow
    }

    val path = "$CONFIG_COLLECTION/$PAYMENT_GATEWAYS_DOC"
    val registration =
      db
        .collection(CONFIG_COLLECTION)
        .document(PAYMENT_GATEWAYS_DOC)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.GET, path)
            trySend(PaymentGatewaysConfig())
            return@addSnapshotListener
          }

          val config =
            if (snapshot != null && snapshot.exists()) {
              snapshot.toPaymentGatewaysConfig()
            } else {
              PaymentGatewaysConfig()
            }
          trySend(config)
        }

    awaitClose { registration.remove() }
  }

  private fun DocumentSnapshot.toPaymentGatewaysConfig(): PaymentGatewaysConfig {
    val data = data ?: return PaymentGatewaysConfig()
    return PaymentGatewaysConfig(
      payuEnabled = data["payuEnabled"] as? Boolean ?: false,
      paytmEnabled = data["paytmEnabled"] as? Boolean ?: false,
      easebuzzEnabled = data["easebuzzEnabled"] as? Boolean ?: false,
      zaakpayEnabled = data["zaakpayEnabled"] as? Boolean ?: false,
      payuEndpoint = data.readHttpsUrl("payuCheckoutUrl", "payuEndpoint"),
      zaakpayEndpoint = data.readHttpsUrl("zaakpayCheckoutUrl", "zaakpayEndpoint"),
      paytmEndpoint = data.readHttpsUrl("paytmCheckoutUrl", "paytmEndpoint"),
      easebuzzEndpoint = data.readHttpsUrl("easebuzzCheckoutUrl", "easebuzzEndpoint"),
      upiId = (data["upiId"] as? String)?.trim()?.takeIf { it.contains("@") },
    )
  }

  private fun Map<String, Any>.readHttpsUrl(vararg keys: String): String? {
    for (key in keys) {
      val value = (this[key] as? String)?.trim().orEmpty()
      if (value.startsWith("https://")) return value
    }
    return null
  }

  companion object {
    const val CONFIG_COLLECTION = OneClickLinks.UPDATE_CONFIG_COLLECTION
    const val PAYMENT_GATEWAYS_DOC = "payment_gateways"
  }
}
