package com.arbdevai.drxtool.adb

import android.content.Context
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed class AdbStatus {
    data object Disconnected : AdbStatus()
    data object Pairing : AdbStatus()
    data object Paired : AdbStatus()
    data object Connecting : AdbStatus()
    data object Connected : AdbStatus()
    data class Error(val message: String) : AdbStatus()
}

data class AdbOutcome(val success: Boolean, val output: String)

/**
 * Satu-satunya pintu masuk ke operasi istimewa ADB.
 * Tanpa Shizuku, tanpa binary adb: protokol lewat libadb-android (TLS 1.3 + SPAKE2).
 */
data class AdbPackageInfo(
    val packageName: String,
    val apkPath: String,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val isUninstalledUser0: Boolean,
    val apkSizeBytes: Long
)

class AdbRepository(private val context: Context) {
    private val manager = DrxAdbConnectionManager(context)
    private val _status = MutableStateFlow<AdbStatus>(AdbStatus.Disconnected)
    val status: StateFlow<AdbStatus> = _status.asStateFlow()
    @Volatile
    var lastOutput: String = ""
        private set
    /** Host perangkat yang sedang terhubung (null kalau belum connect). */
    @Volatile
    var connectedHost: String? = null
        private set

    fun isConnected(): Boolean = try { manager.isConnected() } catch (_: Exception) { false }

    /** True kalau koneksi ke perangkat ini sendiri (loopback): label aplikasi
     *  bisa diambil dari PackageManager lokal, karena itu perangkat yang sama. */
    fun isLoopbackConnection(): Boolean {
        val host = connectedHost ?: return true
        return host == "127.0.0.1" || host == "localhost" || host == "::1"
    }

    suspend fun pair(host: String, port: Int, code: String): AdbOutcome = withContext(Dispatchers.IO) {
        _status.value = AdbStatus.Pairing
        DrxLogger.i("ADB", "Pair $host:$port")
        try {
            val ok = manager.pair(host, port, code.trim())
            if (ok) {
                _status.value = AdbStatus.Paired
                DrxLogger.i("ADB", "Pairing berhasil.")
                AdbOutcome(true, "Pairing berhasil. Lanjutkan ke Connect.")
            } else {
                _status.value = AdbStatus.Error("Pairing gagal. Periksa kode dan port, dialog pairing harus tetap terbuka.")
                DrxLogger.e("ADB", "Pairing gagal (pair() false).")
                AdbOutcome(false, "Pairing gagal.")
            }
        } catch (t: Throwable) {
            val msg = "Pairing gagal: ${t.message ?: t.javaClass.simpleName}"
            _status.value = AdbStatus.Error(msg)
            DrxLogger.e("ADB", msg)
            AdbOutcome(false, msg)
        }
    }

    suspend fun connectAuto(timeoutMillis: Long = 10_000): AdbOutcome = withContext(Dispatchers.IO) {
        _status.value = AdbStatus.Connecting
        try {
            val ok = manager.connectTls(context, timeoutMillis)
            if (ok || manager.isConnected()) {
                connectedHost = "127.0.0.1"
                _status.value = AdbStatus.Connected
                DrxLogger.i("ADB", "Auto-connect berhasil (TLS).")
                AdbOutcome(true, "Terhubung ke adbd (TLS). Shell UID 2000 aktif.")
            } else {
                _status.value = AdbStatus.Error("Auto-connect gagal. Pastikan Wireless Debugging aktif dan sudah pairing.")
                DrxLogger.e("ADB", "Auto-connect gagal (connectTls false).")
                AdbOutcome(false, "Auto-connect gagal.")
            }
        } catch (t: Throwable) {
            val msg = "Connect gagal: ${t.message ?: t.javaClass.simpleName}"
            _status.value = AdbStatus.Error(msg)
            DrxLogger.e("ADB", msg)
            AdbOutcome(false, msg)
        }
    }

