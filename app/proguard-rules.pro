# Lia AI ProGuard / R8 Rules

# Keep JavascriptInterface bridges used by ForgeWebGlScene
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.Lia.assistant.ui.screens.forge.** {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve org.json and WebViewAssetLoader
-keep class org.json.** { *; }
-dontwarn org.json.**
-keep class androidx.webkit.** { *; }

# Keep OkHttp + Kotlin Coroutines internals clean under R8 full mode
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Preserve source lines for release crash symbolication without leaking local paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
