package com.arbdevai.drxtool.adb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.arbdevai.drxtool.MainActivity

object PairingNotificationManager {
    const val CHANNEL_ID = "drxtool_pairing_channel"
    const val NOTIFICATION_ID = 2001
    const val KEY_PAIRING_CODE = "key_pairing_code"
    const val EXTRA_HOST = "extra_host"
    const val EXTRA_PORT = "extra_port"
    const val EXTRA_OPEN_PAIR_DIALOG = "extra_open_pair_dialog"
    const val ACTION_PAIR_REPLY = "com.arbdevai.drxtool.ACTION_PAIR_REPLY"
    const val ACTION_DISMISS = "com.arbdevai.drxtool.ACTION_DISMISS_PAIRING"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Wireless Debugging Pairing",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi bantuan pairing ADB nirkabel seperti Shizuku"
                setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun showSearching(context: Context) {
        ensureChannel(context)
        val devSettingsIntent = Intent("android.settings.WIRELESS_DEBUG_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pSettings = PendingIntent.getActivity(
            context,
            1,
            devSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissIntent = Intent(context, PairingNotificationReceiver::class.java).apply {
            action = ACTION_DISMISS
        }
        val pDismiss = PendingIntent.getBroadcast(
            context,
            2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Mencari Layanan Pairing...")
            .setContentText("Buka Opsi Pengembang > Sambungkan dengan kode")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_preferences, "Buka Pengaturan", pSettings)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tutup", pDismiss)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showServiceFound(context: Context, host: String, port: Int) {
        ensureChannel(context)

        // Action 1: RemoteInput (Inline code entry inside notification shade)
        val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
            .setLabel("Masukkan kode 6 digit")
            .build()

        val replyIntent = Intent(context, PairingNotificationReceiver::class.java).apply {
            action = ACTION_PAIR_REPLY
            putExtra(EXTRA_HOST, host)
            putExtra(EXTRA_PORT, port)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            3,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_input_add,
            "Masukkan Kode",
            replyPendingIntent
        ).addRemoteInput(remoteInput).build()

        // Action 2: Open Dialog in App
        val dialogIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_OPEN_PAIR_DIALOG, true)
            putExtra(EXTRA_HOST, host)
            putExtra(EXTRA_PORT, port)
        }
        val pDialog = PendingIntent.getActivity(
            context,
            4,
            dialogIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val devSettingsIntent = Intent("android.settings.WIRELESS_DEBUG_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pSettings = PendingIntent.getActivity(
            context,
            6,
            devSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Layanan Pairing Ditemukan: $port")
            .setContentText("Tarik notifikasi & masukkan kode pairing 6 digit")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(pDialog)
            .addAction(replyAction)
            .addAction(android.R.drawable.ic_menu_preferences, "Buka Pengaturan", pSettings)
            .addAction(android.R.drawable.ic_dialog_info, "Buka Dialog", pDialog)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showPairingInProgress(context: Context) {
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Sedang Pairing...")
            .setContentText("Menyambungkan ke layanan Wireless ADB")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showPairingSuccess(context: Context, detail: String = "Terhubung ke ADB.") {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pOpen = PendingIntent.getActivity(
            context,
            5,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Pairing Berhasil!")
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pOpen)
            .build()

        try {
            val nm = NotificationManagerCompat.from(context)
            nm.notify(NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showPairingFailed(context: Context, error: String) {
        ensureChannel(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Pairing Gagal")
            .setContentText(error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun dismiss(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }
}
