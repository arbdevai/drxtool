package com.arbdevai.drxtool.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val packageName: String,
    val label: String,
    val action: String,
    val success: Boolean,
    val output: String
)

private val Context.historyDataStore: DataStore<Preferences> by preferencesDataStore(name = "drxtool_history")

class HistoryRepository(private val context: Context) {
    private val key = stringPreferencesKey("history_json")
    private val json = Json { ignoreUnknownKeys = true }

    val entries: Flow<List<HistoryEntry>> = context.historyDataStore.data.map { prefs ->
        val raw = prefs[key] ?: "[]"
        try {
            json.decodeFromString<List<HistoryEntry>>(raw).sortedByDescending { it.timestamp }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun add(entry: HistoryEntry) {
        val current = entries.first().toMutableList()
        current.add(0, entry)
        val trimmed = current.take(500)
        context.historyDataStore.edit { prefs ->
            prefs[key] = json.encodeToString(trimmed)
        }
    }

    suspend fun clear() {
        context.historyDataStore.edit { prefs -> prefs.remove(key) }
    }
}
