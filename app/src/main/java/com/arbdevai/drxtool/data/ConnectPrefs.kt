package com.arbdevai.drxtool.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.connectDataStore by preferencesDataStore(name = "drxtool_connect")

/** Host & port terakhir yang dipakai di layar Koneksi (PRD: "port terakhir"
 *  disimpan — dulu cuma klaim, tidak ada kodenya). */
data class SavedConnect(
    val pairHost: String = "",
    val pairPort: Int = 0,
    val connectHost: String = "",
    val connectPort: Int = 0
)

class ConnectPrefs(private val context: Context) {
    private val pairHostKey = stringPreferencesKey("last_pair_host")
    private val pairPortKey = intPreferencesKey("last_pair_port")
    private val connectHostKey = stringPreferencesKey("last_connect_host")
    private val connectPortKey = intPreferencesKey("last_connect_port")

    val saved: Flow<SavedConnect> = context.connectDataStore.data.map { prefs ->
        SavedConnect(
            pairHost = prefs[pairHostKey] ?: "",
            pairPort = prefs[pairPortKey] ?: 0,
            connectHost = prefs[connectHostKey] ?: "",
            connectPort = prefs[connectPortKey] ?: 0
        )
    }

    suspend fun savePair(host: String, port: Int) {
        context.connectDataStore.edit { prefs ->
            prefs[pairHostKey] = host
            prefs[pairPortKey] = port
        }
    }

    suspend fun saveConnect(host: String, port: Int) {
        context.connectDataStore.edit { prefs ->
            prefs[connectHostKey] = host
            prefs[connectPortKey] = port
        }
    }
}
