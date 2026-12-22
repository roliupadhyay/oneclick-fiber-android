package com.example.firebase

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage

/**
 * Real runtime metadata about the compiled OneClick Fiber Android shell.
 * Contains zero mock or placeholder customer records.
 */
data class NativeEnvironmentInfo(
  val packageName: String,
  val versionName: String,
  val versionCode: Int,
  val firebaseInitialized: Boolean,
  val firebaseProjectId: String?,
  val firestoreDatabaseId: String,
)

/**
 * Central Firebase accessor for OneClick Fiber.
 * Strictly connects Firestore to the `(default)` database in project `oneclick-internet`
 * so bookings, payments, notices, and updates sync directly with the live website and AdminSync app.
 */
object FirebaseProvider {
  const val DEFAULT_DATABASE_ID = "(default)"

  fun firestore(): FirebaseFirestore = Firebase.firestore

  fun storage(): FirebaseStorage = Firebase.storage

  fun auth(): FirebaseAuth = Firebase.auth

  fun readEnvironmentInfo(
    context: Context,
    packageName: String,
    versionName: String,
    versionCode: Int,
  ): NativeEnvironmentInfo {
    val firebaseApp = FirebaseApp.getApps(context.applicationContext).firstOrNull()
    return NativeEnvironmentInfo(
      packageName = packageName,
      versionName = versionName,
      versionCode = versionCode,
      firebaseInitialized = firebaseApp != null,
      firebaseProjectId = firebaseApp?.options?.projectId,
      firestoreDatabaseId = DEFAULT_DATABASE_ID,
    )
  }
}
