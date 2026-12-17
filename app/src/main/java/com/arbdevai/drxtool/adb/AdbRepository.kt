package com.arbdevai.drxtool.adb

import android.content.Context
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
            // Detail mentah tetap masuk log untuk diagnosis, tetapi yang
            // ditampilkan ke user adalah terjemahan + langkah berikutnya
            // (v1.4.10) — ECONNREFUSED mentah tidak memberi tahu apa-apa.
            val detail = t.message ?: t.javaClass.simpleName
            DrxLogger.e("ADB", "Pairing gagal: $detail")
            val msg = if (isConnectionRefused(detail)) {
                pairingRefusedMessage(host, port)
            } else {
                "Pairing gagal: $detail"
            }
            _status.value = AdbStatus.Error(msg)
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
            val detail = t.message ?: t.javaClass.simpleName
            DrxLogger.e("ADB", "Connect gagal: $detail")
            val msg = if (isConnectionRefused(detail)) {
                connectRefusedMessage(host, port)
            } else {
                "Connect gagal: $detail"
            }
            _status.value = AdbStatus.Error(msg)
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

    /** Hasil satu percobaan runShell (lihat [runShellAttempt]). */
    private sealed interface ShellAttempt {
        data class Complete(val output: String) : ShellAttempt
        data class Incomplete(val partial: String) : ShellAttempt
        data object TimedOut : ShellAttempt
        data class Failed(val message: String) : ShellAttempt
    }

    suspend fun runShell(command: String, timeoutMillis: Long = 30_000): AdbOutcome = withContext(Dispatchers.IO) {
        if (!manager.isConnected()) {
            DrxLogger.e("ADB", "runShell ditolak: belum terhubung. cmd=$command")
            return@withContext AdbOutcome(false, "Belum terhubung ke ADB. Pair dan connect dulu.")
        }
        val trimmed = command.trim()
        DrxLogger.d("ADB", "shell: $trimmed")
        // Perintah reboot/poweroff: perangkat langsung restart, jadi tidak
        // ada respons yang bisa ditunggu — kirim lalu anggap berhasil.
        // Dulu timeout 30 detik dilaporkan gagal padahal HP sudah masuk
        // download mode (log Samsung 2026-12-05).
        if (isRebootCommand(trimmed)) {
            return@withContext runRebootCommand(trimmed)
        }
        // Penanda akhir (v1.4.7): libadb 3.1.1 bisa mengembalikan output
        // yang terpotong di kelipatan 4096 byte sebagai "sukses" —
        // terbukti 2026-12-05 di Samsung SM-A042F (adb asli stabil 13027
        // byte, aplikasi dapat 4096/8192/12288/13026). Output tanpa
        // penanda = tidak lengkap: ulangi di stream baru, maksimal 3x.
        val marked = withEndMarker(trimmed)
        var lastPartial = ""
        repeat(3) { attempt ->
            when (val result = runShellAttempt(marked, timeoutMillis)) {
                is ShellAttempt.Complete -> {
                    val output = result.output
                    lastOutput = output
                    if (output.length > 300) {
                        DrxLogger.d("ADB", "shell ok (${output.length} karakter)")
                    } else if (output.isNotEmpty()) {
                        DrxLogger.d("ADB", "shell ok: $output")
                    } else {
                        DrxLogger.d("ADB", "shell ok (tanpa output)")
                    }
                    return@withContext AdbOutcome(true, output)
                }
                is ShellAttempt.Incomplete -> {
                    lastPartial = result.partial
                    DrxLogger.w(
                        "ADB",
                        "Output tidak lengkap (percobaan ${attempt + 1}/3, " +
                            "${result.partial.length} karakter), ulangi: $trimmed"
                    )
                }
                is ShellAttempt.TimedOut -> {
                    val msg = "Eksekusi gagal: timeout ${timeoutMillis / 1000} detik"
                    DrxLogger.e("ADB", "$msg (cmd=$trimmed)")
                    return@withContext AdbOutcome(false, msg)
                }
                is ShellAttempt.Failed -> {
                    DrxLogger.e("ADB", "${result.message} (cmd=$trimmed)")
                    return@withContext AdbOutcome(false, result.message)
                }
            }
        }
        // Tiga percobaan semuanya tertutup sebelum penanda akhir muncul:
        // output setengah JANGAN pernah dikembalikan sebagai sukses —
        // itu yang bikin daftar Debloat tidak lengkap dan Disk Analyzer
        // salah melabel data aplikasi terpasang sebagai "sisa data"
        // (Samsung 2026-12-05: sekitar 40 folder terhapus).
        val preview = lastPartial.take(500)
        val msg = "Output tidak lengkap setelah 3 percobaan — stream selalu " +
            "tertutup sebelum perintah selesai. Sebagian output: $preview"
        DrxLogger.e("ADB", "$msg (cmd=$trimmed)")
        AdbOutcome(false, msg)
    }

    /** Satu percobaan eksekusi perintah yang sudah diberi penanda akhir
     *  ([withEndMarker]). Selesai hanya kalau penanda akhir terbaca;
     *  stream yang tertutup lebih dulu = Incomplete, bukan sukses. */
    private suspend fun CoroutineScope.runShellAttempt(markedCommand: String, timeoutMillis: Long): ShellAttempt {
        return try {
            val stream = manager.openStream("shell:$markedCommand")
            try {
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
                    buffer.toString(Charsets.UTF_8.name())
                }
                // withTimeout SAJA tidak cukup (bug v1.4.2): input.read()
                // adalah blocking socket read yang tidak merespons
                // pembatalan coroutine — timeout 30 detik tidak pernah
                // menembak, load() menggantung selamanya dan layar Debloat
                // kosong. Kalau timeout, tutup stream: read() langsung lepas
                // dengan IOException dan job selesai. Timeout dikembalikan
                // sebagai AdbOutcome gagal (bukan dilempar), supaya tidak
                // perlu mengonstruksi TimeoutCancellationException.
                val raw = withTimeoutOrNull(timeoutMillis) { readJob.await() }
                if (raw == null) {
                    try { stream.close() } catch (_: Exception) { }
                    withTimeoutOrNull(5_000) { readJob.join() }
                    ShellAttempt.TimedOut
                } else {
                    val stripped = stripEndMarker(raw)
                    if (stripped != null) ShellAttempt.Complete(stripped)
                    else ShellAttempt.Incomplete(raw.trim())
                }
            } finally {
                try { stream.close() } catch (_: Exception) { }
            }
        } catch (t: CancellationException) {
            // Scope dibatalkan (mis. layar ditinggalkan) harus diteruskan,
            // bukan ditelan jadi AdbOutcome gagal.
            throw t
        } catch (t: Throwable) {
            ShellAttempt.Failed("Eksekusi gagal: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** Kirim perintah reboot/poweroff lalu anggap berhasil: perangkat
     *  langsung restart begitu perintah diterima, jadi koneksi putus dan
     *  tidak pernah ada respons. Menunggu respons (timeout 30 detik)
     *  selalu salah lapor gagal. */
    private suspend fun CoroutineScope.runRebootCommand(command: String): AdbOutcome {
        return try {
            val stream = manager.openStream("shell:$command")
            try {
                val input = stream.openInputStream()
                val buffer = ByteArray(4096)
                val readJob = async {
                    try {
                        input.read(buffer)
                    } catch (_: Exception) {
                        -1
                    }
                }
                // Tunggu sampai koneksi putus (bukti perangkat mulai
                // restart), maksimal 5 detik. Kalau tidak putus juga,
                // perintah sudah terkirim — tetap berhasil.
                withTimeoutOrNull(5_000) { readJob.await() }
            } finally {
                try { stream.close() } catch (_: Exception) { }
            }
            val msg = "Perintah reboot dikirim, perangkat sedang restart."
            DrxLogger.i("ADB", "$msg (cmd=$command)")
            AdbOutcome(true, msg)
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            // Gagal MEMBUKA stream = perintah tidak terkirim (mis. koneksi
            // putus sebelum dikirim). Itu kegagalan sungguhan.
            val msg = "Gagal mengirim perintah reboot: ${t.message ?: t.javaClass.simpleName}"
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

    /** Paket sistem menurut PackageManager sendiri (`pm list packages -s`).
     *  Ini pembacaan flag yang akurat: FLAG_SYSTEM dibaca dari database
     *  paket, bukan ditebak dari lokasi APK. Aplikasi sistem yang sudah
     *  di-update via Play Store APK-nya pindah ke /data/app — kalau flag
     *  dibaca dari path, aplikasi itu salah dikira aplikasi user. */
    suspend fun listSystemPackages(): Set<String> {
        val execOut = runShell("pm list packages -s --user 0")
        if (!execOut.success) throw IllegalStateException("Gagal memuat daftar paket sistem: ${execOut.output.take(200)}")
        return parsePackageNames(execOut.output)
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
        // Flag sistem dibaca dari `pm list packages -s` (akurat). Kalau
        // panggilan itu gagal, fallback ke tebakan dari path APK supaya
        // layar tetap termuat — satu panggilan gagal tidak boleh
        // mengosongkan Debloat (pelajaran v1.4.3).
        val systemPackages = try {
            listSystemPackages()
        } catch (e: Exception) {
            DrxLogger.w("ADB", "pm list packages -s gagal, fallback ke path APK: ${e.message}")
            null
        }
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
                isSystem = resolveIsSystem(name, systemPackages, path),
                isEnabled = name !in disabled,
                isUninstalledUser0 = name !in installed,
                apkSizeBytes = sizes[path] ?: 0L
            )
        }
    }
}

/** True kalau path APK berada di partisi sistem (bukan /data/app).
 *  HANYA fallback: aplikasi sistem yang sudah di-update via Play Store
 *  APK-nya pindah ke /data/app, jadi tebakan dari path salah untuk
 *  aplikasi itu. Kalau ada daftar sistem dari `pm list packages -s`,
 *  pakai [resolveIsSystem] — itu yang akurat. */
internal fun isSystemApkPath(path: String): Boolean =
    path.startsWith("/system/") ||
        path.startsWith("/product/") ||
        path.startsWith("/vendor/") ||
        path.startsWith("/system_ext/") ||
        path.startsWith("/apex/") ||
        path.startsWith("/oem/")

/** Tentukan flag sistem sebuah paket. Kalau [systemPackages] ada (dari
 *  `pm list packages -s`), itu sumber kebenaran — FLAG_SYSTEM dari
 *  database paket, akurat walau APK sudah pindah ke /data/app karena
 *  update Play Store, dan walau APK sudah tidak ada lagi (paket hantu
 *  seperti gearhead yang path-nya kosong). Kalau null, fallback ke
 *  tebakan dari path APK. */
internal fun resolveIsSystem(
    packageName: String,
    systemPackages: Set<String>?,
    apkPath: String
): Boolean =
    if (systemPackages != null) packageName in systemPackages
    else isSystemApkPath(apkPath)

/** Token penanda akhir output shell. runShell menambahkan
 *  `; echo TOKEN` ke setiap perintah dan hanya menganggap output
 *  lengkap kalau token ini ada di baris terakhir. Tanpa ini, libadb
 *  3.1.1 bisa mengembalikan output yang terpotong di kelipatan 4096
 *  byte sebagai "sukses" — terbukti 2026-12-05 di Samsung SM-A042F
 *  (adb asli stabil 13027 byte, aplikasi dapat 4096/8192/12288/13026),
 *  dan daftar Debloat jadi tidak lengkap. */
internal const val SHELL_END_MARKER = "__DRXTOOL_END_9f27__"

/** True kalau perintah adalah reboot/poweroff (perangkat langsung
 *  restart, tidak ada respons yang bisa ditunggu). */
internal fun isRebootCommand(command: String): Boolean {
    val first = command.trim().lowercase().substringBefore(' ').substringBefore('\t')
    return first == "reboot" || first == "poweroff"
}

/** Tambahkan penanda akhir ke perintah shell. Pakai titik koma (bukan
 *  dan) supaya penanda tetap tercetak walau perintahnya gagal. */
internal fun withEndMarker(command: String): String {
    val trimmed = command.trim().trimEnd(';').trimEnd()
    return "$trimmed; echo $SHELL_END_MARKER"
}

/** Buang baris penanda akhir dari output. Null kalau penanda tidak
 *  ada di baris terakhir — output tidak lengkap (stream tertutup
 *  sebelum perintah selesai). */
internal fun stripEndMarker(output: String): String? {
    val lines = output.trimEnd().lines()
    if (lines.isEmpty()) return null
    if (lines.last().trim() != SHELL_END_MARKER) return null
    return lines.dropLast(1).joinToString("\n").trimEnd()
}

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
