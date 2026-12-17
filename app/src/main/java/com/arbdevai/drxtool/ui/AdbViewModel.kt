package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.adb.AdbOutcome
import com.arbdevai.drxtool.adb.DrxLogger
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.adb.ConnectDiscovery
import com.arbdevai.drxtool.adb.DiscoveredConnect
import com.arbdevai.drxtool.adb.DiscoveredPairing
import com.arbdevai.drxtool.adb.HotspotManager
import com.arbdevai.drxtool.adb.HotspotState
import com.arbdevai.drxtool.adb.PairFollowUp
import com.arbdevai.drxtool.adb.PairingDiscovery
import com.arbdevai.drxtool.adb.PairingNotificationManager
import com.arbdevai.drxtool.adb.chainConnectFailedMessage
import com.arbdevai.drxtool.adb.pairFollowUp
import com.arbdevai.drxtool.adb.localIpv4Addresses
import com.arbdevai.drxtool.adb.resolveConnectPort
import com.arbdevai.drxtool.adb.shouldTryLoopbackFallback
import com.arbdevai.drxtool.data.ConnectPrefs
import com.arbdevai.drxtool.data.SavedConnect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AdbViewModel(application: Application) : AndroidViewModel(application) {
    private val adb = DrxContainer.adb
    val status: StateFlow<AdbStatus> = adb.status
    private val _lastResult = MutableStateFlow("")
    val lastResult: StateFlow<String> = _lastResult.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val discovery = PairingDiscovery(application.applicationContext)
    val discoveredPairing: StateFlow<DiscoveredPairing?> = discovery.discovered
    /** Layanan connect yang diiklankan HP target (v1.4.8) — dipakai
     *  untuk menemukan port connect tanpa mengetik manual. */
    private val connectDiscovery = ConnectDiscovery(application.applicationContext)
    val discoveredConnect: StateFlow<DiscoveredConnect?> = connectDiscovery.discovered
    /** Hotspot lokal dari HP ini (v1.4.8) — pengganti router WiFi. */
    private val hotspot = HotspotManager(application.applicationContext)
    val hotspotState: StateFlow<HotspotState> = hotspot.state
    private val connectPrefs = ConnectPrefs(application.applicationContext)
    /** Host & port terakhir yang dipakai — form Koneksi terisi otomatis. */
    val savedConnect: Flow<SavedConnect> = connectPrefs.saved
    private val _pairedRemoteHost = MutableStateFlow<String?>(null)
    /** Host perangkat lain yang sudah berhasil di-pair tapi belum
     *  tersambung — port pairing sudah tidak berlaku, user harus
     *  memasukkan port connect-nya di bagian Sambung manual. */
    val pairedRemoteHost: StateFlow<String?> = _pairedRemoteHost.asStateFlow()

    fun clearPairedRemoteHost() {
        _pairedRemoteHost.value = null
    }

    init {
        viewModelScope.launch {
            discoveredPairing.collect { found ->
                if (status.value == AdbStatus.Connected) return@collect
                if (found != null) {
                    PairingNotificationManager.showServiceFound(
                        getApplication(),
                        found.host,
                        found.port
                    )
                } else {
                    // Layanan hilang = dialog tertutup/port berubah:
                    // notifikasi berisi port basi harus ditarik supaya
                    // kode tidak dikirim ke port yang sudah mati
                    // (v1.4.10), kembali ke keadaan mencari.
                    PairingNotificationManager.showSearching(getApplication())
                }
            }
        }
        viewModelScope.launch {
            status.collect { s ->
                if (s == AdbStatus.Connected) {
                    PairingNotificationManager.dismiss(getApplication())
                }
            }
        }
    }

    fun startDiscovery(showNotification: Boolean = true) {
        discovery.start()
        connectDiscovery.start()
        if (showNotification && status.value != AdbStatus.Connected) {
            PairingNotificationManager.showSearching(getApplication())
        }
    }

    fun stopDiscovery() {
        discovery.stop()
        connectDiscovery.stop()
        PairingNotificationManager.dismiss(getApplication())
    }

    /** Nyalakan hotspot lokal dari HP ini (pengganti router WiFi). */
    fun startHotspot() {
        hotspot.start()
    }

    /** Matikan hotspot lokal. */
    fun stopHotspot() {
        hotspot.stop()
    }

    /** Matikan hotspot saat meninggalkan layar Sambung perangkat —
     *  TAPI hanya kalau ADB sedang tidak terhubung. Kalau terhubung,
     *  koneksi ADB itu berjalan lewat jaringan hotspot ini; mematikannya
     *  akan memutuskan koneksi. Hotspot tetap dimatikan saat ViewModel
     *  dibersihkan (aplikasi keluar) dan lewat tombol "Matikan hotspot". */
    fun stopHotspotOnLeave() {
        if (status.value != AdbStatus.Connected) hotspot.stop()
    }

    override fun onCleared() {
        discovery.stop()
        connectDiscovery.stop()
        hotspot.stop()
        PairingNotificationManager.dismiss(getApplication())
        super.onCleared()
    }

    /** Pair lalu sambung — SATU ketukan untuk loopback MAUPUN HP lain
     *  (v1.4.8). Kalau pairing ke IP HP ini sendiri gagal, coba sekali
     *  lagi ke 127.0.0.1 sebelum menyerah (adbd tidak selalu menerima
     *  loopback, dan sebaliknya) — fallback itu TIDAK dipakai untuk HP
     *  orang lain (v1.4.10). Langkah setelah pairing
     *  ditentukan dari host yang BERHASIL di-pair: perangkat ini
     *  langsung auto-connect; perangkat lain dirantai ke connect
     *  otomatis dengan port connect dari discovery layanan connect
     *  atau yang tersimpan — hanya kalau port tidak ketemu, user isi
     *  manual di Bagian 2. Kalau rantai gagal di langkah connect
     *  padahal pairing sudah sukses, JANGAN pairing ulang — hanya
     *  connect yang gagal, dan kartu panduan + Bagian 2 tetap jadi
     *  fallback (port bisa dibetulkan manual). */
    fun pair(host: String, port: Int, code: String, fromDiscovery: Boolean = false) {
        viewModelScope.launch {
            _busy.value = true
            // Sumber port dicatat supaya log berikutnya langsung
            // membuktikan tombol memakai deteksi segar atau manual
            // (v1.4.10, pelajaran log port basi 2026-12-17). Kode 6
            // digit tidak pernah dicatat.
            DrxLogger.i(
                "ADB",
                "Pair ditekan: $host:$port " +
                    if (fromDiscovery) "(deteksi otomatis)" else "(isi manual)"
            )
            var pairedHost = host.trim()
            var result = adb.pair(host, port, code)
            // Fallback loopback HANYA untuk HP ini sendiri (host = IP
            // WiFi HP ini). Untuk HP orang lain fallback itu menembak
            // HP sendiri dengan port HP lain — pasti refused dan
            // menggandakan error (v1.4.10).
            if (!result.success && shouldTryLoopbackFallback(host, localIpv4Addresses())) {
                DrxLogger.i("ADB", "Pair ke IP sendiri gagal, coba loopback 127.0.0.1:$port")
                _lastResult.value = "Pair ke $host gagal, coba 127.0.0.1..."
                result = adb.pair("127.0.0.1", port, code)
                if (result.success) pairedHost = "127.0.0.1"
            }
            _lastResult.value = result.output
            if (result.success) {
                connectPrefs.savePair(pairedHost, port)
                when (val followUp = pairFollowUp(pairedHost)) {
                    is PairFollowUp.AutoConnect -> {
                        _lastResult.value = "Pairing berhasil. Menghubungkan..."
                        val connResult: AdbOutcome = adb.connectAuto()
                        _lastResult.value = connResult.output
                    }
                    is PairFollowUp.ManualConnect -> {
                        val saved = connectPrefs.saved.first()
                        val connectPort = resolveConnectPort(
                            followUp.host,
                            connectDiscovery.discovered.value,
                            saved
                        )
                        if (connectPort != null) {
                            _lastResult.value = "Pairing berhasil. Menghubungkan ke ${followUp.host}:$connectPort..."
                            val connResult = adb.connectManual(followUp.host, connectPort)
                            if (connResult.success) {
                                connectPrefs.saveConnect(followUp.host, connectPort)
                                _pairedRemoteHost.value = null
                                _lastResult.value = connResult.output
                            } else {
                                _pairedRemoteHost.value = followUp.host
                                _lastResult.value = chainConnectFailedMessage(followUp.host, connectPort)
                            }
                        } else {
                            _pairedRemoteHost.value = followUp.host
                            _lastResult.value = "Pairing ke ${followUp.host} berhasil. " +
                                "Masukkan port connect HP target di bagian Sambung manual, lalu ketuk Sambung."
                        }
                    }
                }
            }
            _busy.value = false
        }
    }

    fun connectAuto() {
        viewModelScope.launch {
            _busy.value = true
            val result: AdbOutcome = adb.connectAuto()
            _lastResult.value = result.output
            _busy.value = false
        }
    }

    fun connectManual(host: String, port: Int) {
        viewModelScope.launch {
            _busy.value = true
            connectPrefs.saveConnect(host, port)
            val result = adb.connectManual(host, port)
            if (result.success) _pairedRemoteHost.value = null
            _lastResult.value = result.output
            _busy.value = false
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            adb.disconnect()
            _pairedRemoteHost.value = null
            _lastResult.value = "Terputus dari ADB."
        }
    }

    fun resetKeys() {
        viewModelScope.launch {
            _busy.value = true
            adb.resetKeys()
            _pairedRemoteHost.value = null
            _lastResult.value = "Kunci ADB dihapus. Pairing ulang diperlukan."
            _busy.value = false
        }
    }
}
