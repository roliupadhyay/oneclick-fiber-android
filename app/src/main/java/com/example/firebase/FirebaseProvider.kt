package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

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
 * Always connects Firestore to the provisioned database ID in [R.string.firestore_database_id].
 */
object FirebaseProvider {
  fun firestore(context: Context): FirebaseFirestore {
    val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
    return FirebaseFirestore.getInstance(databaseId)
  }

  fun auth(): FirebaseAuth = Firebase.auth

  fun readEnvironmentInfo(
    context: Context,
    packageName: String,
    versionName: String,
    versionCode: Int,
  ): NativeEnvironmentInfo {
    val appContext = context.applicationContext
    val firebaseApp = FirebaseApp.getApps(appContext).firstOrNull()
    val databaseId = appContext.getString(R.string.firestore_database_id)
    return NativeEnvironmentInfo(
      packageName = packageName,
      versionName = versionName,
      versionCode = versionCode,
      firebaseInitialized = firebaseApp != null,
      firebaseProjectId = firebaseApp?.options?.projectId,
      firestoreDatabaseId = databaseId,
    )
  }
}
