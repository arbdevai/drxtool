package com.arbdevai.drxtool

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.util.Log
import com.arbdevai.drxtool.adb.DrxLogger
import java.security.Security
import org.conscrypt.Conscrypt

class DrxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // DrxLogger.init HARUS pertama: installCrashHandler + capturePreviousExit
        // menulis ke DrxLogger, dan dulu crash handler dipasang sebelum logger
        // siap sehingga crash pertama tidak pernah tercatat.
        DrxLogger.init(this)
        installCrashHandler()
        // Conscrypt bundel sebagai provider TLS posisi 1: libadb butuh
        // org.conscrypt.Conscrypt.exportKeyingMaterial untuk SPAKE2 saat
        // pairing; provider platform Android 14 tidak punya method itu.
        try {
            Security.insertProviderAt(Conscrypt.newProvider(), 1)
        } catch (_: Exception) {
        }
        DrxContainer.init(this)
        capturePreviousExit()
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            DrxLogger.i("App", "DrxTool ${info.versionName} (${info.versionCode}) start, Android ${android.os.Build.VERSION.RELEASE} SDK ${android.os.Build.VERSION.SDK_INT}")
        } catch (_: Exception) {
        }
    }

    /**
     * Tangkap exception yang tidak tertangani dan tulis stack trace ke log
     * SEBELUM proses mati, supaya crash berikutnya meninggalkan jejak yang
     * bisa disalin dari menu Log. Setelah menulis, handler default tetap
     * dijalankan (aplikasi tetap force-close seperti biasa).
     */
    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val trace = Log.getStackTraceString(throwable)
                DrxLogger.e(
                    "CRASH",
                    "Uncaught di ${thread.name}: ${throwable.javaClass.simpleName}: ${throwable.message}\n$trace"
                )
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    /**
     * Crash native (mis. segfault di library TLS) membunuh proses seketika
     * tanpa sempat memanggil UncaughtExceptionHandler. Jejaknya hanya ada di
     * ApplicationExitInfo sistem: baca alasan keluar terakhir, dan kalau itu
     * crash, tulis deskripsi + trace-nya ke log supaya terlihat di menu Log.
     */
    private fun capturePreviousExit() {
        try {
            val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val exits = am.getHistoricalProcessExitReasons(packageName, 0, 1)
            val exit = exits.firstOrNull() ?: return
            val reason = exit.reason
            if (reason != ApplicationExitInfo.REASON_CRASH &&
                reason != ApplicationExitInfo.REASON_CRASH_NATIVE
            ) return
            val reasonName = if (reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                "CRASH_NATIVE"
            } else {
                "CRASH"
            }
            val desc = exit.description ?: ""
            DrxLogger.e("EXIT", "Proses sebelumnya mati: $reasonName $desc")
            try {
                exit.traceInputStream?.bufferedReader()?.useLines { lines ->
                    lines.take(60).forEach { line ->
                        DrxLogger.e("EXIT", line)
                    }
                }
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }
}
