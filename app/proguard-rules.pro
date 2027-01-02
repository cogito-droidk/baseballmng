# Add project specific ProGuard / R8 rules here.

# Keep kotlinx.serialization runtime & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep @Serializable classes and generated serializers in app data layer
-keep,includedescriptorclasses class com.example.baseballscoresheet.data.**$$serializer { *; }
-keepclassmembers class com.example.baseballscoresheet.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.baseballscoresheet.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.example.baseballscoresheet.data.** { *; }

# Keep @Serializable navigation route classes
-keep @kotlinx.serialization.Serializable class com.example.baseballscoresheet.** { *; }
-keep,includedescriptorclasses class com.example.baseballscoresheet.**$$serializer { *; }
-keepclassmembers class com.example.baseballscoresheet.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.baseballscoresheet.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Firebase ComponentRegistrar for AGP 9+ R8 full mode
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    public java.util.List getComponents();
}

# Keep MediaPipe Tasks Vision classes, JNI entrypoints, Flogger, and Protobuf
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

-keep class com.google.common.flogger.** { *; }
-keepclassmembers class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**

-keep class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.protobuf.**

