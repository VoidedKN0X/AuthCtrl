# kotlinx.serialization models (library ships its own rules; these keep the navigation routes intact).
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep,includedescriptorclasses class com.vknxworks.authctrl.**$$serializer { *; }
-keepclassmembers class com.vknxworks.authctrl.** {
    *** Companion;
}
-keepclasseswithmembers class com.vknxworks.authctrl.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# The zxing-cpp QR decoder builds its result objects from native code (JNI), by class and field name.
-keep class zxingcpp.** { *; }

# AutoValue's annotations are left out of the build (Google-free, see app/build.gradle.kts). CameraX's classes
# still carry them; they do nothing at run time.
-dontwarn com.google.auto.value.**

# No logging in release builds: every android.util.Log call is removed (AuthCtrl's own code doesn't log;
# this also silences libraries).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(...);
    public static boolean isLoggable(...);
}
