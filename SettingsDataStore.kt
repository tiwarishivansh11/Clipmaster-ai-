package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccentTheme
import com.example.domain.model.AppLanguage
import com.example.domain.model.BackgroundStyle
import com.example.domain.model.ExportResolution
import com.example.domain.model.ThemeMode
import com.example.domain.model.VideoCodecOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clipMasterDataStore: DataStore<Preferences> by preferencesDataStore(name = "clipmaster_settings")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentTheme: AccentTheme = AccentTheme.PURPLE,
    val customAccentArgb: Long = 0xFF6657E8,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.CRISP_LAVENDER,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val defaultResolution: ExportResolution = ExportResolution.RES_1080P,
    val defaultFps: Int = 30,
    val defaultCodec: VideoCodecOption = VideoCodecOption.H264,
    val userName: String = "Creator",
    val userBio: String = "Video Creator & Storyteller"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val BACKGROUND_STYLE = stringPreferencesKey("background_style")
        val LANGUAGE = stringPreferencesKey("language")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val DEFAULT_CODEC = stringPreferencesKey("default_codec")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_BIO = stringPreferencesKey("user_bio")
    }

    val settingsFlow: Flow<UserSettings> = context.clipMasterDataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.LIGHT,
            accentTheme = prefs[Keys.ACCENT_THEME]?.let { runCatching { AccentTheme.valueOf(it) }.getOrNull() }
                ?: AccentTheme.PURPLE,
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB] ?: 0xFF6657E8,
            backgroundStyle = prefs[Keys.BACKGROUND_STYLE]?.let { runCatching { BackgroundStyle.valueOf(it) }.getOrNull() }
                ?: BackgroundStyle.CRISP_LAVENDER,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ENGLISH,
            defaultResolution = prefs[Keys.DEFAULT_RESOLUTION]?.let { runCatching { ExportResolution.valueOf(it) }.getOrNull() }
                ?: ExportResolution.RES_1080P,
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            defaultCodec = prefs[Keys.DEFAULT_CODEC]?.let { runCatching { VideoCodecOption.valueOf(it) }.getOrNull() }
                ?: VideoCodecOption.H264,
            userName = prefs[Keys.USER_NAME] ?: "Creator",
            userBio = prefs[Keys.USER_BIO] ?: "Video Creator & Storyteller"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.clipMasterDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentTheme(accent: AccentTheme, customArgb: Long? = null) {
        context.clipMasterDataStore.edit { prefs ->
            prefs[Keys.ACCENT_THEME] = accent.name
            if (customArgb != null) {
                prefs[Keys.CUSTOM_ACCENT_ARGB] = customArgb
            }
        }
    }

    suspend fun setBackgroundStyle(style: BackgroundStyle) {
        context.clipMasterDataStore.edit { it[Keys.BACKGROUND_STYLE] = style.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.clipMasterDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setExportDefaults(resolution: ExportResolution, fps: Int, codec: VideoCodecOption) {
        context.clipMasterDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_RESOLUTION] = resolution.name
            prefs[Keys.DEFAULT_FPS] = fps
            prefs[Keys.DEFAULT_CODEC] = codec.name
        }
    }

    suspend fun setUserProfile(name: String, bio: String) {
        context.clipMasterDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name.ifBlank { "Creator" }
            prefs[Keys.USER_BIO] = bio.ifBlank { "Video Creator & Storyteller" }
        }
    }
}
