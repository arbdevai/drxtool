package com.arbdevai.drxtool.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiscoveredPairing(val host: String, val port: Int)

/**
 * Mendeteksi layanan pairing Wireless Debugging (_adb-tls-pairing._tcp)
 * lewat mDNS saat dialog "Pair device with pairing code" terbuka di
 * Settings. Kalau ketemu, port pairing terisi otomatis — user tinggal
 * mengetik kode 6 digit. Kalau tidak ketemu (mis. dialog belum dibuka),
 * port diisi manual seperti biasa.
 */
class PairingDiscovery(context: Context) {
    private val nsdManager =
        context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val _discovered = MutableStateFlow<DiscoveredPairing?>(null)
    val discovered: StateFlow<DiscoveredPairing?> = _discovered.asStateFlow()
    private var discovering = false
    /** Nama layanan yang sedang ditampilkan di _discovered — dipakai untuk
     *  membedakan "layanan ini hilang" dari "layanan lain masih ada". */
    private var discoveredServiceName: String? = null

    private val resolveListener = object : NsdManager.ResolveListener {
        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            DrxLogger.d("Pairing", "Resolve pairing gagal: $errorCode")
        }

        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
            val host = serviceInfo.host?.hostAddress
            val port = serviceInfo.port
            if (host != null && port > 0) {
                val previous = _discovered.value
                _discovered.value = DiscoveredPairing(host, port)
                discoveredServiceName = serviceInfo.serviceName
                if (previous?.host != host || previous.port != port) {
                    DrxLogger.d("Pairing", "Layanan pairing ditemukan: $host:$port")
                }
            }
        }
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            DrxLogger.d("Pairing", "Mencari layanan pairing...")
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            try {
                nsdManager.resolveService(serviceInfo, resolveListener)
            } catch (_: Exception) {
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            // Hanya hapus kalau layanan yang hilang adalah yang sedang
            // ditampilkan — layanan lain yang masih ter-resolve tetap berlaku.
            if (serviceInfo.serviceName == discoveredServiceName) {
                val lost = _discovered.value
                _discovered.value = null
                discoveredServiceName = null
                // Port pairing ephemeral: layanan hilang = dialog
                // tertutup/port berubah, deteksi lama jadi basi dan
                // tidak boleh dipakai tombol Pair lagi (v1.4.10).
                DrxLogger.d(
                    "Pairing",
                    "Layanan pairing hilang: ${lost?.host}:${lost?.port} " +
                        "(dialog tertutup/port berubah, deteksi basi)"
                )
            }
        }

        override fun onDiscoveryStopped(serviceType: String) {
            discovering = false
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            DrxLogger.e("Pairing", "Discovery pairing gagal dimulai: $errorCode")
            discovering = false
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            discovering = false
        }
    }

    fun start() {
        if (discovering) return
        discovering = true
        try {
            nsdManager.discoverServices(
                "_adb-tls-pairing._tcp",
                NsdManager.PROTOCOL_DNS_SD,
                discoveryListener
            )
        } catch (e: Exception) {
            DrxLogger.e("Pairing", "discoverServices gagal: ${e.message}")
            discovering = false
        }
    }

    fun stop() {
        if (!discovering) return
        try {
            nsdManager.stopServiceDiscovery(discoveryListener)
        } catch (_: Exception) {
        }
        discovering = false
    }
}
