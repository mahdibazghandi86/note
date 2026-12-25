package ir.vandad.note.ui.whisper

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.settings.SettingsScreen
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.whisper.WhisperJobState
import ir.vandad.note.whisper.WhisperLanguage
import ir.vandad.note.whisper.WhisperModelInfo
import ir.vandad.note.whisper.WhisperStage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Writes screenshots/settings_whisper_dark.png, settings_whisper_not_installed_dark.png,
 * whisper_convert_dark.png, whisper_convert_progress_dark.png and whisper_convert_result_dark.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WhisperScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val model = WhisperModelInfo(
        name = "ggml-small.bin",
        sizeBytes = 487L * 1024 * 1024,
        path = "/data/user/0/ir.vandad.note/files/whisper/ggml-model.bin",
        installedAt = 1_700_000_000_000L,
    )

    private val audioName = "lecture-physics-03.mp3"

    private fun setSettings(model: WhisperModelInfo?) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                SettingsScreen(
                    themeMode = ThemeMode.DARK,
                    onThemeChange = {},
                    editorTextScale = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                    onEditorTextScaleChange = {},
                    versionName = "0.9.0",
                    onBack = {},
                    whisperModel = model,
                    whisperInstalling = false,
                    whisperError = null,
                    onPickWhisperModel = {},
                    onDeleteWhisperModel = {},
                )
            }
        }
    }

    private fun setConvert(
        state: WhisperJobState,
        selectedAudioName: String? = null,
        selectedAudioSize: Long? = null,
        language: WhisperLanguage = WhisperLanguage.PERSIAN,
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                WhisperConvertContent(
                    state = state,
                    model = model,
                    selectedAudioName = selectedAudioName,
                    selectedAudioSize = selectedAudioSize,
                    language = language,
                    onLanguageChange = {},
                    onPickAudio = {},
                    onStart = {},
                    onCancel = {},
                    onInsert = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun whisperModelSettingsInstalled() {
        setSettings(model)
        composeRule.onNodeWithTag("settings-whisper-section").performScrollTo()
        composeRule.waitForIdle()
        composeRule.captureScreenshot("settings_whisper_dark.png")
    }

    @Test
    fun whisperModelSettingsNotInstalled() {
        setSettings(null)
        composeRule.onNodeWithTag("settings-whisper-section").performScrollTo()
        composeRule.waitForIdle()
        composeRule.captureScreenshot("settings_whisper_not_installed_dark.png")
    }

    @Test
    fun convertPageReadyWithPickedAudio() {
        setConvert(
            state = WhisperJobState.Idle,
            selectedAudioName = audioName,
            selectedAudioSize = 18_400_000L,
        )
        composeRule.waitForIdle()
        composeRule.captureScreenshot("whisper_convert_dark.png")
    }

    @Test
    fun convertPageWorkingWithProgressAndCancel() {
        setConvert(
            state = WhisperJobState.Working(
                audioName = audioName,
                language = WhisperLanguage.PERSIAN,
                stage = WhisperStage.TRANSCRIBING,
                progress = 0.62f,
                chunkIndex = 4,
                chunkCount = 9,
            ),
            selectedAudioName = audioName,
            selectedAudioSize = 18_400_000L,
        )
        composeRule.waitForIdle()
        composeRule.captureScreenshot("whisper_convert_progress_dark.png")
    }

    @Test
    fun convertPageShowsPreviewBeforeInsert() {
        setConvert(
            state = WhisperJobState.Done(
                audioName = audioName,
                language = WhisperLanguage.PERSIAN,
                text = "قاعدهٔ زنجیره‌ای می‌گوید مشتق تابع مرکب برابر است با مشتق تابع بیرونی در تابع درونی ضربدر مشتق تابع درونی.\n\nبرای نمونه، مشتق sin(x²) برابر است با 2x·cos(x²).",
            ),
            selectedAudioName = audioName,
            selectedAudioSize = 18_400_000L,
        )
        composeRule.waitForIdle()
        composeRule.captureScreenshot("whisper_convert_result_dark.png")
    }
}
