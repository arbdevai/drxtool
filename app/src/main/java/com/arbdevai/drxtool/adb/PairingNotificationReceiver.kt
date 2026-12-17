package com.arbdevai.drxtool.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.data.ConnectPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PairingNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PairingNotificationManager.ACTION_DISMISS -> {
                PairingNotificationManager.dismiss(context)
            }
            PairingNotificationManager.ACTION_PAIR_REPLY -> {
                val host = intent.getStringExtra(PairingNotificationManager.EXTRA_HOST) ?: "127.0.0.1"
                val port = intent.getIntExtra(PairingNotificationManager.EXTRA_PORT, -1)
                val bundle = RemoteInput.getResultsFromIntent(intent)
                val code = bundle?.getCharSequence(PairingNotificationManager.KEY_PAIRING_CODE)?.toString()?.trim()

                if (port <= 0 || code.isNullOrEmpty()) {
                    PairingNotificationManager.showPairingFailed(context, "Port atau kode pairing tidak valid.")
                    return
                }

                val appContext = context.applicationContext
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        PairingNotificationManager.showPairingInProgress(appContext)
                        // Kode pairing TIDAK ditulis ke log (PRD: kode tidak disimpan).
                        DrxLogger.i("PairingNotif", "Pairing dari notifikasi ke $host:$port")
                        val adb = DrxContainer.adb
                        var pairedHost = host
                        var result = adb.pair(host, port, code)
                        // Fallback loopback hanya untuk HP ini sendiri;
                        // untuk HP orang lain itu menembak HP sendiri
                        // dengan port HP lain (v1.4.10).
                        if (!result.success &&
                            shouldTryLoopbackFallback(host, localIpv4Addresses())
                        ) {
                            DrxLogger.i("PairingNotif", "Pair ke IP sendiri gagal, coba loopback 127.0.0.1:$port")
                            result = adb.pair("127.0.0.1", port, code)
                            if (result.success) pairedHost = "127.0.0.1"
                        }

                        if (result.success) {
                            // Langkah setelah pairing ditentukan dari host
                            // (v1.4.7): perangkat ini langsung auto-connect.
                            // Perangkat lain dirantai ke connect otomatis
                            // (v1.4.8): port connect dicari dari discovery
                            // layanan connect, lalu yang tersimpan — hanya
                            // kalau tidak ketemu, user buka aplikasi dan
                            // isi port connect manual.
                            when (val followUp = pairFollowUp(pairedHost)) {
                                is PairFollowUp.AutoConnect -> {
                                    DrxLogger.i("PairingNotif", "Pairing berhasil, mencoba auto-connect...")
                                    val connResult = adb.connectAuto()
                                    PairingNotificationManager.showPairingSuccess(
                                        appContext,
                                        if (connResult.success) "Terhubung ke ADB (Shell UID 2000)"
                                        else "Pairing sukses! Buka aplikasi untuk connect."
                                    )
                                }
                                is PairFollowUp.ManualConnect -> {
                                    val connectPort = resolveRemoteConnectPort(appContext, followUp.host)
                                    if (connectPort != null) {
                                        DrxLogger.i("PairingNotif", "Pairing berhasil, mencoba connect ke ${followUp.host}:$connectPort...")
                                        val connResult = adb.connectManual(followUp.host, connectPort)
                                        if (connResult.success) {
                                            ConnectPrefs(appContext).saveConnect(followUp.host, connectPort)
                                            PairingNotificationManager.showPairingSuccess(
                                                appContext,
                                                "Terhubung ke ADB (Shell UID 2000)"
                                            )
                                        } else {
                                            PairingNotificationManager.showPairingSuccess(
                                                appContext,
                                                "Pairing sukses, connect gagal. Buka aplikasi, perbaiki port connect — tidak perlu pairing ulang."
                                            )
                                        }
                                    } else {
                                        PairingNotificationManager.showPairingSuccess(
                                            appContext,
                                            "Pairing ke ${followUp.host} sukses! Buka aplikasi, " +
                                                "masukkan port connect HP target, lalu ketuk Sambung."
                                        )
                                    }
                                }
                            }
                            delay(4000)
                            PairingNotificationManager.dismiss(appContext)
                        } else {
                            DrxLogger.e("PairingNotif", "Pairing gagal: ${result.output}")
                            PairingNotificationManager.showPairingFailed(
                                appContext,
                                "Gagal: ${result.output.take(80)}"
                            )
                        }
                    } catch (e: Exception) {
                        DrxLogger.e("PairingNotif", "Exception saat pairing: ${e.message}")
                        PairingNotificationManager.showPairingFailed(appContext, "Error: ${e.message}")
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}

/** Port connect untuk host remote yang baru di-pair dari notifikasi:
 *  (1) tunggu layanan connect untuk host itu sampai 5 detik,
 *  (2) port connect yang tersimpan untuk host itu,
 *  (3) null — user buka aplikasi dan isi manual. */
private suspend fun resolveRemoteConnectPort(context: Context, host: String): Int? {
    val discovery = ConnectDiscovery(context)
    return try {
        discovery.start()
        val found = discovery.awaitFor(host, 5000)
        if (found != null) return found.port
        val saved = ConnectPrefs(context).saved.first()
        resolveConnectPort(host, null, saved)
    } catch (_: Exception) {
        null
    } finally {
        discovery.stop()
    }
}
