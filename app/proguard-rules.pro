# Clases que Android o Google Cast crean por su nombre (no las ve el compilador).
-keep class com.carpio.radio.playback.CastOptionsProvider { *; }

# Datos guardados y leídos en JSON (favoritas, canciones, actualizaciones).
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class com.carpio.radio.**$$serializer { *; }
-keepclassmembers class com.carpio.radio.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Avisos de librerías opcionales que no usamos.
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