    suspend fun connectManual(host: String, port: Int): AdbOutcome = withContext(Dispatchers.IO) {
        _status.value = AdbStatus.Connecting
        try {
            manager.setHostAddress(host.trim())
            val ok = manager.connect(host.trim(), port)
            if (ok || manager.isConnected()) {
                connectedHost = host.trim()
                _status.value = AdbStatus.Connected
                DrxLogger.i("ADB", "Connect manual berhasil ke $host:$port.")
                AdbOutcome(true, "Terhubung ke $host:$port.")
            } else {
                _status.value = AdbStatus.Error("Connect ke $host:$port gagal.")
                DrxLogger.e("ADB", "Connect manual gagal ke $host:$port (connect() false).")
                AdbOutcome(false, "Connect gagal.")
            }
        } catch (t: Throwable) {
            val msg = "Connect gagal: ${t.message ?: t.javaClass.simpleName}"
            _status.value = AdbStatus.Error(msg)
            DrxLogger.e("ADB", msg)
            AdbOutcome(false, msg)
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        try { manager.disconnect() } catch (_: Exception) { }
        connectedHost = null
        _status.value = AdbStatus.Disconnected
        DrxLogger.i("ADB", "Disconnect.")
    }

    suspend fun resetKeys() = withContext(Dispatchers.IO) {
        try { manager.disconnect() } catch (_: Exception) { }
        manager.resetKeys()
        connectedHost = null
        _status.value = AdbStatus.Disconnected
        DrxLogger.i("ADB", "Kunci ADB dihapus, pairing ulang diperlukan.")
    }

    suspend fun runShell(command: String, timeoutMillis: Long = 30_000): AdbOutcome = withContext(Dispatchers.IO) {
        if (!manager.isConnected()) {
            DrxLogger.e("ADB", "runShell ditolak: belum terhubung. cmd=$command")
            return@withContext AdbOutcome(false, "Belum terhubung ke ADB. Pair dan connect dulu.")
        }
        DrxLogger.d("ADB", "shell: $command")
        try {
            val stream = manager.openStream("shell:$command")
            val output = try {
                val input = stream.openInputStream()
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                val readJob = async {
                    // AdbStream melempar IOException "Stream closed." saat peer
                    // menutup stream, bukan mengembalikan -1. Perlakukan itu
                    // sebagai akhir output, bukan kegagalan.
                    try {
                        var read: Int
                        while (input.read(chunk).also { read = it } != -1) {
                            buffer.write(chunk, 0, read)
                        }
                    } catch (_: java.io.IOException) {
                    }
                    buffer.toString(Charsets.UTF_8.name()).trim()
                }
                // withTimeout SAJA tidak cukup (bug v1.4.2): input.read()
                // adalah blocking socket read yang tidak merespons
                // pembatalan coroutine — timeout 30 detik tidak pernah
                // menembak, load() menggantung selamanya dan layar Debloat
                // kosong. Kalau timeout, tutup stream: read() langsung lepas
                // dengan IOException dan job selesai.
                val result = withTimeoutOrNull(timeoutMillis) { readJob.await() }
                if (result == null) {
                    try { stream.close() } catch (_: Exception) { }
                    withTimeoutOrNull(5_000) { readJob.join() }
                    // Konstruktor TimeoutCancellationException(message)
                    // bersifat internal di kotlinx.coroutines — pakai
                    // konstruktor tanpa argumen; pesannya diisi di catch.
                    throw TimeoutCancellationException()
                }
                result
            } finally {
                try { stream.close() } catch (_: Exception) { }
            }
            lastOutput = output
            if (output.length > 300) {
                DrxLogger.d("ADB", "shell ok (${output.length} karakter)")
            } else if (output.isNotEmpty()) {
                DrxLogger.d("ADB", "shell ok: $output")
            } else {
                DrxLogger.d("ADB", "shell ok (tanpa output)")
            }
            AdbOutcome(true, output)
        } catch (t: TimeoutCancellationException) {
            // Timeout memang sengaja dijadikan error yang terlihat user
            // (bukan hang), tapi CancellationException lain (mis. scope
            // dibatalkan saat layar ditinggalkan) harus diteruskan, bukan
            // ditelan jadi AdbOutcome gagal.
            val msg = "Eksekusi gagal: timeout ${timeoutMillis / 1000} detik"
            DrxLogger.e("ADB", "$msg (cmd=$command)")
            AdbOutcome(false, msg)
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            val msg = "Eksekusi gagal: ${t.message ?: t.javaClass.simpleName}"
            DrxLogger.e("ADB", "$msg (cmd=$command)")
            AdbOutcome(false, msg)
        }
    }

    suspend fun uninstallUser0(packageName: String): AdbOutcome {
        val execOut = runShell("pm uninstall -k --user 0 $packageName")
        val ok = execOut.output.contains("Success", ignoreCase = true)
        return execOut.copy(success = execOut.success && ok)
    }

    suspend fun disableUser0(packageName: String): AdbOutcome {
        val execOut = runShell("pm disable-user --user 0 $packageName")
        val ok = execOut.output.contains(packageName) || execOut.output.contains("disabled", ignoreCase = true)
        return execOut.copy(success = execOut.success && (ok || execOut.output.isBlank()))
    }

    suspend fun enable(packageName: String): AdbOutcome {
        val execOut = runShell("pm enable $packageName")
        val ok = execOut.output.contains("enabled", ignoreCase = true) || execOut.output.contains(packageName)
        return execOut.copy(success = execOut.success && (ok || execOut.output.isBlank()))
    }

    suspend fun restore(packageName: String): AdbOutcome {
        val execOut = runShell("cmd package install-existing $packageName")
        // install-existing TIDAK pernah mencetak "Success": output suksesnya
        // "Package <nama> installed for user: 0". Cek lama ("Success")
        // membuat restore yang berhasil selalu dilaporkan gagal — terbukti
        // dari log user 2026-11-29 14:36:49 (output "installed for user: 0"
        // tapi E/Debloat bilang gagal).
        val ok = execOut.output.contains("installed for user", ignoreCase = true)
        return execOut.copy(success = execOut.success && ok)
    }

    suspend fun listPackagesUninstalledUser0(): Set<String> =
        listUninstalledUser0Details().keys

    /** Paket yang di-uninstall untuk user 0 beserta path APK-nya (dari
     *  `pm list packages -f -u`). Path dipakai layar Debloat untuk label &
     *  isSystem tanpa menebak.
     *
     *  Panggilan shell dijalankan BERURUTAN, bukan paralel (v1.4.3): tiga
     *  stream paralel di v1.4.2 membuat `pm list packages -f -u` macet
     *  tanpa pernah selesai di Pixel 9 Pro XL — load() menggantung, layar
     *  Debloat kosong. Berurutan terbukti jalan di v1.4.1 (hanya ~1 detik
     *  lebih lambat).
     *
     *  Gagal memuat daftar paket adalah error (lempar exception), bukan set
     *  kosong: set kosong yang diam-diam akan menempel label "Di-uninstall"
     *  yang salah dan menyembunyikan kegagalan koneksi. Pengecualian: path
     *  APK (-f) cuma pengaya — kalau panggilan itu gagal, daftar TETAP
     *  dimuat dengan path kosong, supaya satu panggilan yang macet tidak
     *  mengosongkan seluruh layar Debloat. */
    suspend fun listUninstalledUser0Details(): Map<String, String> = withContext(Dispatchers.IO) {
        val allOut = runShell("pm list packages -u --user 0")
        if (!allOut.success) throw IllegalStateException("Gagal memuat daftar paket: ${allOut.output.take(200)}")
        val installedOut = runShell("pm list packages --user 0")
        if (!installedOut.success) throw IllegalStateException("Gagal memuat daftar paket terpasang: ${installedOut.output.take(200)}")
        val pathsOut = runShell("pm list packages -f -u --user 0", timeoutMillis = 10_000)
        val paths = if (pathsOut.success) {
            parsePackagePaths(pathsOut.output)
        } else {
            DrxLogger.w("ADB", "pm list packages -f gagal, path APK kosong: ${pathsOut.output.take(200)}")
            emptyMap()
        }
        // `pm list packages -u` artinya SERTAKAN yang di-uninstall, bukan
        // HANYA yang di-uninstall. Yang benar: selisih daftar -u dengan
        // daftar terpasang biasa — logika yang sama dengan listPackagesRemote().
        val all = parsePackageNames(allOut.output)
        val installed = parsePackageNames(installedOut.output)
        (all - installed).associateWith { paths[it] ?: "" }
    }

    suspend fun listPackagesDisabled(): Set<String> {
        val execOut = runShell("pm list packages -d --user 0")
        if (!execOut.success) throw IllegalStateException("Gagal memuat daftar paket nonaktif: ${execOut.output.take(200)}")
        return execOut.output.lines()
            .mapNotNull { it.removePrefix("package:").trim().takeIf { line -> line.isNotEmpty() } }
            .toSet()
    }

    private suspend fun fetchApkSizes(paths: List<String>): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        for (chunk in paths.chunked(50)) {
            val quoted = chunk.joinToString(" ") { "'$it'" }
            val execOut = runShell("du -b $quoted 2>/dev/null")
            if (!execOut.success) continue
            for (line in execOut.output.lines()) {
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 2) continue
                val size = parts[0].toLongOrNull() ?: continue
                val path = parts.drop(1).joinToString(" ")
                result[path] = size
            }
        }
        return result
    }

    /**
     * Daftar paket dari perangkat yang TERHUBUNG via ADB, bukan dari
     * PackageManager lokal. Dipakai saat koneksi ke HP lain (bukan loopback).
     * Label aplikasi tidak tersedia lewat ADB: label diisi katalog / nama paket
     * yang dirapikan di lapisan ViewModel.
     */
    suspend fun listPackagesRemote(): List<AdbPackageInfo> = withContext(Dispatchers.IO) {
        // Berurutan (v1.4.3): alasan sama seperti listUninstalledUser0Details
        // — stream shell paralel di v1.4.2 bisa macet tanpa pernah selesai.
        // Gagal memuat daftar inti adalah error, bukan daftar kosong; path
        // APK (-f) gagal tetap dimuat dengan path kosong (lihat di atas).
        val allOut = runShell("pm list packages -u --user 0")
        if (!allOut.success) throw IllegalStateException("Gagal memuat daftar paket: ${allOut.output.take(200)}")
        val installedOut = runShell("pm list packages --user 0")
        if (!installedOut.success) throw IllegalStateException("Gagal memuat daftar paket terpasang: ${installedOut.output.take(200)}")
        val disabledOut = runShell("pm list packages -d --user 0")
        if (!disabledOut.success) throw IllegalStateException("Gagal memuat daftar paket nonaktif: ${disabledOut.output.take(200)}")
        val pathsOut = runShell("pm list packages -f -u --user 0", timeoutMillis = 10_000)
        val paths = if (pathsOut.success) {
            parsePackagePaths(pathsOut.output)
        } else {
            DrxLogger.w("ADB", "pm list packages -f gagal, path APK kosong: ${pathsOut.output.take(200)}")
            emptyMap()
        }
        val all = parsePackageNames(allOut.output)
        val installed = parsePackageNames(installedOut.output)
        val disabled = parsePackageNames(disabledOut.output)
        val sizes = fetchApkSizes(paths.values.toList())
        all.map { name ->
            val path = paths[name] ?: ""
            AdbPackageInfo(
                packageName = name,
                apkPath = path,
                isSystem = isSystemApkPath(path),
                isEnabled = name !in disabled,
                isUninstalledUser0 = name !in installed,
                apkSizeBytes = sizes[path] ?: 0L
            )
        }
    }
}

/** True kalau path APK berada di partisi sistem (bukan /data/app). */
internal fun isSystemApkPath(path: String): Boolean =
    path.startsWith("/system/") ||
        path.startsWith("/product/") ||
        path.startsWith("/vendor/") ||
        path.startsWith("/system_ext/") ||
        path.startsWith("/apex/") ||
        path.startsWith("/oem/")

/** Parse output `pm list packages` menjadi set nama paket. */
internal fun parsePackageNames(output: String): Set<String> {
    return output.lines()
        .mapNotNull { line ->
            val value = line.removePrefix("package:").trim()
            if (value.isEmpty()) null else value.substringAfterLast('=').trim()
        }
        .toSet()
}

/** Parse output `pm list packages -f` menjadi map nama paket -> path APK. */
internal fun parsePackagePaths(output: String): Map<String, String> {
    val result = mutableMapOf<String, String>()
    for (line in output.lines()) {
        val value = line.removePrefix("package:").trim()
        if (value.isEmpty() || '=' !in value) continue
        val path = value.substringBeforeLast('=')
        val name = value.substringAfterLast('=').trim()
        if (name.isNotEmpty()) result[name] = path
    }
    return result
}
