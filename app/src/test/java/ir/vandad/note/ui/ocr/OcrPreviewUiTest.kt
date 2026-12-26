package ir.vandad.note.ui.ocr

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ocr.OcrJobState
import ir.vandad.note.ocr.OcrLanguage
import ir.vandad.note.ocr.OcrScript
import ir.vandad.note.ocr.OcrStage
import ir.vandad.note.ui.theme.NoteTheme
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
class OcrPreviewUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent(
        state: OcrJobState,
        language: OcrLanguage = OcrLanguage.AUTO,
        onLanguageChange: (OcrLanguage) -> Unit = {},
        onCancel: () -> Unit = {},
        onRetry: () -> Unit = {},
        onInsert: (String) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                OcrPreviewContent(
                    state = state,
                    language = language,
                    onLanguageChange = onLanguageChange,
                    onCancel = onCancel,
                    onRetry = onRetry,
                    onInsert = onInsert,
                    onDismiss = onDismiss,
                )
            }
        }
    }

    @Test
    fun donePageShowsEditablePreviewDetectedLanguageAndInsertsEditedText() {
        var inserted: String? = null
        setContent(
            state = OcrJobState.Done(
                language = OcrLanguage.AUTO,
                script = OcrScript.MIXED,
                text = "سلام 123",
            ),
            onInsert = { inserted = it },
        )

        composeRule.onNodeWithTag("ocr-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("متن استخراج‌شده").assertExists()
        composeRule.onNodeWithTag("ocr-detected").assertTextEquals("زبان: فارسی + English")
        composeRule.onNodeWithTag("ocr-result-field").assertExists().performTextReplacement("سلام ویرایش‌شده 456")
        composeRule.onNodeWithTag("ocr-insert").assertIsEnabled().performClick()
        assertEquals("سلام ویرایش‌شده 456", inserted)
    }

    @Test
    fun insertButtonDisablesWhenPreviewIsCleared() {
        var inserted: String? = null
        setContent(
            state = OcrJobState.Done(OcrLanguage.PERSIAN, OcrScript.PERSIAN, "متن"),
            onInsert = { inserted = it },
        )
        composeRule.onNodeWithTag("ocr-insert").assertIsEnabled()
        composeRule.onNodeWithTag("ocr-result-field").performTextClearance()
        composeRule.onNodeWithTag("ocr-insert").assertIsNotEnabled()
        composeRule.onNodeWithTag("ocr-insert").performClick()
        assertEquals(null, inserted)
    }

    @Test
    fun languageChipsRetryAndCloseCallbacksWork() {
        var language: OcrLanguage? = null
        var retries = 0
        var dismisses = 0
        setContent(
            state = OcrJobState.Done(OcrLanguage.AUTO, OcrScript.PERSIAN, "متن"),
            onLanguageChange = { language = it },
            onRetry = { retries += 1 },
            onDismiss = { dismisses += 1 },
        )
        composeRule.onNodeWithTag("ocr-lang-fa").performClick()
        assertEquals(OcrLanguage.PERSIAN, language)
        composeRule.onNodeWithTag("ocr-lang-en").performClick()
        assertEquals(OcrLanguage.ENGLISH, language)
        composeRule.onNodeWithTag("ocr-lang-auto").performClick()
        assertEquals(OcrLanguage.AUTO, language)
        composeRule.onNodeWithTag("ocr-retry").performClick()
        assertEquals(1, retries)
        composeRule.onNodeWithTag("ocr-discard").performClick()
        assertEquals(1, dismisses)
        composeRule.onNodeWithTag("ocr-close").performClick()
        assertEquals(2, dismisses)
    }

    @Test
    fun workingPageShowsProgressPercentAndCancelAndLocksLanguage() {
        var cancelled = 0
        var languageChanges = 0
        setContent(
            state = OcrJobState.Working(
                language = OcrLanguage.AUTO,
                stage = OcrStage.RECOGNIZING,
                progress = 0.62f,
                boxIndex = 7,
                boxCount = 12,
            ),
            onCancel = { cancelled += 1 },
            onLanguageChange = { languageChanges += 1 },
        )
        composeRule.onNodeWithText("در حال خواندن متن… ۷ از ۱۲").assertExists()
        composeRule.onNodeWithTag("ocr-percent").assertTextEquals("۶۲٪")
        composeRule.onNodeWithTag("ocr-progress").assertExists()
        composeRule.onNodeWithTag("ocr-insert").assertDoesNotExist()
        composeRule.onNodeWithTag("ocr-retry").assertDoesNotExist()
        composeRule.onNodeWithTag("ocr-lang-fa").assertIsNotEnabled()
        composeRule.onNodeWithTag("ocr-lang-fa").performClick()
        assertEquals(0, languageChanges)
        composeRule.onNodeWithTag("ocr-cancel").assertIsEnabled().performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun workingShowsDetectingAndLoadingStatusText() {
        setContent(
            state = OcrJobState.Working(OcrLanguage.AUTO, OcrStage.LOADING_MODELS, 0.05f),
        )
        composeRule.onNodeWithText("در حال بارگذاری مدل‌های متن‌خوانی…").assertExists()
        composeRule.onNodeWithTag("ocr-percent").assertTextEquals("۵٪")
    }

    @Test
    fun failedPageShowsErrorAndRetry() {
        var retries = 0
        setContent(
            state = OcrJobState.Failed("متنی در عکس پیدا نشد."),
            onRetry = { retries += 1 },
        )
        composeRule.onNodeWithTag("ocr-error").assertTextEquals("متنی در عکس پیدا نشد.")
        composeRule.onNodeWithTag("ocr-retry").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun cancelledPageShowsMessageAndRetry() {
        var retries = 0
        setContent(state = OcrJobState.Cancelled, onRetry = { retries += 1 })
        composeRule.onNodeWithTag("ocr-cancelled").assertTextEquals("متن‌خوانی لغو شد.")
        composeRule.onNodeWithTag("ocr-retry").performClick()
        assertEquals(1, retries)
    }
}
