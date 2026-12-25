package ir.vandad.note.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Writes screenshots/settings_dark.png and settings_light.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent(mode: ThemeMode) {
        composeRule.setContent {
            NoteTheme(mode = mode) {
                SettingsScreen(
                    themeMode = mode,
                    onThemeChange = {},
                    editorTextScale = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                    onEditorTextScaleChange = {},
                    versionName = "0.3.0",
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun settingsDark() {
        setContent(ThemeMode.DARK)
        composeRule.captureScreenshot("settings_dark.png")
    }

    @Test
    fun settingsLight() {
        setContent(ThemeMode.LIGHT)
        composeRule.captureScreenshot("settings_light.png")
    }
}
