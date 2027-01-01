package com.example.data

import android.util.Log
import com.example.security.PiiRedactor
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError =
    causes.firstOrNull { it is FirebaseFirestoreException }
      ?: causes.firstOrNull { it !is CancellationException }
      ?: exception

  val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

  val providerInfoList =
    currentUser?.providerData?.map { provider ->
      JSONObject().apply {
        put("providerId", provider.providerId)
      }
    } ?: emptyList()

  val authInfoJson =
    JSONObject().apply {
      put("authenticated", currentUser != null)
      put("userId", PiiRedactor.maskUserId(currentUser?.uid))
      put("email", PiiRedactor.maskEmail(currentUser?.email))
      put("emailVerified", currentUser?.isEmailVerified)
      put("providerInfo", JSONArray(providerInfoList))
    }

  val safeMessage = PiiRedactor.redact(rootError.message ?: rootError.javaClass.simpleName)
  val safePath = PiiRedactor.redact(path)

  val errorInfoJson =
    JSONObject().apply {
      put("error", safeMessage)
      put("operationType", operationType.value)
      put("path", safePath)
      put("authInfo", authInfoJson)
    }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  return jsonString
}
