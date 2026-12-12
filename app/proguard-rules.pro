-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

-keep class com.aqnetwork.appblocker.model.** { *; }
-keepclassmembers class com.aqnetwork.appblocker.model.** { *; }
-keepclassmembers enum com.aqnetwork.appblocker.model.** { *; }

-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

-dontwarn okio.**
