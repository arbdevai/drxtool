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
import kotlinx.coroutines.sync.Mutex

data class DeviceInfo(
    val model: String,
    val brand: String,
    val androidVersion: String,
    val sdk: String,
    val abi: String,
    val batteryLevel: String,
    val batteryStatus: String,
    val batteryTemp: String,
    val uptime: String
)

private fun parseBatteryValue(output: String, key: String): String {
    for (line in output.lines()) {
        val trimmed = line.trim()
        if (trimmed.startsWith("$key:")) return trimmed.removePrefix("$key:").trim()
    }
    return "-"
}

private fun parsePropValue(output: String, key: String): String {
    for (line in output.lines()) {
        val trimmed = line.trim()
        if (trimmed.startsWith("$key=")) return trimmed.removePrefix("$key=").trim()
    }
    return "-"
}

/** Versi Android dari SDK — kanonik. getprop ro.build.version.release
 *  terbukti tidak bisa dipercaya: log user 2026-11-29 menunjukkan REL=9
 *  padahal SDK=34 (Android 14). */
internal fun versionFromSdk(sdk: String): String = when (sdk) {
    "30" -> "11"
    "31" -> "12"
    "32" -> "12L"
    "33" -> "13"
    "34" -> "14"
    "35" -> "15"
    "36" -> "16"
    "37" -> "17"
    else -> ""
}

private fun formatUptimeSeconds(raw: String): String {
    val seconds = raw.trim().split(' ').firstOrNull()?.toDoubleOrNull() ?: return "-"
    val days = (seconds / 86400).toInt()
    val hours = ((seconds % 86400) / 3600).toInt()
    val minutes = ((seconds % 3600) / 60).toInt()
    return buildString {
        if (days > 0) append("$days hari ")
        if (hours > 0 || days > 0) append("$hours jam ")
        append("$minutes mnt")
    }.trim()
}

class DeviceViewModel(application: Application) : AndroidViewModel(application) {
    private val adb = DrxContainer.adb
    val status: StateFlow<AdbStatus> = adb.status
    private val _info = MutableStateFlow<DeviceInfo?>(null)
    val info: StateFlow<DeviceInfo?> = _info.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    // Pengaman: refresh tidak boleh jalan dua kali barengan. Sebelumnya
    // init + status collector sama-sama memanggil refresh(), dan log
    // membuktikan semua perintah shell jalan dua kali di detik yang sama.
    private val refreshMutex = Mutex()

    init {
        // Hanya dari perubahan status. StateFlow langsung meng-emit nilai
        // saat ini saat collect dimulai, jadi kalau ViewModel dibuat setelah
        // connect, refresh tetap jalan sekali.
        viewModelScope.launch {
            adb.status.collect { status ->
                when (status) {
                    AdbStatus.Connected -> refresh()
                    AdbStatus.Disconnected -> _info.value = null
                    else -> {}
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (!adb.isConnected()) return@launch
            if (!refreshMutex.tryLock()) return@launch
            try {
                _loading.value = true
                // Satu panggilan shell untuk semua getprop + uptime, bukan
                // 7 panggilan berurutan. Dulu tiap perintah makan detik,
                // jadi layar cuma nunjukin skeleton lama sekali.
                val propsOut = adb.runShell(
                    "echo MODEL=\$(getprop ro.product.model);" +
                        " echo BRAND=\$(getprop ro.product.brand);" +
                        " echo REL=\$(getprop ro.build.version.release);" +
                        " echo SDK=\$(getprop ro.build.version.sdk);" +
                        " echo ABI=\$(getprop ro.product.cpu.abi);" +
                        " echo UP=\$(cat /proc/uptime)"
                ).output
                val model = parsePropValue(propsOut, "MODEL").ifEmpty { "-" }
                val brand = parsePropValue(propsOut, "BRAND").ifEmpty { "-" }
                val sdk = parsePropValue(propsOut, "SDK").ifEmpty { "-" }
                // Versi dari SDK dulu; getprop REL cuma fallback kalau SDK
                // tidak dikenal, karena REL terbukti salah di perangkat user.
                val androidVersion = versionFromSdk(sdk)
                    .ifEmpty { parsePropValue(propsOut, "REL").ifEmpty { "-" } }
                val abi = parsePropValue(propsOut, "ABI").ifEmpty { "-" }
                val uptimeRaw = parsePropValue(propsOut, "UP")
                val batteryOut = adb.runShell("dumpsys battery").output
                val level = parseBatteryValue(batteryOut, "level")
                val statusCode = parseBatteryValue(batteryOut, "status")
                val batteryStatus = when (statusCode) {
                    "2" -> "Mengisi daya"
                    // Status 3 = discharging (baterai dipakai), bukan
                    // "tidak mengisi" — 4 yang berarti not charging.
                    "3" -> "Dipakai"
                    "4" -> "Tidak mengisi"
                    "5" -> "Penuh"
                    else -> "-"
                }
                val tempRaw = parseBatteryValue(batteryOut, "temperature").toIntOrNull()
                val batteryTemp = if (tempRaw != null) String.format(java.util.Locale.US, "%.1f C", tempRaw / 10.0) else "-"
                _info.value = DeviceInfo(
                    model = model,
                    brand = brand,
                    androidVersion = androidVersion,
                    sdk = sdk,
                    abi = abi,
                    batteryLevel = if (level == "-") "-" else "$level%",
                    batteryStatus = batteryStatus,
                    batteryTemp = batteryTemp,
                    uptime = formatUptimeSeconds(uptimeRaw)
                )
            } finally {
                _loading.value = false
                refreshMutex.unlock()
            }
        }
    }
}
