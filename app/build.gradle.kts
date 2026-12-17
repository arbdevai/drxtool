plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.arbdevai.drxtool"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.arbdevai.drxtool"
        minSdk = 30
        targetSdk = 36
        versionCode = 23
        versionName = "1.4.10"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // APK universal: satu file untuk semua prosesor (arm64, 32-bit, x86_64,
    // x86). Native lib cuma 3 file kecil (libspake2.so dkk, total ~45KB per
    // ABI, dari spake2-android yang menyediakan keempat ABI), jadi APK
    // universal hampir tidak lebih besar dari yang arm64 saja. Output
    // universal: app-universal-debug.apk -> dinamai DrxTool-vX.Y.Z-universal.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        // 'debug' sudah dibuat otomatis oleh AGP — jangan create(), tapi
        // konfigurasi yang sudah ada. (create("debug") gagal: "a
        // SigningConfig with that name already exists".)
        getByName("debug") {
            // Kunci debug DISEMATKAN di repo (keystore/drxtool-debug.keystore)
            // supaya tanda tangan APK tidak pernah berubah lagi. Sebelumnya
            // kunci debug default tinggal di /root/.android/debug.keystore
            // (di luar home yang persisten) — saat VM diganti, kuncinya
            // hilang dan AGP diam-diam membuat kunci baru (v1.3.0 dibuat
            // 2026-11-29 14:24:49), sehingga APK tidak bisa di-install
            // menimpa versi lama. Kunci debug bukan rahasia (password
            // default "android"), jadi aman di-commit.
            // file() di build.gradle.kts modul app/ relatif terhadap app/,
            // jadi pakai rootProject.file() agar menunjuk ke keystore/ di
            // root repo (bukan app/keystore/).
            storeFile = rootProject.file("keystore/drxtool-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        create("release") {
            val keystorePath = System.getenv("SAPAY_KEYSTORE") ?: System.getenv("RELEASE_KEYSTORE")
            if (keystorePath != null && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: System.getenv("SAPAY_STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: System.getenv("SAPAY_KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("SAPAY_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            // R8 aktif sejak v1.4.2 (audit): APK rilis turun dari ~57 MB
            // karena dependensi mati dihapus + kode/resource tak terpakai
            // dibuang. Keep-rule ada di proguard-rules.pro (serialization,
            // libadb, Conscrypt, SpongyCastle, BuildConfig). Debug tetap
            // tanpa R8 supaya build cepat.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    applicationVariants.all {
        val variant = this
        outputs.all {
            val output = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
            if (output != null) {
                val abi = output.getFilter("ABI") ?: "universal"
                val vName = variant.versionName ?: "0.0.0"
                val bType = variant.buildType.name
                output.outputFileName = "DrxTool-v${vName}-${abi}-${bType}.apk"
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore)

    // Networking & Serialization (Retrofit/Coil/zxing/Work dihapus v1.4.2:
    // tidak ada referensi di kode — updater pakai OkHttp langsung.)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Wireless ADB tanpa Shizuku: libadb-android (Apache-2.0) + SpongyCastle.
    // TLS 1.3 dari provider platform (Android 11+ sudah mendukung) — Conscrypt
    // bundel dilepas di v1.2.2. BouncyCastle (org.bouncycastle) diganti
    // SpongyCastle (org.spongycastle) di v1.2.3: kelas org.bouncycastle ada di
    // bootclasspath Android (versi lama yang dipangkas), sehingga classloader
    // memuat OperatorHelper platform yang merujuk EdECObjectIdentifiers yang
    // tidak ada -> NoClassDefFoundError saat membuat sertifikat pairing.
    // SpongyCastle tidak ada di platform, jadi semua kelasnya dari dex aplikasi.
    // Jar di-vendor di app/libs (bukan dari Maven): resolusi Gradle sempat
    // gagal karena repo google() error TLS lewat proxy, dan artefak pkix
    // 1.58.0.0 tidak ada di Central (pakai bcpkix-jdk15on 1.58.0.0).
    implementation(libs.libadb.android)
    // Conscrypt bundel WAJIB ada (v1.2.4): libadb memanggil secara refleksi
    // org.conscrypt.Conscrypt.exportKeyingMaterial(SSLSocket, String, byte[], int)
    // untuk SPAKE2. Tanpa Conscrypt bundel, libadb jatuh ke platform
    // com.android.org.conscrypt.Conscrypt, yang di Android 14 TIDAK punya
    // method itu -> NoSuchMethodException saat pairing (log user 10:24:48).
    // Dilepas di v1.2.2 karena dicurigai menyebabkan crash native — ternyata
    // tidak bersalah (penyebab aslinya BouncyCastle, sudah diperbaiki v1.2.3).
    // AAR di-vendor di app/libs (resolusi Gradle via repo google() sempat
    // error TLS lewat proxy).
    implementation(files("libs/conscrypt-android-2.5.3.aar"))
    implementation(files("libs/spongycastle-core-1.58.0.0.jar"))
    implementation(files("libs/spongycastle-prov-1.58.0.0.jar"))
    implementation(files("libs/spongycastle-bcpkix-jdk15on-1.58.0.0.jar"))

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
