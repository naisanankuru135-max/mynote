# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.mynote.app.data.**$$serializer { *; }
-keepclassmembers class com.mynote.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.mynote.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.mynote.app.NavigationKeysKt { *; }
-keep,includedescriptorclasses class com.mynote.app.Main** { *; }
-keep,includedescriptorclasses class com.mynote.app.Editor** { *; }

# AndroidX Ink native JNI hooks
-keep class androidx.ink.** { *; }
-dontwarn androidx.ink.**

# ML Kit & Play Services
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# PdfBox-Android & BouncyCastle
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn org.apache.commons.logging.**

# The offline recognizer creates configuration and result objects through JNI.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepattributes SourceFile,LineNumberTable

# Room constructs the generated WorkManager database by reflection during provider startup.
-keep class androidx.work.impl.WorkDatabase_Impl { public <init>(); }
