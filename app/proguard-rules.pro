# Shizuku 的执行入口通过反射访问，类名与方法必须原样保留。
-keep class rikka.shizuku.** { *; }
-keep interface rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# 反射查找的私有方法不能被裁剪或改名。
-keepclassmembers class rikka.shizuku.Shizuku {
    static *** newProcess(...);
}

-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.debug.**
