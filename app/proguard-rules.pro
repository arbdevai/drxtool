# Proguard rules — R8 aktif sejak v1.4.2.
# Yang WAJIB dipertahankan: kelas yang diakses lewat refleksi/serialisasi,
# bukan lewat referensi kode langsung (R8 tidak bisa melihatnya).

# kotlinx-serialization: serializer + field @Serializable.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class **$$serializer { *; }

# libadb-android: dipakai lewat refleksi sebagian (stream/connection).
-keep class io.github.muntashirakon.adb.** { *; }

# Conscrypt bundel: libadb memanggil org.conscrypt.Conscrypt
# .exportKeyingMaterial lewat refleksi untuk SPAKE2.
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# SpongyCastle (di-vendor sebagai jar): provider kriptografi yang
# didaftarkan lewat nama kelas.
-keep class org.spongycastle.** { *; }
-dontwarn org.spongycastle.**

# BuildConfig dipakai UpdateManager untuk membandingkan versionCode.
-keep class com.arbdevai.drxtool.BuildConfig { *; }

# DataStore / Preferences diakses lewat API, tapi amankan nama key-nya
# dari obfuscation yang agresif.
-keep class androidx.datastore.** { *; }
