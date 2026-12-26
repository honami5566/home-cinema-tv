# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.honami.tv.**$$serializer { *; }
-keepclassmembers class com.honami.tv.** {
    *** Companion;
}
-keepclasseswithmembers class com.honami.tv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities & DAOs
-keep class com.honami.tv.data.local.** { *; }

# Keep NanoHTTPD
-keep class fi.iki.elonen.** { *; }

# Keep OkHttp / Media3 reflection hooks
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn fi.iki.elonen.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
