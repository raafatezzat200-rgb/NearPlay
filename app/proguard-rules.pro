# ---- Top10 R8 rules ----
# محرك Xray (gomobile): الكلاسات بتتنادى من كود Go عن طريق JNI، فلازم أسماؤها تفضل زي ما هي
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keep class * implements libv2ray.CoreCallbackHandler { *; }

# WireGuard: GoBackend بيستخدم JNI وبيتنادى منه callbacks
-keep class com.wireguard.android.backend.** { *; }
-keep class com.wireguard.crypto.** { *; }
-keep class com.wireguard.config.** { *; }
-keep class * implements com.wireguard.android.backend.Tunnel { *; }

# أي method أصلي (native)
-keepclasseswithmembernames class * { native <methods>; }

# أسطر stack trace مفهومة في تقرير الأعطال
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
