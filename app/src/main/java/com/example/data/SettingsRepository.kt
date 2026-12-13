package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.EditorFontFamily
import com.example.ui.theme.StaticThemeStyle
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "tracelab_prefs")

data class UserPreferences(
    // Appearance
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = true,
    val staticThemeStyle: StaticThemeStyle = StaticThemeStyle.STANDARD,
    // Code Editor
    val editorFontSizeSp: Int = 14,
    val editorFontFamily: EditorFontFamily = EditorFontFamily.JETBRAINS_MONO,
    val wordWrap: Boolean = true,
    val indentSpaces: Int = 4,
    val autoCloseBrackets: Boolean = true,
    // Theater & Visualizer
    val playbackSpeed: Float = 1.0f,
    val smoothAnimations: Boolean = true,
    val showMemoryAddresses: Boolean = true,
    val showStepNarration: Boolean = true,
    val executionStepLimit: Int = 1000,
    // Terminal & I/O
    val clearOutputOnRun: Boolean = true,
    val autoHideLeftConsole: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_pref")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val STATIC_THEME_STYLE = stringPreferencesKey("static_theme_style")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
        val FONT_FAMILY = stringPreferencesKey("editor_font_family")
        val WORD_WRAP = booleanPreferencesKey("editor_word_wrap")
        val INDENT_SPACES = intPreferencesKey("editor_indent_spaces")
        val AUTO_CLOSE_BRACKETS = booleanPreferencesKey("editor_auto_close_brackets")
        val SPEED = floatPreferencesKey("playback_speed")
        val SMOOTH_ANIMATIONS = booleanPreferencesKey("theater_smooth_animations")
        val SHOW_MEMORY_ADDRESSES = booleanPreferencesKey("theater_show_memory_addresses")
        val SHOW_STEP_NARRATION = booleanPreferencesKey("theater_show_step_narration")
        val EXECUTION_STEP_LIMIT = intPreferencesKey("theater_execution_step_limit")
        val CLEAR_OUTPUT_ON_RUN = booleanPreferencesKey("terminal_clear_output_on_run")
        val AUTO_HIDE_LEFT_CONSOLE = booleanPreferencesKey("terminal_auto_hide_left_console")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME] ?: ThemePreference.SYSTEM.name
        val theme = runCatching { ThemePreference.valueOf(themeStr) }.getOrDefault(ThemePreference.SYSTEM)
        val staticStyleStr = prefs[Keys.STATIC_THEME_STYLE] ?: StaticThemeStyle.STANDARD.name
        val staticStyle = runCatching { StaticThemeStyle.valueOf(staticStyleStr) }.getOrDefault(StaticThemeStyle.STANDARD)
        val fontStr = prefs[Keys.FONT_FAMILY] ?: EditorFontFamily.JETBRAINS_MONO.name
        val fontFamily = runCatching { EditorFontFamily.valueOf(fontStr) }.getOrDefault(EditorFontFamily.JETBRAINS_MONO)
        val indent = if (prefs[Keys.INDENT_SPACES] == 2) 2 else 4
        val stepLimit = when (prefs[Keys.EXECUTION_STEP_LIMIT]) {
            500 -> 500
            5000 -> 5000
            else -> 1000
        }

        UserPreferences(
            themePreference = theme,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            staticThemeStyle = staticStyle,
            editorFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 14).coerceIn(11, 20),
            editorFontFamily = fontFamily,
            wordWrap = prefs[Keys.WORD_WRAP] ?: true,
            indentSpaces = indent,
            autoCloseBrackets = prefs[Keys.AUTO_CLOSE_BRACKETS] ?: true,
            playbackSpeed = (prefs[Keys.SPEED] ?: 1.0f).coerceIn(0.25f, 4.0f),
            smoothAnimations = prefs[Keys.SMOOTH_ANIMATIONS] ?: true,
            showMemoryAddresses = prefs[Keys.SHOW_MEMORY_ADDRESSES] ?: true,
            showStepNarration = prefs[Keys.SHOW_STEP_NARRATION] ?: true,
            executionStepLimit = stepLimit,
            clearOutputOnRun = prefs[Keys.CLEAR_OUTPUT_ON_RUN] ?: true,
            autoHideLeftConsole = prefs[Keys.AUTO_HIDE_LEFT_CONSOLE] ?: true
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.settingsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setStaticThemeStyle(style: StaticThemeStyle) {
        context.settingsDataStore.edit { it[Keys.STATIC_THEME_STYLE] = style.name }
    }

    suspend fun setEditorFontSize(sizeSp: Int) {
        context.settingsDataStore.edit { it[Keys.FONT_SIZE] = sizeSp.coerceIn(11, 20) }
    }

    suspend fun setEditorFontFamily(family: EditorFontFamily) {
        context.settingsDataStore.edit { it[Keys.FONT_FAMILY] = family.name }
    }

    suspend fun setWordWrap(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WORD_WRAP] = enabled }
    }

    suspend fun setIndentSpaces(spaces: Int) {
        context.settingsDataStore.edit { it[Keys.INDENT_SPACES] = if (spaces == 2) 2 else 4 }
    }

    suspend fun setAutoCloseBrackets(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CLOSE_BRACKETS] = enabled }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.SPEED] = speed.coerceIn(0.25f, 4.0f) }
    }

    suspend fun setSmoothAnimations(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SMOOTH_ANIMATIONS] = enabled }
    }

    suspend fun setShowMemoryAddresses(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_MEMORY_ADDRESSES] = enabled }
    }

    suspend fun setShowStepNarration(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_STEP_NARRATION] = enabled }
    }

    suspend fun setExecutionStepLimit(limit: Int) {
        context.settingsDataStore.edit { it[Keys.EXECUTION_STEP_LIMIT] = limit.coerceIn(100, 10000) }
    }

    suspend fun setClearOutputOnRun(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CLEAR_OUTPUT_ON_RUN] = enabled }
    }

    suspend fun setAutoHideLeftConsole(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_HIDE_LEFT_CONSOLE] = enabled }
    }

    suspend fun resetToDefaults() {
        context.settingsDataStore.edit { it.clear() }
    }
}
