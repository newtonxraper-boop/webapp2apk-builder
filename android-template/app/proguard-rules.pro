# Keep our own generated app classes - Application/Activity/Service are
# referenced by name from AndroidManifest.xml, and JSON-config-driven code
# paths aren't always visible to R8's static analysis.
-keep class com.webapp2apk.generated.** { *; }

# WebView JavaScript interfaces must keep their annotated methods to remain
# callable from page JavaScript.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Referenced only from AndroidManifest.xml, not from direct Java code.
-keep class * extends com.google.firebase.messaging.FirebaseMessagingService

# Defensive keep for JSON parsing.
-keep class org.json.** { *; }

-dontwarn org.jetbrains.annotations.**

# Gecko mode (GeckoView ships its own consumer rules; these are belt-and-braces).
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.gecko.** { *; }
-dontwarn org.mozilla.**

# GeckoView's dependencies reference desktop-Java classes that do not exist on Android (R8 "Missing class" errors).
-dontwarn java.beans.**
-dontwarn org.yaml.snakeyaml.**
-dontwarn javax.annotation.**

-dontwarn java.beans.**
-dontwarn org.yaml.snakeyaml.**
-dontwarn javax.annotation.**
