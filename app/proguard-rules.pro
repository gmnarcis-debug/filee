# Keep Kotlinx Serialization generated serializers & companions used by Navigation Compose type-safe routes
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.filee.pro.**$$serializer { *; }
-keepclassmembers class com.filee.pro.** {
    *** Companion;
}
-keepclasseswithmembers class com.filee.pro.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ICU4J reflects Persian calendar subclass & optional desktop JRE classes absent on Android
-keep class com.ibm.icu.util.PersianCalendar {
    public <init>(...);
}
-dontwarn com.ibm.icu.**
-dontwarn java.awt.**
-dontwarn java.beans.**

# PDFBox-Android & Apache FontBox reflection/optional desktop AWT classes
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**

# Apache Commons Compress optional codecs & SnakeYAML
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.yaml.snakeyaml.**

# AndroidSVG
-dontwarn com.caverock.androidsvg.**

