package com.arbdevai.drxtool

import android.content.Context
import com.arbdevai.drxtool.adb.AdbRepository
import com.arbdevai.drxtool.data.HistoryRepository
import com.arbdevai.drxtool.updater.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object DrxContainer {
    lateinit var adb: AdbRepository
        private set
    lateinit var history: HistoryRepository
        private set
    lateinit var updater: UpdateManager
        private set

    fun init(context: Context) {
        val appContext = context.applicationContext
        adb = AdbRepository(appContext)
        history = HistoryRepository(appContext)
        updater = UpdateManager(appContext)
        // Pulihkan APK update yang sudah terunduh tapi belum sempat dipasang
        // sebelum proses mati (di latar belakang, tidak menghalangi startup).
        CoroutineScope(Dispatchers.IO).launch {
            updater.restorePendingInstall()
        }
    }
}
