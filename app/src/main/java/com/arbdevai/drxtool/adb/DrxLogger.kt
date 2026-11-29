package com.arbdevai.drxtool.adb

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LogEntry(
    val timestamp: Long,
    val level: String,
    val tag: String,
    val message: String,
    /** Baris mentah dari file log (dipakai saat memuat ulang setelah restart/crash). */
    val rawLine: String? = null
) {
    fun format(): String {
        rawLine?.let { return it }
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
        return "$time $level/$tag: $message"
    }
}

/**
 * Log aplikasi: buffer di memori (500 entri terakhir) + file
 * filesDir/logs/drxtool.log. Dipakai user untuk menyalin error dan
 * mengirimkannya saat lapor bug. Bukan logcat sistem, hanya kejadian
 * aplikasi sendiri (pairing, koneksi, shell ADB, aksi debloat).
 * Isi file dimuat ulang saat startup, jadi log tetap ada walaupun
 * aplikasi sebelumnya force-close.
 */
object DrxLogger {
    private const val MAX_ENTRIES = 500
    /** File dipotong ke 500 baris terakhir kalau sudah melebihi ukuran ini. */
    private const val MAX_FILE_BYTES = 256 * 1024L
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()
    private var logFile: File? = null

    fun init(context: Context) {
        try {
            val dir = File(context.filesDir, "logs")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "drxtool.log")
            if (!file.exists()) file.createNewFile()
            logFile = file
            // Muat ulang isi file supaya log dari sesi sebelumnya (termasuk
            // sebelum crash) tetap terlihat di layar Log. Tiap baris dapat
            // timestamp unik, karena LazyColumn memakai timestamp sebagai key
            // — timestamp 0 yang sama untuk semua baris akan melempar
            // IllegalArgumentException dan membuat layar Log ikut crash.
            val allLines = file.readLines()
            val lines = allLines.takeLast(MAX_ENTRIES)
            if (lines.size < allLines.size) {
                // File lama sudah kepanjangan: potong ke 500 baris terakhir
                // supaya startup berikutnya tidak makin lambat.
                file.writeText(lines.joinToString("\n") + "\n")
            }
            if (lines.isNotEmpty()) {
                val now = System.currentTimeMillis()
                _entries.value = lines.mapIndexed { index, line ->
                    LogEntry(now - (lines.size - index), "", "", "", rawLine = line)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun log(level: String, tag: String, message: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message)
        _entries.value = (_entries.value + entry).takeLast(MAX_ENTRIES)
        synchronized(this) {
            try {
                logFile?.let { file ->
                    if (file.length() > MAX_FILE_BYTES) {
                        file.writeText(_entries.value.joinToString("\n") { it.format() } + "\n")
                    } else {
                        file.appendText(entry.format() + "\n")
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun d(tag: String, message: String) = log("D", tag, message)
    fun i(tag: String, message: String) = log("I", tag, message)
    fun w(tag: String, message: String) = log("W", tag, message)
    fun e(tag: String, message: String) = log("E", tag, message)

    fun clear() {
        _entries.value = emptyList()
        try {
            logFile?.writeText("")
        } catch (_: Exception) {
        }
    }

    fun formatAll(): String = _entries.value.joinToString("\n") { it.format() }
}
