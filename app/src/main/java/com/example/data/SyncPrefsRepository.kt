package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.syncDataStore by preferencesDataStore(name = "sothuchi_prefs")

data class SyncPrefs(
    val lanUrl: String = "",
    val lanPin: String = "",
    val lanAuto: Boolean = false,
    val darkTheme: Boolean = true,
    val lastSyncLabel: String = "",
)

class SyncPrefsRepository(private val context: Context) {
    private object Keys {
        val LAN_URL = stringPreferencesKey("lan_url")
        val LAN_PIN = stringPreferencesKey("lan_pin")
        val LAN_AUTO = booleanPreferencesKey("lan_auto")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LAST_SYNC = stringPreferencesKey("last_sync_label")
    }

    val prefsFlow: Flow<SyncPrefs> = context.syncDataStore.data.map { prefs ->
        SyncPrefs(
            lanUrl = prefs[Keys.LAN_URL] ?: "",
            lanPin = prefs[Keys.LAN_PIN] ?: "",
            lanAuto = prefs[Keys.LAN_AUTO] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            lastSyncLabel = prefs[Keys.LAST_SYNC] ?: "",
        )
    }

    suspend fun saveLanConfig(url: String, pin: String, auto: Boolean) {
        context.syncDataStore.edit {
            it[Keys.LAN_URL] = url.trim()
            it[Keys.LAN_PIN] = pin.trim()
            it[Keys.LAN_AUTO] = auto
        }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.syncDataStore.edit {
            it[Keys.DARK_THEME] = dark
        }
    }

    suspend fun updateLastSync(label: String) {
        context.syncDataStore.edit {
            it[Keys.LAST_SYNC] = label
        }
    }
}
