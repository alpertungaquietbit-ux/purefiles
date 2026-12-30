# PureFiles (com.quietbit.purefiles) R8 / ProGuard Rules

# Keep line numbers for crash debugging without telemetry
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Zip4j (ZIP & AES-256 Encryption)
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**

# Apache Commons Compress & Tukaani XZ (7z, TAR, GZ)
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.nio.file.attribute.**

# Junrar & SLF4J (RAR extraction)
-keep class com.github.junrar.** { *; }
-keep class org.slf4j.** { *; }
-dontwarn com.github.junrar.**
-dontwarn org.slf4j.**

# NanoHTTPD (Local LAN Wi-Fi Server)
-keep class fi.iki.elonen.** { *; }
-dontwarn fi.iki.elonen.**

# ZXing Core (QR Code Generation)
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# JCIFS-NG & BouncyCastle (SMB2/SMB3 Client)
-keep class jcifs.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn jcifs.**
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**

# OkHttp (WebDAV Client)
-dontwarn okhttp3.**
-dontwarn okio.**

# Google Play Billing
-keep class com.android.billingclient.** { *; }
