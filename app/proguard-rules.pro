# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.aichat.app.**$$serializer { *; }
-keepclassmembers class com.aichat.app.** { *** Companion; }
-keepclasseswithmembers class com.aichat.app.** { kotlinx.serialization.KSerializer serializer(...); }

# Web3j / BouncyCastle optional integrations
-dontwarn groovy.lang.**
-dontwarn org.identityconnectors.**
-dontwarn org.web3j.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# SQLCipher native bindings
-keep class net.zetetic.database.** { *; }
-dontwarn com.google.errorprone.annotations.**

# PdfBox: the JPEG 2000 decoder is optional and not bundled.
-dontwarn com.gemalto.jp2.JP2Decoder

