package com.arbdevai.drxtool.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.arbdevai.drxtool.BuildConfig
import com.arbdevai.drxtool.adb.DrxLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private val Context.updaterDataStore by preferencesDataStore(name = "drxtool_updater")

@Serializable
private data class GithubAsset(
    val name: String,
    val browser_download_url: String,
    val size: Long = 0L
)

@Serializable
private data class GithubRelease(
    val tag_name: String,
    val name: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList()
)

class UpdateManager(private val context: Context) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    companion object {
        private const val GITHUB_REPO = "arbdevai/drxtool"
        private const val RELEASE_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
        private val PENDING_APK_PATH_KEY = stringPreferencesKey("pending_apk_path")
    }

    suspend fun checkForUpdates() = withContext(Dispatchers.IO) {
        // Abaikan ketukan "Periksa" berulang saat pengecekan sedang jalan
        // (log user 2026-11-30: tiga cek dalam 4 detik) — satu cek cukup.
        if (_state.value is UpdateState.Checking) return@withContext
        _state.value = UpdateState.Checking
        try {
            cleanupOldDownloads()
            val request = Request.Builder()
                .url(RELEASE_API_URL)
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "DrxTool-App")
                .build()

            val currentVersion = BuildConfig.VERSION_NAME
            val response = httpClient.newCall(request).execute()
            if (response.code == 404) {
                // /releases/latest mengembalikan 404 kalau repo belum pernah
                // mempublikasikan rilis sama sekali. Itu bukan error jaringan
                // atau error aplikasi — tidak ada pembaruan yang bisa dicek.
                DrxLogger.i("Updater", "Belum ada rilis di GitHub.")
                _state.value = UpdateState.UpToDate(currentVersion)
                return@withContext
            }
            if (!response.isSuccessful) {
                _state.value = UpdateState.Error("HTTP ${response.code}: Gagal mengambil data rilis.")
                return@withContext
            }

            val bodyString = response.body?.string() ?: ""
            if (bodyString.isBlank()) {
                _state.value = UpdateState.Error("Respons rilis kosong.")
                return@withContext
            }

            val release = json.decodeFromString<GithubRelease>(bodyString)
            val remoteVersion = release.tag_name.removePrefix("v")

            if (compareSemVer(remoteVersion, currentVersion) > 0) {
                // Pilih asset APK sesuai ABI perangkat (mis. arm64-v8a),
                // fallback ke universal, terakhir APK .apk pertama.
                val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk") && primaryAbi.isNotEmpty() &&
                        it.name.contains("-$primaryAbi-")
                } ?: release.assets.firstOrNull {
                    it.name.endsWith(".apk") && it.name.contains("-universal-")
                } ?: release.assets.firstOrNull { it.name.endsWith(".apk") }
                if (apkAsset != null) {
                    _state.value = UpdateState.Available(
                        versionName = release.tag_name,
                        releaseNotes = release.body?.trim().orEmpty(),
                        downloadUrl = apkAsset.browser_download_url,
                        assetSize = apkAsset.size
                    )
                    DrxLogger.i("Updater", "Pembaruan tersedia: ${release.tag_name}")
                } else {
                    _state.value = UpdateState.Error("File APK tidak ditemukan pada rilis ${release.tag_name}.")
                }
            } else {
                _state.value = UpdateState.UpToDate(currentVersion)
                DrxLogger.i("Updater", "Aplikasi sudah versi terbaru: $currentVersion")
            }
        } catch (e: Exception) {
            DrxLogger.e("Updater", "Gagal memeriksa pembaruan: ${e.message}")
            _state.value = UpdateState.Error("Gagal memeriksa: ${e.message ?: "Koneksi terganggu"}")
        }
    }

    suspend fun downloadUpdate(downloadUrl: String, expectedBytes: Long) = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Downloading(0f, 0L, expectedBytes)
        val downloadDir = context.getExternalFilesDir(null) ?: context.cacheDir
        val partFile = File(downloadDir, "drxtool-update.part")
        val finalApkFile = File(downloadDir, "drxtool-update.apk")

        if (partFile.exists()) partFile.delete()
        if (finalApkFile.exists()) finalApkFile.delete()

        try {
            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "DrxTool-App")
                .build()

            val response = httpClient.newCall(request).execute()
            val responseBody = response.body
            if (!response.isSuccessful || responseBody == null) {
                _state.value = UpdateState.Error("Gagal mengunduh: HTTP ${response.code}")
                return@withContext
            }

            val totalBytes = if (responseBody.contentLength() > 0) responseBody.contentLength() else expectedBytes
            var downloadedBytes = 0L

            responseBody.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(65536) // 64 KB buffer
                    var read: Int
                    var lastEmittedPercent = -1

                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
                        val currentPercent = (progress * 100).toInt()
                        if (currentPercent != lastEmittedPercent) {
                            lastEmittedPercent = currentPercent
                            _state.value = UpdateState.Downloading(progress, downloadedBytes, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (!partFile.renameTo(finalApkFile)) {
                _state.value = UpdateState.Error("Gagal memindahkan file unduhan.")
                partFile.delete()
                return@withContext
            }

            // Verifikasi 4-lapis integritas APK
            if (!isApkValid(finalApkFile, totalBytes)) {
                finalApkFile.delete()
                _state.value = UpdateState.Error("Verifikasi integritas APK gagal (file rusak atau tidak cocok).")
                return@withContext
            }

            // Simpan path APK yang sudah terverifikasi supaya tidak jadi
            // yatim kalau proses mati sebelum install: restorePendingInstall()
            // memulihkan state ReadyToInstall saat aplikasi dibuka lagi.
            context.updaterDataStore.edit { prefs ->
                prefs[PENDING_APK_PATH_KEY] = finalApkFile.absolutePath
            }
            _state.value = UpdateState.ReadyToInstall(finalApkFile)
            DrxLogger.i("Updater", "Unduhan selesai dan lolos verifikasi integritas.")
        } catch (e: Exception) {
            if (partFile.exists()) partFile.delete()
            DrxLogger.e("Updater", "Unduhan gagal: ${e.message}")
            _state.value = UpdateState.Error("Unduhan gagal: ${e.message}")
        }
    }

    /** Pulihkan APK yang sudah terunduh & terverifikasi tapi belum sempat
     *  dipasang (proses mati setelah download). Dipanggil sekali saat
     *  aplikasi start. Kalau file sudah tidak ada / tidak valid lagi, kunci
     *  dibersihkan dan state tetap Idle. */
    suspend fun restorePendingInstall() = withContext(Dispatchers.IO) {
        try {
            val savedPath = context.updaterDataStore.data.first()[PENDING_APK_PATH_KEY]
                ?: return@withContext
            val file = File(savedPath)
            if (file.exists() && isApkValid(file)) {
                _state.value = UpdateState.ReadyToInstall(file)
                DrxLogger.i("Updater", "APK unduhan sebelumnya dipulihkan, siap dipasang.")
            } else {
                context.updaterDataStore.edit { prefs -> prefs.remove(PENDING_APK_PATH_KEY) }
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Verifikasi 4-lapis integritas paket APK:
     * 1. Ukuran fisik minimum (> 5 MB).
     * 2. Deep Archive & DEX Parsing lewat PackageManager.
     * 3. Strict Package Name Match.
     * 4. Version code validitas.
     */
    private fun isApkValid(apkFile: File, expectedBytes: Long = 0L): Boolean {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < 5_000_000) return false
        if (expectedBytes > 0L && kotlin.math.abs(apkFile.length() - expectedBytes) > 8192L) return false
        return try {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_ACTIVITIES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES or PackageManager.GET_ACTIVITIES
            }
            val pkg = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
            if (pkg.packageName != context.packageName) return false
            // Lapis 4: progres versi monoton — APK hasil unduhan harus lebih
            // baru dari yang terpasang, kalau tidak update ditolak.
            val remoteVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkg.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkg.versionCode.toLong()
            }
            remoteVersionCode > BuildConfig.VERSION_CODE
        } catch (_: Exception) {
            false
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun triggerInstall(apkFile: File) {
        if (!apkFile.exists() || apkFile.length() < 5_000_000) return
        val authority = "${context.packageName}.provider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }

    private fun cleanupOldDownloads() {
        try {
            val downloadDir = context.getExternalFilesDir(null) ?: context.cacheDir
            downloadDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".part") || file.name.startsWith("drxtool-update")) {
                    file.delete()
                }
            }
        } catch (_: Exception) {
        }
    }

    fun resetState() {
        _state.value = UpdateState.Idle
    }

    /** Hapus jejak APK tertunda (mis. setelah install selesai / dibatalkan
     *  user secara eksplisit). Dipanggil dari HomeScreen setelah install. */
    suspend fun clearPendingInstall() {
        context.updaterDataStore.edit { prefs -> prefs.remove(PENDING_APK_PATH_KEY) }
    }
}

/**
 * Membandingkan SemVer numerik (mis. "1.3.3" vs "1.3.2").
 * Mengembalikan nilai positif jika v1 > v2, negatif jika v1 < v2, 0 jika sama.
 */
internal fun compareSemVer(v1: String, v2: String): Int {
    val parts1 = v1.removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
    val parts2 = v2.removePrefix("v").split('.').mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(parts1.size, parts2.size)
    for (i in 0 until maxLen) {
        val num1 = parts1.getOrElse(i) { 0 }
        val num2 = parts2.getOrElse(i) { 0 }
        if (num1 != num2) return num1.compareTo(num2)
    }
    return 0
}
