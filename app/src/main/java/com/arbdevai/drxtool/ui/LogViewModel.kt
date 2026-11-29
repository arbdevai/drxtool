package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.arbdevai.drxtool.adb.DrxLogger
import com.arbdevai.drxtool.adb.LogEntry
import kotlinx.coroutines.flow.StateFlow

class LogViewModel(application: Application) : AndroidViewModel(application) {
    val entries: StateFlow<List<LogEntry>> = DrxLogger.entries

    fun clear() = DrxLogger.clear()
}
