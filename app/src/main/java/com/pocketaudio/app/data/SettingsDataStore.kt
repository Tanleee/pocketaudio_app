package com.pocketaudio.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocketaudio_settings")

data class StoredSettings(
    val lastConnectedIp: String = "",
    val manualIp: String = "",
    val demoMode: Boolean = false,
    val volumeGain: Float = 0.5f
)

class SettingsDataStore(private val context: Context) {

    companion object {
        const val DEFAULT_VOLUME_GAIN = 0.5f
        private val KEY_LAST_CONNECTED_IP = stringPreferencesKey("last_connected_ip")
        private val KEY_MANUAL_IP = stringPreferencesKey("manual_ip")
        private val KEY_DEMO_MODE = booleanPreferencesKey("demo_mode")
        private val KEY_VOLUME_GAIN = floatPreferencesKey("volume_gain")
    }

    val settingsFlow: Flow<StoredSettings> = context.dataStore.data.map { prefs ->
        StoredSettings(
            lastConnectedIp = prefs[KEY_LAST_CONNECTED_IP] ?: "",
            manualIp = prefs[KEY_MANUAL_IP] ?: "",
            demoMode = prefs[KEY_DEMO_MODE] ?: false,
            volumeGain = (prefs[KEY_VOLUME_GAIN] ?: DEFAULT_VOLUME_GAIN).coerceIn(0.1f, 1.5f)
        )
    }

    suspend fun saveLastConnectedIp(ip: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_CONNECTED_IP] = ip
        }
    }

    suspend fun saveManualIp(ip: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MANUAL_IP] = ip
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DEMO_MODE] = enabled
        }
    }

    suspend fun saveVolumeGain(gain: Float) {
        val clamped = ((gain * 20f).toInt() / 20f).coerceIn(0.1f, 1.5f)
        context.dataStore.edit { prefs ->
            prefs[KEY_VOLUME_GAIN] = clamped
        }
    }
}
