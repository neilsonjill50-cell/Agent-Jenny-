# Keep readable line numbers in CrashLogger stack traces on release builds.
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod

# AiModelClient optionally reads BuildConfig.GEMINI_API_KEY via reflection.
-keep class com.example.BuildConfig { *; }

# Keep Room database schema entities and generated implementations.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.example.data.db.** { *; }

# Keep Compose / Coroutines / OkHttp optional JVM warnings clean.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
