# ShrinkLab Release R8 / ProGuard Rules

# Keep JNI native bridge class and all native method signatures intact
-keep class com.example.domain.engine.nativecodec.NativeCodecBridge {
    native <methods>;
    public static *;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Kotlin Serialization models & Navigation routes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve ExifInterface reflection targets
-keep class androidx.exifinterface.media.ExifInterface { *; }

# Keep stack trace line numbers for crash triage
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
