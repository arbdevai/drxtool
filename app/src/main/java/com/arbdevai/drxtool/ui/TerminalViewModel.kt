package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.adb.AdbStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Perintah cepat yang umum dipakai saat memeriksa perangkat terhubung. */
val QUICK_COMMANDS: List<Pair<String, String>> = listOf(
    "Model" to "getprop ro.product.model",
    "Baterai" to "dumpsys battery | grep -E 'level|status|temperature'",
    "Dinonaktifkan" to "pm list packages -d --user 0",
    "Uptime" to "uptime",
    "Ruang kosong" to "df -h /data",
    "Bootloader" to "reboot bootloader"
)

/** Hasil penerjemahan perintah yang diketik user di Terminal. */
internal sealed interface ResolvedCommand {
    /** Jalankan perintah shell ini (note ditampilkan di atas output). */
    data class Shell(val command: String, val note: String? = null) : ResolvedCommand
    /** Jangan jalankan apa-apa, tampilkan pesan ini saja. */
    data class Message(val text: String) : ResolvedCommand
}

/** Satu entri riwayat Terminal: perintah yang diketik + outputnya. */
data class TerminalEntry(
    val command: String,
    val output: String
)

/**
 * Terjemahan perintah adb/fastboot (yang biasa diketik dari PC) ke
 * perintah shell yang benar-benar ada di HP. Terminal DrxTool adalah
 * shell adbd (UID 2000), bukan adb client: binary `adb` dan `fastboot`
 * tidak ada di /system/bin, jadi perintah-perintah itu dipetakan ke
 * padanannya di perangkat — atau dijelaskan kenapa tidak bisa.
 * Perintah shell biasa (pm, cmd, dumpsys, ...) diteruskan apa adanya.
 * Fungsi top-level (bukan member ViewModel) supaya bisa di-unit-test
 * tanpa Android.
 */
