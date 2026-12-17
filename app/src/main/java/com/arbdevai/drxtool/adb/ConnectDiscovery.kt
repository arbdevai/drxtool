package com.arbdevai.drxtool.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

data class DiscoveredConnect(val host: String, val port: Int)

/** Mendeteksi layanan connect Wireless Debugging (_adb-tls-connect._tcp)
 *  lewat mDNS — dipakai untuk menemukan port connect HP target tanpa
 *  mengetik manual. Beda dengan layanan pairing yang cuma muncul saat
 *  dialog pairing terbuka, layanan connect diiklankan selama Wireless
 *  Debugging nyala, jadi biasanya sudah ketemu sebelum pairing dimulai.
 *
 *  Satu nilai terakhir yang disimpan (seperti PairingDiscovery): kalau
 *  ada dua HP yang mengiklankan layanan connect, yang dipakai adalah
 *  yang host-nya cocok dengan host yang di-pair (lihat
 *  resolveConnectPort) — jangan pernah memakai port dari host lain. */
class ConnectDiscovery(context: Context) {
    private val nsdManager =
        context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val _discovered = MutableStateFlow<DiscoveredConnect?>(null)
    val discovered: StateFlow<DiscoveredConnect?> = _discovered.asStateFlow()
    private var discovering = false
    /** Nama layanan yang sedang ditampilkan di _discovered — dipakai untuk
     *  membedakan "layanan ini hilang" dari "layanan lain masih ada". */
    private var discoveredServiceName: String? = null

    private val resolveListener = object : NsdManager.ResolveListener {
        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            DrxLogger.d("ConnectDisc", "Resolve connect gagal: $errorCode")
        }

        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
            val host = serviceInfo.host?.hostAddress
            val port = serviceInfo.port
            if (host != null && port > 0) {
                val previous = _discovered.value
                _discovered.value = DiscoveredConnect(host, port)
                discoveredServiceName = serviceInfo.serviceName
                if (previous?.host != host || previous.port != port) {
                    DrxLogger.d("ConnectDisc", "Layanan connect ditemukan: $host:$port")
                }
            }
        }
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            DrxLogger.d("ConnectDisc", "Mencari layanan connect...")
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
                DrxLogger.d(
                    "ConnectDisc",
                    "Layanan connect hilang: ${lost?.host}:${lost?.port}"
                )
            }
        }

        override fun onDiscoveryStopped(serviceType: String) {
            discovering = false
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            DrxLogger.e("ConnectDisc", "Discovery connect gagal dimulai: $errorCode")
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
                "_adb-tls-connect._tcp",
                NsdManager.PROTOCOL_DNS_SD,
                discoveryListener
            )
        } catch (e: Exception) {
            DrxLogger.e("ConnectDisc", "discoverServices gagal: ${e.message}")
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

    /** Tunggu sampai layanan connect untuk host ini ditemukan (atau
     *  timeout) — dipakai receiver notifikasi yang tidak punya StateFlow
     *  yang diamati layar. Kalau layanan yang sedang tampil ternyata
     *  host lain, tunggu sampai ada yang cocok atau timeout. */
    suspend fun awaitFor(host: String, timeoutMillis: Long): DiscoveredConnect? {
        return try {
            withTimeoutOrNull(timeoutMillis) {
                discovered.first { it != null && sameHost(it.host, host) }
            }
        } catch (_: Exception) {
            null
        }
    }
}
