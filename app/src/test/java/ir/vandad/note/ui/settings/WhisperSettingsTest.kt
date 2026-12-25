package ir.vandad.note.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.whisper.WhisperModelInfo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WhisperSettingsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val installed = WhisperModelInfo(
        name = "ggml-small.bin",
        sizeBytes = 487L * 1024 * 1024,
        path = "/data/user/0/ir.vandad.note/files/whisper/ggml-model.bin",
        installedAt = 1_700_000_000_000L,
    )

    private fun setContent(
        model: WhisperModelInfo? = null,
        installing: Boolean = false,
        error: String? = null,
        onPick: () -> Unit = {},
        onDelete: () -> Unit = {},
    ) {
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
                    whisperInstalling = installing,
                    whisperError = error,
                    onPickWhisperModel = onPick,
                    onDeleteWhisperModel = onDelete,
                )
            }
        }
    }

    @Test
    fun notInstalledShowsPickButtonAndNoDeleteButton() {
        var picks = 0
        setContent(onPick = { picks += 1 })

        composeRule.onNodeWithTag("settings-whisper-section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("whisper-model-status").assertTextEquals("مدل نصب‌نشده")
        composeRule.onNodeWithTag("whisper-model-name").assertDoesNotExist()
        composeRule.onNodeWithTag("whisper-delete-model").assertDoesNotExist()
        composeRule.onNodeWithTag("whisper-pick-model")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, picks)
        composeRule.onNodeWithText("انتخاب فایل مدل", substring = true).assertExists()
        composeRule.onNodeWithText("موتور: whisper.cpp", substring = true).assertExists()
    }

    @Test
    fun installedShowsStatusNameSizeAndDeleteButton() {
        var picks = 0
        var deletes = 0
        setContent(model = installed, onPick = { picks += 1 }, onDelete = { deletes += 1 })

        composeRule.onNodeWithTag("whisper-model-status")
            .performScrollTo()
            .assertTextEquals("مدل نصب‌شده")
        composeRule.onNodeWithTag("whisper-model-name").assertTextEquals("ggml-small.bin")
        composeRule.onNodeWithTag("whisper-model-size").assertTextEquals("حجم: ۴۸۷ مگابایت")
        composeRule.onNodeWithTag("whisper-pick-model").performClick()
        composeRule.onNodeWithTag("whisper-delete-model")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, picks)
        assertEquals(1, deletes)
    }

    @Test
    fun installingDisablesButtonsAndShowsCopyProgress() {
        var picks = 0
        var deletes = 0
        setContent(
            model = installed,
            installing = true,
            onPick = { picks += 1 },
            onDelete = { deletes += 1 },
        )

        composeRule.onNodeWithTag("whisper-model-installing")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("whisper-pick-model").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("whisper-delete-model").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("whisper-pick-model").performClick()
        composeRule.onNodeWithTag("whisper-delete-model").performClick()
        assertEquals(0, picks)
        assertEquals(0, deletes)
    }

    @Test
    fun installErrorIsShown() {
        setContent(error = "نصب فایل مدل ممکن نشد. یک فایل مدل GGML معتبر انتخاب کن.")

        composeRule.onNodeWithTag("whisper-model-error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("نصب فایل مدل ممکن نشد. یک فایل مدل GGML معتبر انتخاب کن.")
    }

    @Test
    fun sectionExplainsNoDownloadAndNoModelInApk() {
        setContent()
        composeRule.onNodeWithTag("settings-whisper-section").performScrollTo()
        composeRule.onNodeWithText("هیچ دانلودی در اپ نیست", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("ویس با کیفیت بالا", substring = true).assertExists()
    }
}
