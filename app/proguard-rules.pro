# 随听 R8 keep（S-23）：Gson 反射模型字段名不可混淆——session 落盘 JSON、
# 酷狗响应 DTO、搜索历史/队列快照序列化都靠字段名映射。
-keep class com.suiting.car.kugou.** { *; }
-keep class com.suiting.car.data.** { *; }
-keep class com.suiting.car.player.LyricLine { *; }
-keep class com.suiting.car.player.LyricWord { *; }
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn com.google.gson.**
