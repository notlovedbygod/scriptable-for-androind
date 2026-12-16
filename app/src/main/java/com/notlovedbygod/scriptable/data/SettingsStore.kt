package com.notlovedbygod.scriptable.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Настройки приложения в DataStore. */
class SettingsStore(context: Context) {
    private val store = context.settingsDataStore

    val timeoutSeconds: Flow<Int> = store.data.map { it[TIMEOUT] ?: DEFAULT_TIMEOUT_SECONDS }
    val tileScriptId: Flow<String?> = store.data.map { it[TILE_SCRIPT] }

    suspend fun setTimeoutSeconds(seconds: Int) {
        store.edit { it[TIMEOUT] = seconds }
    }

    suspend fun setTileScriptId(id: String?) {
        store.edit { prefs ->
            if (id == null) {
                prefs.remove(TILE_SCRIPT)
            } else {
                prefs[TILE_SCRIPT] = id
            }
        }
    }

    suspend fun isSeeded(): Boolean = store.data.first()[SEEDED] ?: false

    suspend fun markSeeded() {
        store.edit { it[SEEDED] = true }
    }

    companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 30
        val TIMEOUT_OPTIONS = listOf(10, 30, 60, 120, 300)

        private val TIMEOUT = intPreferencesKey("timeout_seconds")
        private val TILE_SCRIPT = stringPreferencesKey("tile_script_id")
        private val SEEDED = booleanPreferencesKey("examples_seeded")
    }
}
