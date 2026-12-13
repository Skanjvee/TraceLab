package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "tracelab_prefs")

data class UserPreferences(
    val themePreference: ThemePreference = ThemePreference.LIGHT,
    val playbackSpeed: Float = 1.0f,
    val editorFontSizeSp: Int = 14
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_pref")
        val SPEED = floatPreferencesKey("playback_speed")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME] ?: ThemePreference.LIGHT.name
        val theme = runCatching { ThemePreference.valueOf(themeStr) }.getOrDefault(ThemePreference.LIGHT)
        val speed = prefs[Keys.SPEED] ?: 1.0f
        val fontSize = prefs[Keys.FONT_SIZE] ?: 14
        UserPreferences(
            themePreference = theme,
            playbackSpeed = speed,
            editorFontSizeSp = fontSize.coerceIn(11, 20)
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.settingsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.SPEED] = speed }
    }

    suspend fun setEditorFontSize(sizeSp: Int) {
        context.settingsDataStore.edit { it[Keys.FONT_SIZE] = sizeSp.coerceIn(11, 20) }
    }
}