internal fun resolveTerminalCommand(raw: String, connectedHost: String?): ResolvedCommand {
    val cmd = raw.trim()
    val lower = cmd.lowercase()
    if (lower == "adb" || lower.startsWith("adb ")) {
        val args = cmd.substring(3).trim()
        val argLower = args.lowercase()
        return when {
            args.isEmpty() -> ResolvedCommand.Message(
                "Perintah adb yang dikenali di Terminal ini:\n" +
                    "  adb shell <perintah>  -> <perintah>\n" +
                    "  adb reboot [bootloader|recovery]  -> reboot [bootloader|recovery]\n" +
                    "  adb install <apk>  -> pm install <apk>\n" +
                    "  adb uninstall <paket>  -> pm uninstall -k --user 0 <paket>\n" +
                    "  adb devices  -> koneksi saat ini\n" +
                    "Yang tidak bisa: adb push/pull (file PC tidak terjangkau dari shell HP)."
            )
            argLower == "devices" -> ResolvedCommand.Message(
                "List of devices attached\n${connectedHost ?: "-"}\tdevice (koneksi saat ini)"
            )
            argLower.startsWith("shell ") -> {
                val inner = args.substring(6).trim()
                if (inner.isEmpty()) {
                    ResolvedCommand.Message("adb shell butuh perintah, contoh: adb shell pm list packages")
                } else {
                    ResolvedCommand.Shell(inner, "dijalankan sebagai: $inner")
                }
            }
            argLower == "reboot-bootloader" ->
                ResolvedCommand.Shell("reboot bootloader", "dijalankan sebagai: reboot bootloader")
            argLower == "reboot" || argLower.startsWith("reboot ") ->
                ResolvedCommand.Shell("reboot" + args.substring(6), "dijalankan sebagai: reboot${args.substring(6)}")
            argLower.startsWith("install ") ->
                ResolvedCommand.Shell(
                    "pm $args",
                    "dijalankan sebagai: pm $args (file APK harus sudah ada di HP — adb push tidak tersedia dari shell ini)"
                )
            argLower.startsWith("uninstall ") -> {
                val pkg = args.split(Regex("\\s+")).lastOrNull().orEmpty()
                if (pkg.isEmpty()) {
                    ResolvedCommand.Message("adb uninstall butuh nama paket, contoh: adb uninstall com.example.app")
                } else {
                    ResolvedCommand.Shell(
                        "pm uninstall -k --user 0 $pkg",
                        "dijalankan sebagai: pm uninstall -k --user 0 $pkg"
                    )
                }
            }
            argLower.startsWith("push ") || argLower.startsWith("pull ") ->
                ResolvedCommand.Message(
                    "adb ${if (argLower.startsWith("push")) "push" else "pull"} tidak bisa dari shell HP: " +
                        "file di PC tidak terjangkau dari sini. Kalau file-nya sudah ada di HP, pakai cp/cat langsung."
                )
            argLower.startsWith("connect ") || argLower == "disconnect" ->
                ResolvedCommand.Message("Koneksi diatur dari halaman Koneksi di aplikasi, bukan dari Terminal.")
            else -> ResolvedCommand.Message(
                "Perintah adb '$args' tidak ada padanannya di shell HP. " +
                    "Yang didukung: shell, reboot, install, uninstall, devices."
            )
        }
    }
    if (lower == "fastboot" || lower.startsWith("fastboot ")) {
        val args = cmd.substring(8).trim()
        val argLower = args.lowercase()
        return when {
            argLower == "reboot-bootloader" || argLower == "reboot fastboot" ->
                ResolvedCommand.Shell(
                    "reboot bootloader",
                    "dijalankan sebagai: reboot bootloader (fastboot tidak ada di HP; reboot bootloader untuk masuk mode fastboot)"
                )
            argLower == "reboot" || argLower.startsWith("reboot ") ->
                ResolvedCommand.Shell(
                    "reboot" + args.substring(6),
                    "dijalankan sebagai: reboot${args.substring(6)} (fastboot tidak ada di HP; reboot bootloader untuk masuk mode fastboot)"
                )
            argLower == "devices" ->
                ResolvedCommand.Message("fastboot devices hanya bisa dari PC saat HP di mode bootloader. Dari shell HP, perintah ini tidak ada.")
            args.isEmpty() ->
                ResolvedCommand.Message("fastboot tidak ada di HP (tool PC + bootloader). Yang bisa: fastboot reboot -> reboot; fastboot reboot bootloader -> reboot bootloader.")
            else ->
                ResolvedCommand.Message(
                    "Perintah fastboot '$args' tidak bisa dijalankan dari HP — fastboot hanya ada di PC dan di bootloader. " +
                        "Untuk masuk mode fastboot: reboot bootloader."
                )
        }
    }
    if (lower == "reboot-bootloader" || lower == "reboot fastboot") {
        return ResolvedCommand.Shell("reboot bootloader")
    }
    if (lower == "su" || lower.startsWith("su ") || lower == "sudo" || lower.startsWith("sudo ")) {
        return ResolvedCommand.Message(
            "Tidak ada root di sini: shell DrxTool jalan sebagai user shell (UID 2000), bukan root. Perintah su/sudo tidak tersedia."
        )
    }
    return ResolvedCommand.Shell(cmd)
}

class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val adb = DrxContainer.adb
    val status: StateFlow<AdbStatus> = adb.status
    /** Riwayat perintah (scrollback): perintah baru ditambah di akhir,
     *  bukan menimpa output sebelumnya. Dibatasi 50 entri terakhir. */
    private val _entries = MutableStateFlow<List<TerminalEntry>>(emptyList())
    val entries: StateFlow<List<TerminalEntry>> = _entries.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun resolveTypedCommand(raw: String): ResolvedCommand =
        resolveTerminalCommand(raw, adb.connectedHost)

    fun run(command: String) {
        val cmd = command.trim()
        if (cmd.isEmpty() || _busy.value) return
        viewModelScope.launch {
            _busy.value = true
            when (val resolved = resolveTypedCommand(cmd)) {
                is ResolvedCommand.Shell -> {
                    val result = adb.runShell(resolved.command)
                    val body = result.output.ifEmpty { "(tidak ada output)" }
                    val text = if (resolved.note != null) "[${resolved.note}]\n$body" else body
                    _entries.value = (_entries.value + TerminalEntry(cmd, text)).takeLast(50)
                }
                is ResolvedCommand.Message -> {
                    _entries.value = (_entries.value + TerminalEntry(cmd, resolved.text)).takeLast(50)
                }
            }
            _busy.value = false
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}
