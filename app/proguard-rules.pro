# Shizuku API surface is reached through Binder and AIDL; keep it intact.
-keep class rikka.shizuku.** { *; }
-keep interface rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# The toolkit loads bundled Lua scripts by asset name at runtime.
-keepclassmembers class dev.miniplay.toolkit.** {
    <init>(...);
}

# Compose keeps its own rules; only silence the optional annotation jars.
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.debug.**
