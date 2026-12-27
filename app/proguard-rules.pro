# Baynana ProGuard / R8 Keep Rules

-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepattributes *Annotation*

# Moshi & Kotlin Reflection / Codegen
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
    @com.squareup.moshi.JsonClass *;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory { *; }
-keep class kotlin.Metadata { *; }

# Keep Baynana data transfer models, backup payloads, and database entities/DAOs
-keep class com.example.core.p2p.** { *; }
-keep class com.example.core.web.** { *; }
-keep class com.example.data.backup.** { *; }
-keep class com.example.data.db.** { *; }
-keep class com.example.data.prefs.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# ZXing & CameraX
-keep class com.google.zxing.** { *; }
-keep class androidx.camera.** { *; }

# Baynana stickers, crypto, weather & time models
-keep class com.example.core.crypto.** { *; }
-keep class com.example.core.weather.** { *; }
-keep class com.example.core.time.** { *; }
-keep class com.example.ui.stickers.** { *; }
-keep class org.json.** { *; }
-dontwarn org.bouncycastle.**
-keep class net.zetetic.database.sqlcipher.** { *; }
-keep class net.zetetic.database.** { *; }
-keep class org.bouncycastle.crypto.** { *; }
-keep class org.bouncycastle.pqc.crypto.** { *; }
