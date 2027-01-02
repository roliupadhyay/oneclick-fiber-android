# Project-specific R8 / ProGuard rules for OneClick Fiber Customer App

# Preserve line numbers for safe crash diagnostics without exposing local source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations, generics, exceptions, and inner class metadata for reflection & serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Suppress warnings from optional transitive references across SDKs
-dontwarn **

# Keep all app packages (both applicationId namespace com.oneclick.** and Kotlin source namespace com.example.**)
-keep class com.oneclick.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.auth.** { *; }
-keep class com.example.payment.** { *; }
-keep class com.example.firebase.** { *; }
-keep class com.example.notifications.** { *; }
-keep class com.example.security.** { *; }
-keep class com.example.update.** { *; }
-keep class com.example.widget.** { *; }
-keep class com.example.wifi.** { *; }
-keep class com.example.cctv.** { *; }
-keep class com.example.location.** { *; }
-keep class com.example.receipt.** { *; }
-keep class com.example.BuildConfig { *; }
-keep class com.example.OneClickApplication { *; }
-keep class com.example.MainActivity { *; }

# Keep @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Firestore / Firebase annotations & data model members for reflection deserialization
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class * {
    public <init>();
}

# Firebase SDKs (Core, Firestore, Auth, App Check, Messaging, Storage, Crashlytics if present)
-keep class com.google.firebase.** { *; }
-keepclassmembers class com.google.firebase.** { *; }
-keep class com.google.android.recaptcha.** { *; }

# Google Play Services, Auth, Credentials & Google ID
-keep class com.google.android.gms.** { *; }
-keepclassmembers class com.google.android.gms.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Kotlin runtime, metadata & coroutines
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlin.Metadata { *; }
-keep class kotlinx.coroutines.** { *; }
-keepclassmembers class kotlinx.coroutines.** { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.android.** { *; }
-keepclassmembers class kotlinx.coroutines.tasks.** { *; }

# Gson serialization
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
    @com.google.gson.annotations.Expose <fields>;
}
-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keep class * extends com.google.gson.reflect.TypeToken

# Kotlinx Serialization
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class kotlinx.serialization.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit & OkHttp / Okio
-keep class retrofit2.** { *; }
-keepattributes RuntimeInvisibleAnnotations,RuntimeInvisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

# Jetpack Compose runtime & lifecycle ViewModels
-keep class androidx.compose.runtime.** { *; }
-keepclassmembers class androidx.compose.runtime.** { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# Media3 / ExoPlayer / RTSP / HLS
-keep class androidx.media3.** { *; }

# Coil, Lottie & WorkManager
-keep class coil.** { *; }
-keep class com.airbnb.lottie.** { *; }
-keep class androidx.work.** { *; }

# ZXing & ML Kit Barcode Scanning
-keep class com.google.zxing.** { *; }
-keep class com.google.mlkit.** { *; }

# Preserve enum values() / valueOf()
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip verbose/debug logs in release builds to reduce PII risk
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
