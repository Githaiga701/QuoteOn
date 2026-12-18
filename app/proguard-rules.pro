# kotlinx.serialization: keep generated serializers for catalog DTOs and navigation routes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.marginalia.reader.** {
    *** Companion;
}
-keepclasseswithmembers class app.marginalia.reader.** {
    kotlinx.serialization.KSerializer serializer(...);
}
