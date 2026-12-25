package ir.vandad.note.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    /** Dark theme, the default of the app. */
    DARK,
    LIGHT,

    /** Follow the system dark theme setting. */
    SYSTEM,
}

/** Small local settings store. Nothing leaves the phone. */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _editorTextScale = MutableStateFlow(readEditorTextScale())
    val editorTextScale: StateFlow<Float> = _editorTextScale.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        if (_themeMode.value == mode) return
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setEditorTextScale(scale: Float) {
        val safe = scale.coerceIn(0.85f, 1.3f)
        if (_editorTextScale.value == safe) return
        prefs.edit().putFloat(KEY_EDITOR_TEXT_SCALE, safe).apply()
        _editorTextScale.value = safe
    }

    private fun readThemeMode(): ThemeMode {
        val stored = prefs.getString(KEY_THEME, null)
        return ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.DARK
    }

    private fun readEditorTextScale(): Float {
        val stored = prefs.getFloat(KEY_EDITOR_TEXT_SCALE, DEFAULT_EDITOR_TEXT_SCALE)
        return stored.coerceIn(0.85f, 1.3f)
    }

    companion object {
        const val SMALL_EDITOR_TEXT_SCALE = 0.9f
        const val DEFAULT_EDITOR_TEXT_SCALE = 1.0f
        const val LARGE_EDITOR_TEXT_SCALE = 1.15f
        private const val PREFS_NAME = "note_settings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_EDITOR_TEXT_SCALE = "editor_text_scale"
    }
}
