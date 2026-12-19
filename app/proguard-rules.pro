# app/proguard-rules.pro

# Preserve Kotlin metadata for Moshi/Hilt/Compose reflection if used
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# JNA & Lazysodium native bindings
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** {
    native <methods>;
}
-keep class com.goterl.lazysodium.** { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**

# WebRTC JNI callbacks
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# App network, crypto backup, and database models
-keep class com.example.core.model.** { *; }
-keep class com.example.core.crypto.EncryptedBackupPayload { *; }
-keep class com.example.core.crypto.CryptoResult { *; }
-keep class com.example.core.data.db.** { *; }

# Moshi generated adapters & reflection fallback
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keepclassmembers class ** {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Keep Material Icons safe with R8
-dontwarn androidx.compose.material.icons.**
