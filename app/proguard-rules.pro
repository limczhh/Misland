# 保护模块入口类
-keep class com.lidesheng.misland.** { *; }

# 保护 libxposed 库接口
-keep class io.github.libxposed.api.** { *; }
-keep interface io.github.libxposed.api.** { *; }

# 保护 Kotlin 元数据
-keep class kotlin.Metadata { *; }

# 保持资源引用
-keepclassmembers class **.R$* {
    public static <fields>;
}
