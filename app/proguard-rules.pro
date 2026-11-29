# kotlinx.serialization (regras oficiais + especificas do app)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class app.opencodex.**$$serializer { *; }
-keepclassmembers class app.opencodex.** {
    *** Companion;
}
-keepclasseswithmembers class app.opencodex.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Tink (via androidx.security) referencia anotações compil-time ausentes no classpath
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
