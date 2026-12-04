# yt-dlp / FFmpeg engine (native + reflection based JSON mapping)
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn org.slf4j.**

# Kotlin metadata used by reflection
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
-keepclassmembers class kotlin.Metadata { public <methods>; }

# Room / Hilt generated code is handled by their own rules
-keepclassmembers class * extends androidx.room.RoomDatabase { <init>(); }

# keep readable stack traces for the in-app diagnostics log
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
