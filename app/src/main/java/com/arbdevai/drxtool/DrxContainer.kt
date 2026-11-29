package com.arbdevai.drxtool

import android.content.Context
import com.arbdevai.drxtool.adb.AdbRepository
import com.arbdevai.drxtool.data.HistoryRepository
import com.arbdevai.drxtool.updater.UpdateManager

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
    }
}
