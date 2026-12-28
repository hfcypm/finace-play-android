# Finace Play release keeps（P0）：
# - Router 以字符串类名跳转且 Activity 在清单中注册，类名必须保持不变；
# - Gson 仅用于 JsonElement 树与 List<String>（TypeToken 捕获签名），模型均为手工
#   映射直接实例化，无反射字段访问，故可混淆（保留 Signature 属性供 TypeToken）；
# - 内嵌密钥类只在 debug 构建存在，release 为空桩，无需保留。
-keep class com.finaceplay.android.MainActivity { *; }
-keep class com.finaceplay.android.feature.**.*Activity { *; }
-keep class com.finaceplay.android.FinacePlayApplication { *; }
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.reflect.TypeToken { *; }
-keepclassmembers class * extends com.google.gson.reflect.TypeToken {
    <init>(...);
}
