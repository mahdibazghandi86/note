package ir.vandad.note.ui.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PhotoEditorDialogTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleBitmap(): Bitmap {
        val width = 120
        val height = 90
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = when {
                    x < width / 2 && y < height / 2 -> Color.rgb(220, 50, 50)
                    x >= width / 2 && y < height / 2 -> Color.rgb(50, 180, 70)
                    x < width / 2 -> Color.rgb(60, 90, 220)
                    else -> Color.rgb(210, 210, 210)
                }
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    private fun showEditor(
        source: Bitmap,
        onApply: (Bitmap) -> Unit,
        onDismiss: () -> Unit = {},
        onOcr: ((Bitmap) -> Unit)? = null,
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                PhotoEditorContent(source = source, onDismiss = onDismiss, onApply = onApply, onOcr = onOcr)
            }
        }
    }

    @Test
    fun ocrButtonIsHiddenWithoutCallback() {
        showEditor(sampleBitmap(), onApply = {})
        composeRule.onNodeWithTag("photo-editor-ocr").assertDoesNotExist()
    }

    @Test
    fun ocrButtonIsShownWithCallback() {
        showEditor(sampleBitmap(), onApply = {}, onOcr = {})
        composeRule.onNodeWithTag("photo-editor-ocr").assertExists()
    }

    @Test
    fun ocrButtonAppliesEditedBitmapToOcrCallbackWithoutInsertingNormally() {
        var ocr: Bitmap? = null
        var applied = 0
        showEditor(sampleBitmap(), onApply = { applied += 1 }, onOcr = { ocr = it })
        composeRule.onNodeWithTag("photo-mode-grayscale").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-editor-ocr").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { ocr != null }
        val bitmap = ocr!!
        assertEquals(120, bitmap.width)
        assertEquals(90, bitmap.height)
        val color = bitmap.getPixel(20, 20)
        assertEquals((color shr 16) and 0xFF, (color shr 8) and 0xFF)
        assertEquals(0, applied)
    }

    @Test
    fun allModesSlidersCropAreaAndApplyButtonAreShown() {
        showEditor(sampleBitmap(), onApply = {})
        composeRule.onNodeWithTag("photo-editor").assertExists()
        composeRule.onNodeWithTag("photo-crop-area").assertExists()
        composeRule.onNodeWithTag("photo-brightness").assertExists()
        composeRule.onNodeWithTag("photo-contrast").assertExists()
        composeRule.onNodeWithTag("photo-editor-apply").assertExists()
        for (mode in PhotoFilterMode.entries) {
            composeRule.onNodeWithTag("photo-mode-${mode.name.lowercase()}").assertExists()
        }
    }

    @Test
    fun choosingGrayscaleThenApplyingReturnsAGrayscaleBitmapOfTheSameSize() {
        var result: Bitmap? = null
        showEditor(sampleBitmap(), onApply = { result = it })
        composeRule.onNodeWithTag("photo-mode-grayscale").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-editor-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { result != null }

        val bitmap = result!!
        assertEquals(120, bitmap.width)
        assertEquals(90, bitmap.height)
        val color = bitmap.getPixel(20, 20)
        assertEquals((color shr 16) and 0xFF, (color shr 8) and 0xFF)
        assertEquals((color shr 8) and 0xFF, color and 0xFF)
    }

    @Test
    fun blackAndWhiteModeOutputsOnlyBlackAndWhite() {
        var result: Bitmap? = null
        showEditor(sampleBitmap(), onApply = { result = it })
        composeRule.onNodeWithTag("photo-mode-black_white").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-editor-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { result != null }

        val bitmap = result!!
        val values = mutableSetOf<Int>()
        for (x in 0 until bitmap.width step 10) {
            val color = bitmap.getPixel(x, 20)
            values += (color shr 16) and 0xFF
            assertEquals((color shr 16) and 0xFF, color and 0xFF)
        }
        assertTrue(values.all { it == 0 || it == 255 })
    }

    @Test
    fun draggingACropCornerCropsTheAppliedBitmap() {
        var result: Bitmap? = null
        showEditor(sampleBitmap(), onApply = { result = it })
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-crop-area").performTouchInput {
            down(Offset(2f, 2f))
            moveBy(Offset(width * 0.06f, height * 0.06f))
            moveBy(Offset(width * 0.20f, height * 0.20f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-editor-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { result != null }

        val bitmap = result!!
        assertNotNull(bitmap)
        assertTrue("Width should shrink after manual crop, was ${bitmap.width}", bitmap.width < 120)
        assertTrue("Height should shrink after manual crop, was ${bitmap.height}", bitmap.height < 90)
        assertTrue(bitmap.width > 40)
        assertTrue(bitmap.height > 30)
    }

    @Test
    fun applyingDefaultDocumentModeChangesThePixels() {
        val source = sampleBitmap()
        var result: Bitmap? = null
        showEditor(source, onApply = { result = it })
        composeRule.onNodeWithTag("photo-editor-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { result != null }
        val edited = result!!
        assertEquals(120, edited.width)
        assertEquals(90, edited.height)
        val originalGray = source.getPixel(100, 70)
        val editedGray = edited.getPixel(100, 70)
        assertTrue((editedGray and 0xFF) > (originalGray and 0xFF))
        assertTrue(edited !== source)
    }
}
