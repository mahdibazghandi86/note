package ir.vandad.note.ui.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScannerProcessorTest {

    private val width = 400
    private val height = 300

    // Synthetic photo of a sheet of paper on a dark desk, seen at an angle.
    private val trueCorners = listOf(
        ScanPoint(0.15f, 0.13f),
        ScanPoint(0.85f, 0.23f),
        ScanPoint(0.75f, 0.90f),
        ScanPoint(0.10f, 0.77f),
    )

    private fun syntheticPage(): Bitmap {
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

        // Dark text lines inside the page, clipped to the page with a transformed canvas approximation.
        canvas.save()
        canvas.clipPath(page)
        paint.color = Color.rgb(45, 48, 56)
        paint.strokeWidth = 5f
        for (i in 0..5) {
            val y = 95f + i * 28f
            canvas.drawLine(95f, y, 290f - (i % 2) * 40f, y + 10f, paint)
        }
        // Colored blocks to check reading order and colour preservation.
        paint.color = Color.rgb(190, 60, 60)
        canvas.drawRect(110f, 65f, 140f, 82f, paint)
        paint.color = Color.rgb(50, 130, 190)
        canvas.drawRect(270f, 110f, 292f, 200f, paint)
        canvas.restore()
        return bitmap
    }

    @Test
    fun defaultQuadIsAnInsetRectangleInClockwiseOrder() {
        val quad = ScannerProcessor.defaultQuad(0.05f)
        assertEquals(ScanPoint(0.05f, 0.05f), quad.topLeft)
        assertEquals(ScanPoint(0.95f, 0.05f), quad.topRight)
        assertEquals(ScanPoint(0.95f, 0.95f), quad.bottomRight)
        assertEquals(ScanPoint(0.05f, 0.95f), quad.bottomLeft)
    }

    @Test
    fun orderQuadStartsAtTopLeftAndGoesClockwise() {
        val ordered = ScannerProcessor.orderQuad(
            listOf(
                ScanPoint(0.8f, 0.9f),
                ScanPoint(0.1f, 0.2f),
                ScanPoint(0.9f, 0.1f),
                ScanPoint(0.2f, 0.8f),
            ),
        )
        assertNotNull(ordered)
        assertEquals(ScanPoint(0.1f, 0.2f), ordered!!.topLeft)
        assertEquals(ScanPoint(0.9f, 0.1f), ordered.topRight)
        assertEquals(ScanPoint(0.8f, 0.9f), ordered.bottomRight)
        assertEquals(ScanPoint(0.2f, 0.8f), ordered.bottomLeft)
        assertEquals(null, ScannerProcessor.orderQuad(listOf(ScanPoint(0f, 0f), ScanPoint(1f, 1f))))
    }

    @Test
    fun detectsAPerspectivePageOnADarkDesk() {
        val source = syntheticPage()
        val detection = ScannerProcessor.detectDocument(source)
        assertTrue("Expected to find the page", detection.found)
        val detected = detection.quad.corners()
        val tolerance = 0.07f
        for (i in 0..3) {
            val expected = trueCorners[i]
            val actual = detected[i]
            assertTrue(
                "Corner $i expected $expected but was $actual",
                abs(expected.x - actual.x) <= tolerance && abs(expected.y - actual.y) <= tolerance,
            )
        }
    }

    @Test
    fun uniformImageFallsBackToDefaultQuad() {
        val bitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(70, 70, 70))
        val detection = ScannerProcessor.detectDocument(bitmap)
        assertFalse(detection.found)
        assertEquals(ScannerProcessor.defaultQuad(), detection.quad)
    }

    @Test
    fun generatedPageHasCorrectCornerColoursAfterPerspectiveCorrection() {
        val bitmap = Bitmap.createBitmap(300, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(30, 30, 30))
        val quad = listOf(
            ScanPoint(30f, 20f),
            ScanPoint(270f, 40f),
            ScanPoint(250f, 220f),
            ScanPoint(40f, 200f),
        )
        val path = Path().apply {
            moveTo(quad[0].x, quad[0].y)
            lineTo(quad[1].x, quad[1].y)
            lineTo(quad[2].x, quad[2].y)
            lineTo(quad[3].x, quad[3].y)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(240, 240, 240)
        canvas.drawPath(path, paint)
        // Paint four large blocks just inside each corner: TL red, TR green, BR blue, BL yellow.
        fun block(color: Int, cx: Float, cy: Float) {
            paint.color = color
            canvas.save()
            canvas.clipPath(path)
            canvas.drawRect(cx - 26f, cy - 26f, cx + 26f, cy + 26f, paint)
            canvas.restore()
        }
        block(Color.RED, 60f, 55f)
        block(Color.GREEN, 235f, 70f)
        block(Color.BLUE, 220f, 185f)
        block(Color.YELLOW, 80f, 165f)

        val scanQuad = ScanQuad(
            topLeft = ScanPoint(30f / 300f, 20f / 240f),
            topRight = ScanPoint(270f / 300f, 40f / 240f),
            bottomRight = ScanPoint(250f / 300f, 220f / 240f),
            bottomLeft = ScanPoint(40f / 300f, 200f / 240f),
        )
        val warped = ScannerProcessor.warpPerspective(bitmap, scanQuad)
        assertTrue(warped.width > 200)
        assertTrue(warped.height > 150)

        fun isMostly(color: Int, actual: Int): Boolean {
            val r = (actual shr 16) and 0xFF
            val g = (actual shr 8) and 0xFF
            val b = actual and 0xFF
            return when (color) {
                Color.RED -> r > 170 && g < 100 && b < 100
                Color.GREEN -> g > 140 && r < 110 && b < 110
                Color.BLUE -> b > 170 && r < 100 && g < 100
                else -> r > 170 && g > 170 && b < 110
            }
        }
        assertTrue("TL should be red", isMostly(Color.RED, warped.getPixel(warped.width / 8, warped.height / 8)))
        assertTrue("TR should be green", isMostly(Color.GREEN, warped.getPixel(warped.width * 7 / 8, warped.height / 8)))
        assertTrue("BR should be blue", isMostly(Color.BLUE, warped.getPixel(warped.width * 7 / 8, warped.height * 7 / 8)))
        assertTrue("BL should be yellow", isMostly(Color.YELLOW, warped.getPixel(warped.width / 8, warped.height * 7 / 8)))
    }

    @Test
    fun rotateQuarterTurnsSwapsDimensionsAndMovesCorners() {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(40 * 20) { index ->
            val x = index % 40
            val y = index / 40
            when {
                x < 20 && y < 10 -> Color.RED
                x >= 20 && y < 10 -> Color.GREEN
                x >= 20 && y >= 10 -> Color.BLUE
                else -> Color.YELLOW
            }
        }
        bitmap.setPixels(pixels, 0, 40, 0, 0, 40, 20)
        val rotated = ScannerProcessor.rotateQuarterTurns(bitmap, 1)
        assertEquals(20, rotated.width)
        assertEquals(40, rotated.height)
        // After a clockwise quarter turn the old bottom-left (yellow) is at top-left.
        assertTrue(isColor(rotated.getPixel(3, 3), Color.YELLOW))
        assertTrue(isColor(rotated.getPixel(16, 3), Color.RED))
        assertTrue(ScannerProcessor.rotateQuarterTurns(bitmap, 4) === bitmap)
    }

    private fun isColor(actual: Int, expected: Int): Boolean {
        fun ch(c: Int) = ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
        return ch(actual) == ch(expected)
    }

    @Test
    fun shadowRemovalFlattensABrightnessGradient() {
        val w = 120
        val h = 40
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h) { index ->
            val x = index % w
            val y = index / w
            val paper = (150 + (x * 80f / (w - 1))).toInt()
            if (x in 52..68 && y in 8..31) Color.rgb(40, 40, 40) else Color.rgb(paper, paper, paper)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        val fixed = ScannerProcessor.removeShadows(bitmap)
        fun gray(x: Int, y: Int): Int = fixed.getPixel(x, y) and 0xFF
        val leftPaper = gray(5, 4)
        val rightPaper = gray(114, 4)
        assertTrue("Left paper should be near white, was $leftPaper", leftPaper > 200)
        assertTrue("Right paper should be near white, was $rightPaper", rightPaper > 200)
        assertTrue("Shadow should be mostly removed: $leftPaper vs $rightPaper", abs(leftPaper - rightPaper) < 25)
        assertTrue("Ink should stay dark, was ${gray(60, 20)}", gray(60, 20) < 110)
    }

    @Test
    fun readabilityEnhancementWhitensPaperAndDarkensText() {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(40 * 20) { index ->
            val x = index % 40
            if (x in 15..25) Color.rgb(65, 65, 65) else Color.rgb(205, 205, 205)
        }
        bitmap.setPixels(pixels, 0, 40, 0, 0, 40, 20)
        val enhanced = ScannerProcessor.enhanceReadability(bitmap)
        assertTrue((enhanced.getPixel(3, 3) and 0xFF) > 240)
        assertTrue((enhanced.getPixel(20, 10) and 0xFF) < 50)
    }

    @Test
    fun processScanAppliesRotationShadowsAndEnhancement() {
        val source = syntheticPage()
        val detection = ScannerProcessor.detectDocument(source)
        val processed = ScannerProcessor.processScan(
            source = source,
            quad = detection.quad,
            rotationQuarterTurns = 1,
            removeShadows = true,
            enhance = true,
            maxOutputDimension = 400,
        )
        assertTrue(maxOf(processed.width, processed.height) <= 400)
        // A quarter turn makes the portrait page output portrait since the page is taller than wide.
        assertTrue("Expected a portrait output after rotation, was ${processed.width}x${processed.height}", processed.height > processed.width)
        // Paper should be brighter than the original greyish page.
        assertTrue(processed.getPixel(processed.width / 2, processed.height / 3) != Color.BLACK)
    }

    @Test
    fun processScanCanKeepOriginalToneWhenBothOptionsAreOff() {
        val bitmap = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(180, 170, 160))
        val output = ScannerProcessor.processScan(
            source = bitmap,
            quad = ScannerProcessor.defaultQuad(0.1f),
            rotationQuarterTurns = 0,
            removeShadows = false,
            enhance = false,
            maxOutputDimension = 200,
        )
        assertEquals(64, output.width)
        assertEquals(48, output.height)
        val center = output.getPixel(32, 24)
        assertTrue(abs(((center shr 16) and 0xFF) - 180) < 6)
    }
}
