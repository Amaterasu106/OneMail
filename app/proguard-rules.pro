# One Mail ProGuard / R8 Rules (Play Store Release Grade)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Jakarta Mail / Angus Mail
-keep class com.sun.mail.** { *; }
-keep class org.eclipse.angus.mail.** { *; }
-keep class org.eclipse.angus.activation.** { *; }
-keep class jakarta.mail.** { *; }
-keep class jakarta.activation.** { *; }
-dontwarn javax.naming.**
-dontwarn java.awt.**
-dontwarn java.beans.**

# Jsoup
-keep class org.jsoup.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.onemail.app.**$$serializer { *; }
-keepclassmembers class com.onemail.app.** { *** Companion; }

# AppAuth, OkHttp, Tink, Angus Mail / Activation optional references
-dontwarn net.openid.appauth.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.security.auth.callback.**
-dontwarn javax.security.sasl.**
-dontwarn org.graalvm.nativeimage.hosted.**

# Strip debug logs in Release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
