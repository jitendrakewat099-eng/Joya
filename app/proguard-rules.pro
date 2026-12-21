# Lia AI ProGuard / R8 rules
-keep class org.json.** { *; }
-dontwarn org.json.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature
-keepattributes *Annotation*

# Keep WebView JavaScript bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Compose & Kotlin metadata
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class kotlin.Metadata { *; }

# Keep flavor FileProvider subclasses
-keep class com.Lia.assistant.forge.ForgeFileProvider { *; }
