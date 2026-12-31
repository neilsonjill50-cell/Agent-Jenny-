# Keep readable line numbers in CrashLogger stack traces on release builds.
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod

# AiModelClient optionally reads BuildConfig.GEMINI_API_KEY via reflection.
-keep class com.example.BuildConfig { *; }

# Keep core Android entry points and ViewModel reflection constructors.
-keep class com.example.JennyApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.CrashReportActivity { *; }
-keep class com.example.ui.JennyViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Keep Room database schema entities and generated implementations.
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.example.data.db.**_Impl { *; }
-keep @androidx.room.Entity class com.example.data.db.** { *; }

# Keep diagnostics readable in release crash reports.
-keep class com.example.diagnostics.** { *; }

# Keep ListenableFuture and AndroidX concurrent futures intact for R8 release builds
# (required by ProfileInstaller / ProfileVerifier running on a background thread after startup).
-keep interface com.google.common.util.concurrent.ListenableFuture { *; }
-keep class androidx.concurrent.futures.** { *; }

# Keep Compose / Coroutines / OkHttp optional JVM warnings clean.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
