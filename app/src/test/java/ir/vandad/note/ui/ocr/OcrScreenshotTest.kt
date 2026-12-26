package ir.vandad.note.ui.ocr

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ocr.OcrJobState
import ir.vandad.note.ocr.OcrLanguage
import ir.vandad.note.ocr.OcrScript
import ir.vandad.note.ocr.OcrStage
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Writes screenshots/ocr_preview_dark.png and screenshots/ocr_progress_dark.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OcrScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent(state: OcrJobState) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                OcrPreviewContent(
                    state = state,
                    language = OcrLanguage.AUTO,
                    onLanguageChange = {},
                    onCancel = {},
                    onRetry = {},
                    onInsert = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun ocrPreviewDone() {
        setContent(
            OcrJobState.Done(
                language = OcrLanguage.AUTO,
                script = OcrScript.MIXED,
                text = "قاعدهٔ زنجیره‌ای: مشتق تابع مرکب برابر است با مشتق تابع بیرونی ضربدر مشتق تابع درونی.\n" +
                    "The derivative of sin(x²) is 2x·cos(x²).\n" +
                    "در تاریخ ۱۴۰۵/۱۰/۰۴ — متن‌خوانی کاملاً آفلاین روی همین گوشی.",
            ),
        )
        composeRule.waitForIdle()
        composeRule.captureScreenshot("ocr_preview_dark.png")
    }

    @Test
    fun ocrPreviewProgress() {
        setContent(
            OcrJobState.Working(
                language = OcrLanguage.AUTO,
                stage = OcrStage.RECOGNIZING,
                progress = 0.62f,
                boxIndex = 7,
                boxCount = 12,
            ),
        )
        composeRule.waitForIdle()
        composeRule.captureScreenshot("ocr_progress_dark.png")
    }
}
