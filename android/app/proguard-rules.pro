# PokeVault R8 / ProGuard rules (release build)

# Keep line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Moshi & generated JsonAdapters + DTOs
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations
-keepclassmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter { *; }
-keep class com.example.data.repository.**Dto { *; }
-keep class com.example.data.remote.**Dto { *; }
-keep class com.example.data.source.** { *; }
-keep class com.example.data.local.** { *; }
-keep class com.example.domain.model.** { *; }

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Retrofit / OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature,InnerClasses,EnclosingMethod

# Kyant0 AndroidLiquidGlass (backdrop)
-keep class com.kyant.backdrop.** { *; }

# ML Kit Text Recognition & CameraX
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-keep class androidx.camera.** { *; }
