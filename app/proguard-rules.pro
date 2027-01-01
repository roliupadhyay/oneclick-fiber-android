# Project-specific R8 / ProGuard rules for OneClick Fiber Customer App

# Preserve line numbers for safe crash diagnostics without exposing local source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations & generics for Firestore serialization / reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Firestore data models
-keep class com.example.data.** { *; }
-keep class com.example.auth.VerifiedCustomerSession { *; }
-keep class com.example.auth.OtpChannel { *; }

# Firebase / Google Play Services
-keepclassmembers class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Media3 / ExoPlayer / RTSP / HLS
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Kotlin Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers class kotlin.Metadata { *; }

# ZXing & ML Kit Barcode Scanning
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-dontwarn com.google.mlkit.**

# Strip verbose/debug logs in release builds to reduce PII risk
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
