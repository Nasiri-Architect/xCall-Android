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

enum class AudioQualityPreset(val opusBitrateBps: Int) {
    ECONOMY(24_000),
    STANDARD(40_000),
    HIGH(64_000),
    ULTRA(96_000),
}

enum class VideoQualityPreset(
    val width: Int,
    val height: Int,
    val fps: Int,
    val maxBitrateBps: Int,
) {
    LOW(width = 640, height = 480, fps = 24, maxBitrateBps = 900_000),
    MEDIUM(width = 1280, height = 720, fps = 30, maxBitrateBps = 2_500_000),
    HIGH(width = 1920, height = 1080, fps = 30, maxBitrateBps = 4_500_000),
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

enum class AppLanguage(val code: String, val nativeLabel: String) {
    EN("en", "English"),
    FA("fa", "فارسی"),
}

enum class AccentColorOption(
    val primaryDark: Long,
    val onPrimaryDark: Long,
    val containerDark: Long,
    val onContainerDark: Long,
    val primaryLight: Long,
    val onPrimaryLight: Long,
    val containerLight: Long,
    val onContainerLight: Long,
) {
    TEAL(
        primaryDark = 0xFF4FD1C5,
        onPrimaryDark = 0xFF042B28,
        containerDark = 0xFF123F3D,
        onContainerDark = 0xFFB8F2EA,
        primaryLight = 0xFF0E7490,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFCFF3F7,
        onContainerLight = 0xFF052E38,
    ),
    BLUE(
        primaryDark = 0xFF60A5FA,
        onPrimaryDark = 0xFF08244A,
        containerDark = 0xFF17355E,
        onContainerDark = 0xFFD4E6FF,
        primaryLight = 0xFF2563EB,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFDBEAFE,
        onContainerLight = 0xFF0F2D6B,
    ),
    EMERALD(
        primaryDark = 0xFF34D399,
        onPrimaryDark = 0xFF042C1F,
        containerDark = 0xFF103E2E,
        onContainerDark = 0xFFC1F6DF,
        primaryLight = 0xFF059669,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFD1FAE5,
        onContainerLight = 0xFF064E3B,
    ),
    VIOLET(
        primaryDark = 0xFFA78BFA,
        onPrimaryDark = 0xFF23114E,
        containerDark = 0xFF34245E,
        onContainerDark = 0xFFE6DCFF,
        primaryLight = 0xFF7C3AED,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFEDE9FE,
        onContainerLight = 0xFF3B1A7A,
    ),
    CORAL(
        primaryDark = 0xFFFB7185,
        onPrimaryDark = 0xFF470815,
        containerDark = 0xFF541C28,
        onContainerDark = 0xFFFFD8DE,
        primaryLight = 0xFFE11D48,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFFFE4E6,
        onContainerLight = 0xFF6B0B24,
    ),
    AMBER(
        primaryDark = 0xFFFBBF24,
        onPrimaryDark = 0xFF3B2400,
        containerDark = 0xFF4D3408,
        onContainerDark = 0xFFFFE8A3,
        primaryLight = 0xFFD97706,
        onPrimaryLight = 0xFFFFFFFF,
        containerLight = 0xFFFEF3C7,
        onContainerLight = 0xFF5C3100,
    ),
}

data class AppSettings(
    val notificationsEnabled: Boolean = true,
    val autoDownloadVoice: Boolean = true,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.STANDARD,
    val videoQuality: VideoQualityPreset = VideoQualityPreset.MEDIUM,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentColor: AccentColorOption = AccentColorOption.TEAL,
    val language: AppLanguage = AppLanguage.EN,
    val batteryGuideSeen: Boolean = false,
    val initialPermissionsRequested: Boolean = false,
    val firstName: String = "",
    val lastName: String = "",
    val bio: String = "",
    val avatarPath: String = "",
) {
    val fullName: String
        get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}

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
            videoQuality = prefs[KEY_VIDEO_QUALITY]
                ?.let { name -> VideoQualityPreset.entries.firstOrNull { it.name == name } }
                ?: VideoQualityPreset.MEDIUM,
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.DARK,
            accentColor = prefs[KEY_ACCENT_COLOR]
                ?.let { name -> AccentColorOption.entries.firstOrNull { it.name == name } }
                ?: AccentColorOption.TEAL,
            language = prefs[KEY_LANGUAGE]
                ?.let { name -> AppLanguage.entries.firstOrNull { it.name == name } }
                ?: AppLanguage.EN,
            batteryGuideSeen = prefs[KEY_BATTERY_GUIDE_SEEN] ?: false,
            initialPermissionsRequested = prefs[KEY_INITIAL_PERMS_REQUESTED] ?: false,
            firstName = prefs[KEY_FIRST_NAME].orEmpty(),
            lastName = prefs[KEY_LAST_NAME].orEmpty(),
            bio = prefs[KEY_BIO].orEmpty(),
            avatarPath = prefs[KEY_AVATAR_PATH].orEmpty(),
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

    suspend fun setVideoQuality(preset: VideoQualityPreset) {
        dataStore.edit { it[KEY_VIDEO_QUALITY] = preset.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAccentColor(accent: AccentColorOption) {
        dataStore.edit { it[KEY_ACCENT_COLOR] = accent.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setBatteryGuideSeen(seen: Boolean) {
        dataStore.edit { it[KEY_BATTERY_GUIDE_SEEN] = seen }
    }

    suspend fun setInitialPermissionsRequested(requested: Boolean) {
        dataStore.edit { it[KEY_INITIAL_PERMS_REQUESTED] = requested }
    }

    suspend fun updateProfile(firstName: String, lastName: String, bio: String) {
        dataStore.edit {
            it[KEY_FIRST_NAME] = firstName.trim().take(60)
            it[KEY_LAST_NAME] = lastName.trim().take(60)
            it[KEY_BIO] = bio.trim().take(180)
        }
    }

    suspend fun setAvatarPath(path: String) {
        dataStore.edit {
            if (path.isBlank()) {
                it.remove(KEY_AVATAR_PATH)
            } else {
                it[KEY_AVATAR_PATH] = path
            }
        }
    }

    companion object {
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_AUTO_DOWNLOAD_VOICE = booleanPreferencesKey("auto_download_voice")
        private val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        private val KEY_VIDEO_QUALITY = stringPreferencesKey("video_quality")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color")
        private val KEY_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_BATTERY_GUIDE_SEEN = booleanPreferencesKey("battery_guide_seen")
        private val KEY_INITIAL_PERMS_REQUESTED = booleanPreferencesKey("initial_permissions_requested")
        private val KEY_FIRST_NAME = stringPreferencesKey("profile_first_name")
        private val KEY_LAST_NAME = stringPreferencesKey("profile_last_name")
        private val KEY_BIO = stringPreferencesKey("profile_bio")
        private val KEY_AVATAR_PATH = stringPreferencesKey("profile_avatar_path")
    }
}
