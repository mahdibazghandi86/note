package ir.vandad.note.ui.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
class ScannerDialogTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val trueCorners = listOf(
        ScanPoint(0.15f, 0.13f),
        ScanPoint(0.85f, 0.23f),
        ScanPoint(0.75f, 0.90f),
        ScanPoint(0.10f, 0.77f),
    )

    private fun syntheticPage(): Bitmap {
        val width = 400
        val height = 300
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(58, 52, 46))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val page = Path().apply {
            moveTo(trueCorners[0].x * width, trueCorners[0].y * height)
            lineTo(trueCorners[1].x * width, trueCorners[1].y * height)
            lineTo(trueCorners[2].x * width, trueCorners[2].y * height)
            lineTo(trueCorners[3].x * width, trueCorners[3].y * height)
            close()
        }
        paint.color = Color.rgb(242, 236, 222)
        canvas.drawPath(page, paint)
        paint.color = Color.rgb(45, 48, 56)
        paint.strokeWidth = 5f
        for (i in 0..5) {
            val y = 95f + i * 28f
            canvas.drawLine(95f, y, 290f - (i % 2) * 40f, y + 10f, paint)
        }
        // A little colour so shadow removal and readability changes are visible.
        paint.color = Color.rgb(190, 60, 60)
        canvas.drawRect(110f, 65f, 140f, 82f, paint)
        paint.color = Color.rgb(50, 130, 190)
        canvas.drawRect(270f, 110f, 292f, 200f, paint)
        return bitmap
    }

    private fun showScanner(
        source: Bitmap,
        onApply: (Bitmap) -> Unit,
        onDismiss: () -> Unit = {},
        onOcr: ((Bitmap) -> Unit)? = null,
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                ScannerContent(source = source, onDismiss = onDismiss, onApply = onApply, onOcr = onOcr)
            }
        }
    }

    @Test
    fun ocrButtonPassesThePerspectiveCorrectedScanToOcrCallback() {
        val source = syntheticPage()
        var ocr: Bitmap? = null
        var applied = 0
        showScanner(source, onApply = { applied += 1 }, onOcr = { ocr = it })
        waitForDetectionAndPreview()
        composeRule.onNodeWithTag("scanner-ocr").assertExists().performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) { ocr != null }

        val bitmap = ocr!!
        val expected = ScannerProcessor.processScan(source, ScannerProcessor.detectDocument(source).quad)
        assertEquals(expected.width, bitmap.width)
        assertEquals(expected.height, bitmap.height)
        assertTrue(bitmap.width < source.width)
        assertEquals(0, applied)
    }

    private fun waitForDetectionAndPreview() {
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.onAllNodes(hasTestTag("scanner-status")).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodes(hasTestTag("scanner-preview-image")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun showsOriginalWithDetectedCornersPreviewAndAllControls() {
        showScanner(syntheticPage(), onApply = {})
        waitForDetectionAndPreview()
        composeRule.onNodeWithTag("scanner-screen").assertExists()
        composeRule.onNodeWithTag("scanner-corners-area").assertExists()
        composeRule.onNodeWithTag("scanner-preview-image").assertExists()
        composeRule.onNodeWithTag("scanner-auto-detect").assertExists()
        composeRule.onNodeWithTag("scanner-rotate").assertExists()
        composeRule.onNodeWithTag("scanner-shadows").assertExists()
        composeRule.onNodeWithTag("scanner-enhance").assertExists()
        composeRule.onNodeWithText("لبه‌ها پیدا شد").assertExists()
    }

    @Test
    fun applyReturnsThePerspectiveCorrectedBitmap() {
        val source = syntheticPage()
        var result: Bitmap? = null
        showScanner(source, onApply = { result = it })
        waitForDetectionAndPreview()
        composeRule.onNodeWithTag("scanner-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) { result != null }

        val bitmap = result!!
        assertNotNull(bitmap)
        val detection = ScannerProcessor.detectDocument(source)
        val expected = ScannerProcessor.processScan(source, detection.quad)
        assertEquals(expected.width, bitmap.width)
        assertEquals(expected.height, bitmap.height)
        assertTrue(bitmap.width < source.width)
        assertTrue(bitmap.height < source.height)
    }

    @Test
    fun rotateButtonRotatesTheAppliedScan() {
        val source = syntheticPage()
        var result: Bitmap? = null
        showScanner(source, onApply = { result = it })
        waitForDetectionAndPreview()
        composeRule.onNodeWithTag("scanner-rotate").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scanner-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) { result != null }

        val bitmap = result!!
        val auto = ScannerProcessor.processScan(source, ScannerProcessor.detectDocument(source).quad)
        assertTrue("Expected landscape auto output", auto.width > auto.height)
        assertTrue("One quarter turn should make it portrait", bitmap.height > bitmap.width)
        assertEquals(auto.width, bitmap.height)
        assertEquals(auto.height, bitmap.width)
    }

    @Test
    fun togglesAndAutoDetectButtonCanBeTapped() {
        showScanner(syntheticPage(), onApply = {})
        waitForDetectionAndPreview()
        composeRule.onNodeWithTag("scanner-shadows").performClick()
        composeRule.onNodeWithTag("scanner-enhance").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scanner-shadows").performClick()
        composeRule.onNodeWithTag("scanner-enhance").performClick()
        composeRule.onNodeWithTag("scanner-auto-detect").performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.onAllNodes(hasTestTag("scanner-status")).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodes(hasTestTag("scanner-preview-image")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("scanner-apply").assertExists()
    }

    @Test
    fun draggingATopLeftCornerChangesTheCorrectedSize() {
        val source = syntheticPage()
        val detection = ScannerProcessor.detectDocument(source)
        val auto = ScannerProcessor.processScan(source, detection.quad)
        var result: Bitmap? = null
        showScanner(source, onApply = { result = it })
        waitForDetectionAndPreview()

        val area = composeRule.onNodeWithTag("scanner-corners-area").fetchSemanticsNode()
        val corner = detection.quad.topLeft
        val startX = corner.x * area.size.width
        val startY = corner.y * area.size.height
        composeRule.onNodeWithTag("scanner-corners-area").performTouchInput {
            down(Offset(startX, startY))
            moveBy(Offset(width * 0.05f, height * 0.05f))
            moveBy(Offset(width * 0.30f, height * 0.27f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scanner-apply").performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) { result != null }

        val bitmap = result!!
        assertTrue(
            "Dragging the top-left corner inward should shrink the top edge / width: auto=${auto.width}, manual=${bitmap.width}",
            bitmap.width < auto.width,
        )
    }
}
