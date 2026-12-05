package com.arbdevai.drxtool.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.arbdevai.drxtool.DrxContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
                        if (!result.success && host != "127.0.0.1") {
                            result = adb.pair("127.0.0.1", port, code)
                            if (result.success) pairedHost = "127.0.0.1"
                        }

                        if (result.success) {
                            // Langkah setelah pairing ditentukan dari host
                            // (v1.4.7): perangkat lain tidak auto-connect
                            // ke loopback — user memasukkan port connect
                            // manual dari aplikasi.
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
                                    PairingNotificationManager.showPairingSuccess(
                                        appContext,
                                        "Pairing ke ${followUp.host} sukses! Buka aplikasi, " +
                                            "masukkan port connect HP target, lalu ketuk Sambung."
                                    )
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
