package com.arbdevai.drxtool.adb

import android.Manifest
import android.content.Context
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Status hotspot lokal dari HP ini (v1.4.8). */
sealed interface HotspotState {
    data object Idle : HotspotState
    data object Starting : HotspotState
    data class Active(val ssid: String, val password: String) : HotspotState
    data class Failed(val message: String) : HotspotState
}

/** Izin runtime yang harus diminta sebelum menyalakan hotspot lokal:
 *  API 33+ pakai NEARBY_WIFI_DEVICES, di bawahnya ACCESS_FINE_LOCATION.
 *  CHANGE_WIFI_STATE adalah izin normal (install-time) dan tidak perlu
 *  diminta saat runtime. */
fun hotspotRuntimePermission(sdkInt: Int): String =
    if (sdkInt >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES
    else Manifest.permission.ACCESS_FINE_LOCATION

/** Pesan kegagalan startLocalOnlyHotspot dari kode error callback. */
fun hotspotErrorMessage(errorCode: Int): String = when (errorCode) {
    WifiManager.LocalOnlyHotspotCallback.ERROR_NO_CHANNEL ->
        "Perangkat tidak bisa mengalokasikan kanal WiFi untuk hotspot."
    WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE ->
        "Mode WiFi tidak cocok — matikan tethering/hotspot biasa dulu, lalu coba lagi."
    WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED ->
        "Perangkat atau operator melarang hotspot di HP ini."
    else -> "Hotspot gagal dinyalakan (kode $errorCode)."
}

/** SSID/password di WifiConfiguration tersimpan dengan tanda kutip —
 *  buang kutipnya sebelum ditampilkan atau disalin. */
fun unquoteWifiString(value: String?): String {
    if (value.isNullOrEmpty()) return ""
    return if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
        value.substring(1, value.length - 1)
    } else {
        value
    }
}

/** Teks kredensial untuk disalin sekaligus (SSID + password). */
fun formatHotspotCredentials(ssid: String, password: String): String =
    "SSID: $ssid\nPassword: $password"

/** Hotspot lokal saja (tanpa internet) dari HP ini — pengganti router
 *  WiFi supaya HP lain bisa gabung lalu pairing ADB seperti biasa.
 *  Pakai API publik WifiManager.startLocalOnlyHotspot (API 26+):
 *  SSID + password dibuat acak oleh sistem dan dibaca dari
 *  reservasi — JANGAN coba mengatur SSID sendiri lewat hidden API.
 *  Hotspot mati sendiri kalau aplikasi mati (reservasi ditutup);
 *  user juga bisa mematikannya dari Pengaturan (onStopped). */
class HotspotManager(context: Context) {
    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val _state = MutableStateFlow<HotspotState>(HotspotState.Idle)
    val state: StateFlow<HotspotState> = _state.asStateFlow()
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    /** True kalau stop() sudah diminta — melindungi dari balapan
     *  start lalu stop cepat: callback onStarted yang datang belakangan
     *  langsung menutup reservasinya, bukan malah mengaktifkan hotspot. */
    @Volatile
    private var stopRequested = false

    fun start() {
        if (_state.value is HotspotState.Active || _state.value is HotspotState.Starting) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _state.value = HotspotState.Failed("Hotspot lokal butuh Android 8 atau lebih baru.")
            return
        }
        stopRequested = false
        _state.value = HotspotState.Starting
        try {
            wifiManager.startLocalOnlyHotspot(
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                        if (stopRequested) {
                            try { res.close() } catch (_: Exception) { }
                            return
                        }
                        reservation = res
                        val config: WifiConfiguration? = try {
                            res.wifiConfiguration
                        } catch (_: Exception) {
                            null
                        }
                        val ssid = unquoteWifiString(config?.SSID)
                        val password = unquoteWifiString(config?.preSharedKey)
                        _state.value = HotspotState.Active(ssid, password)
                        DrxLogger.i("Hotspot", "Hotspot lokal nyala: SSID=$ssid")
                    }

                    override fun onStopped() {
                        reservation = null
                        _state.value = HotspotState.Idle
                        DrxLogger.i("Hotspot", "Hotspot lokal mati.")
                    }

                    override fun onFailed(reason: Int) {
                        reservation = null
                        if (!stopRequested) {
                            _state.value = HotspotState.Failed(hotspotErrorMessage(reason))
                        } else {
                            _state.value = HotspotState.Idle
                        }
                        DrxLogger.e("Hotspot", "Hotspot gagal: $reason")
                    }
                },
                null
            )
        } catch (e: SecurityException) {
            reservation = null
            _state.value = HotspotState.Failed(
                "Izin perangkat sekitar/lokasi belum diberikan — hotspot tidak bisa dinyalakan."
            )
            DrxLogger.e("Hotspot", "SecurityException: ${e.message}")
        } catch (e: Exception) {
            reservation = null
            _state.value = HotspotState.Failed(
                "Hotspot gagal dinyalakan: ${e.message ?: e.javaClass.simpleName}"
            )
            DrxLogger.e("Hotspot", "start gagal: ${e.message}")
        }
    }

    fun stop() {
        stopRequested = true
        try {
            reservation?.close()
        } catch (_: Exception) {
        }
        reservation = null
        if (_state.value !is HotspotState.Idle) _state.value = HotspotState.Idle
    }
}
