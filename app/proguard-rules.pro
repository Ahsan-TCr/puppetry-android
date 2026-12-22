-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# App entry point, updater, and utils
-keep class {{PACKAGE_NAME}}.MainActivity { *; }
-keep class {{PACKAGE_NAME}}.updater.** { *; }
-keep class {{PACKAGE_NAME}}.utils.** { *; }

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**
