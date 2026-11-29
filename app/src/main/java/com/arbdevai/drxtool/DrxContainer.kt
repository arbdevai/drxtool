package com.arbdevai.drxtool

import android.content.Context
import com.arbdevai.drxtool.adb.AdbRepository
import com.arbdevai.drxtool.data.HistoryRepository

object DrxContainer {
    lateinit var adb: AdbRepository
        private set
    lateinit var history: HistoryRepository
        private set

    fun init(context: Context) {
        val appContext = context.applicationContext
        adb = AdbRepository(appContext)
        history = HistoryRepository(appContext)
    }
}
