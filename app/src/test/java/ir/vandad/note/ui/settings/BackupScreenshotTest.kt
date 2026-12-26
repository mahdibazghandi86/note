package ir.vandad.note.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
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

/** Writes screenshots/settings_backup_dark.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BackupScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun backupSettingsSection() {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                SettingsScreen(
                    themeMode = ThemeMode.DARK,
                    onThemeChange = {},
                    editorTextScale = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                    onEditorTextScaleChange = {},
                    versionName = "1.0.0",
                    onBack = {},
                    backupMessage = "فایل پشتیبان در حافظه ذخیره شد.",
                )
            }
        }
        composeRule.onNodeWithTag("settings-backup-section").performScrollTo()
        composeRule.waitForIdle()
        composeRule.captureScreenshot("settings_backup_dark.png")
    }
}
