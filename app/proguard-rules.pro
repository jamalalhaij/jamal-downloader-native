# الحفاظ على كلاسات yt-dlp و youtubedl-android
-keep class com.yausername.** { *; }
-keep class org.apache.** { *; }
-keep class com.fasterxml.jackson.** { *; }

# الحفاظ على JNI و JavaScriptInterface و Annotations
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# الحفاظ على كلاسات JSON / Data Classes
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# الحفاظ على كلاسات التطبيق الأساسية
-keep class com.jamalmods.** { *; }

# تجاهل التحذيرات غير المؤثرة
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.yausername.**
-dontwarn org.conscrypt.**
