package ir.vandad.note.ui.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ocr.OcrEngine
import ir.vandad.note.ocr.OcrJobManager
import ir.vandad.note.ocr.OcrJobState
import ir.vandad.note.ocr.OcrLanguage
import ir.vandad.note.ocr.OcrResult
import ir.vandad.note.ocr.OcrScript
import ir.vandad.note.ocr.OcrStage
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Editor-level OCR flow using an immediate fake engine: existing image opens
 * the viewer, OCR produces a preview, the edited text is inserted at the caret,
 * the image block stays in the note, and the note is saved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OcrEditorFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val imagePath = "assets/img-1.jpg"
    private val imageLine = "![عکس]($imagePath)"
    private val markdown = "جملهٔ اول دربارهٔ مشتق.\n\n$imageLine\n\nجملهٔ دوم دربارهٔ انتگرال."

    private fun fakeImage(): ImageBitmap {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(200, 180, 140))
        return bitmap.asImageBitmap()
    }

    @Test
    fun viewerOcrInsertsEditedTextKeepsImageBlockAndSavesNote() {
        val engine = object : OcrEngine {
            override suspend fun recognize(
                image: Bitmap,
                language: OcrLanguage,
                onProgress: (OcrStage, Float, Int, Int) -> Unit,
            ): OcrResult {
                onProgress(OcrStage.RECOGNIZING, 1f, 1, 1)
                return OcrResult(
                    text = "متن استخراج‌شده از عکس",
                    script = OcrScript.PERSIAN,
                    boxCount = 1,
                )
            }
        }
        val manager = OcrJobManager(
            engineProvider = { engine },
            jobDispatcher = UnconfinedTestDispatcher(),
        )
        val image = fakeImage()
        var latestText = markdown
        var saves = 0

        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = markdown,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = { latestText = it },
                    onSave = { saves += 1 },
                    loadImage = { image },
                    ocrJobManager = manager,
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasTestTag("note-image-$imagePath"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-image-$imagePath").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image-viewer").assertExists()
        composeRule.onNodeWithTag("image-viewer-ocr").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasTestTag("ocr-result-field"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(OcrJobState.Done(OcrLanguage.AUTO, OcrScript.PERSIAN, "متن استخراج‌شده از عکس"), manager.state.value)
        composeRule.onNodeWithTag("ocr-result-field").performTextReplacement("متن ویرایش‌شده برای درج")
        composeRule.onNodeWithTag("ocr-insert").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(hasTestTag("ocr-dialog")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()

        assertTrue(
            "Expected inserted edited text at the end, got: $latestText",
            latestText.endsWith("متن ویرایش‌شده برای درج"),
        )
        assertTrue("Image markdown must stay in the note", latestText.contains(imageLine))
        assertEquals(
            "Image block must stay exactly once",
            1,
            Regex(Regex.escape(imageLine)).findAll(latestText).count(),
        )
        assertEquals(1, saves)
        assertEquals(OcrJobState.Idle, manager.state.value)
    }
}
