// app/src/main/java/com/example/core/data/prefs/AppPreferences.kt
package com.example.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.hamAvaDataStore: DataStore<Preferences> by preferencesDataStore(name = "hamava_prefs")

enum class AudioQualityPreset(val opusBitrateBps: Int, val labelFa: String) {
    ECONOMY(16_000, "اقتصادی (۱۶ کیلوبیت)"),
    STANDARD(24_000, "استاندارد (۲۴ کیلوبیت)"),
    HIGH(36_000, "باکیفیت (۳۶ کیلوبیت)"),
    ULTRA(48_000, "حداکثری (۴۸ کیلوبیت)"),
}

enum class ThemeMode(val labelFa: String) {
    SYSTEM("مطابق سیستم"),
    LIGHT("روشن"),
    DARK("تیره"),
}

data class AppSettings(
    val notificationsEnabled: Boolean = true,
    val autoDownloadVoice: Boolean = true,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.STANDARD,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val batteryGuideSeen: Boolean = false,
)

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataStore = context.hamAvaDataStore

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            autoDownloadVoice = prefs[KEY_AUTO_DOWNLOAD_VOICE] ?: true,
            audioQuality = prefs[KEY_AUDIO_QUALITY]
                ?.let { name -> AudioQualityPreset.entries.firstOrNull { it.name == name } }
                ?: AudioQualityPreset.STANDARD,
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.SYSTEM,
            batteryGuideSeen = prefs[KEY_BATTERY_GUIDE_SEEN] ?: false,
        )
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATIONS] = enabled }
    }

    suspend fun setAutoDownloadVoice(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_DOWNLOAD_VOICE] = enabled }
    }

    suspend fun setAudioQuality(preset: AudioQualityPreset) {
        dataStore.edit { it[KEY_AUDIO_QUALITY] = preset.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setBatteryGuideSeen(seen: Boolean) {
        dataStore.edit { it[KEY_BATTERY_GUIDE_SEEN] = seen }
    }

    companion object {
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_AUTO_DOWNLOAD_VOICE = booleanPreferencesKey("auto_download_voice")
        private val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_BATTERY_GUIDE_SEEN = booleanPreferencesKey("battery_guide_seen")
    }
}
