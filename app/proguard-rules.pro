# kotlinx.serialization: keep generated serializers for the persisted data model.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class com.hrslauncher.data.**$$serializer { *; }
-keepclassmembers class com.hrslauncher.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.hrslauncher.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
