# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class com.deskling.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.deskling.**$$serializer { *; }
-keepclassmembers class com.deskling.** { *** Companion; }
