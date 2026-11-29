package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.updater.UpdateState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = DrxContainer.updater
    val state: StateFlow<UpdateState> = updater.state

    fun checkForUpdates() {
        viewModelScope.launch {
            updater.checkForUpdates()
        }
    }

    fun downloadUpdate(url: String, size: Long) {
        viewModelScope.launch {
            updater.downloadUpdate(url, size)
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return updater.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings() {
        updater.openInstallPermissionSettings()
    }

    fun triggerInstall(apkFile: File) {
        updater.triggerInstall(apkFile)
    }

    fun resetState() {
        updater.resetState()
    }
}
