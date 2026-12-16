# TeAmoRoll release rules

# Gson uses reflection for network and response DTOs.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class dev.teamoroll.android.data.catalog.** { *; }
-keep class dev.teamoroll.android.core.network.** { *; }
-keep class dev.teamoroll.android.data.downloads.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# OkHttp / Retrofit platform warnings are handled by their consumer rules.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Keep enum names used in Room stored values.
-keepclassmembers enum * { *; }
