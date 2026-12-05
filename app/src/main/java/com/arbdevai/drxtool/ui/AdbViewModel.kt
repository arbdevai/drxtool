package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.adb.AdbOutcome
import com.arbdevai.drxtool.adb.DrxLogger
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.adb.DiscoveredPairing
import com.arbdevai.drxtool.adb.PairFollowUp
import com.arbdevai.drxtool.adb.PairingDiscovery
import com.arbdevai.drxtool.adb.PairingNotificationManager
import com.arbdevai.drxtool.adb.pairFollowUp
import com.arbdevai.drxtool.data.ConnectPrefs
import com.arbdevai.drxtool.data.SavedConnect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
                if (found != null && status.value != AdbStatus.Connected) {
                    PairingNotificationManager.showServiceFound(
                        getApplication(),
                        found.host,
                        found.port
                    )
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
        if (showNotification && status.value != AdbStatus.Connected) {
            PairingNotificationManager.showSearching(getApplication())
        }
    }

    fun stopDiscovery() {
        discovery.stop()
        PairingNotificationManager.dismiss(getApplication())
    }

    override fun onCleared() {
        discovery.stop()
        PairingNotificationManager.dismiss(getApplication())
        super.onCleared()
    }

    /** Pair lalu sambung. Kalau pairing ke host hasil discovery gagal,
     *  coba sekali lagi ke 127.0.0.1 sebelum menyerah (adbd tidak selalu
     *  menerima loopback, dan sebaliknya). Langkah setelah pairing
     *  ditentukan dari host yang BERHASIL di-pair (v1.4.7): perangkat
     *  ini langsung auto-connect; perangkat lain TIDAK — port pairing
     *  sudah tidak berlaku, user memasukkan port connect manual. */
    fun pair(host: String, port: Int, code: String) {
        viewModelScope.launch {
            _busy.value = true
            DrxLogger.i("ADB", "Pair ditekan: $host:$port")
            var pairedHost = host.trim()
            var result = adb.pair(host, port, code)
            if (!result.success && host != "127.0.0.1") {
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
                        _pairedRemoteHost.value = followUp.host
                        _lastResult.value = "Pairing ke ${followUp.host} berhasil. " +
                            "Masukkan port connect HP target di bagian Sambung manual, lalu ketuk Sambung."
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
