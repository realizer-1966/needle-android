# Needle on-device agent — ProGuard rules.
# Keep JNI native methods (they're loaded reflectively by the runtime).
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep the JSON model classes we use directly.
-keep class com.insytics.needle.** { *; }
