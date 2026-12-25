package ir.vandad.note.ui.photo

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoProcessorTest {

    private fun bitmap(width: Int, height: Int, pixel: (Int, Int) -> Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = pixel(x, y)
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    private fun sample(): Bitmap = bitmap(80, 60) { x, y ->
        when {
            x < 40 && y < 30 -> Color.rgb(220, 40, 40)
            x >= 40 && y < 30 -> Color.rgb(40, 180, 60)
            x < 40 -> Color.rgb(60, 90, 220)
            else -> Color.rgb(200, 200, 200)
        }
    }

    private fun pixelAt(bitmap: Bitmap, x: Int, y: Int): Int = bitmap.getPixel(x, y)

    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF

    @Test
    fun cropNormalizedUsesTheRequestedRectangleAndKeepsAtLeastOnePixel() {
        val source = sample()
        val cropped = PhotoProcessor.cropNormalized(source, RectF(0.25f, 0.25f, 0.75f, 0.75f))
        assertEquals(40, cropped.width)
        assertEquals(30, cropped.height)

        val tiny = PhotoProcessor.cropNormalized(source, RectF(0.5f, 0.5f, 0.5f, 0.5f))
        assertTrue(tiny.width >= 1 && tiny.height >= 1)

        val full = PhotoProcessor.cropNormalized(source, RectF(0f, 0f, 1f, 1f))
        assertTrue(full === source)
    }

    @Test
    fun grayscaleModeMakesEveryChannelEqual() {
        val source = sample()
        val result = PhotoProcessor.applyFilter(source, PhotoFilterMode.GRAYSCALE, 0f, 1f)
        for (point in listOf(10 to 10, 60 to 10, 10 to 45, 60 to 45)) {
            val color = pixelAt(result, point.first, point.second)
            assertEquals(red(color), green(color))
            assertEquals(green(color), blue(color))
        }
    }

    @Test
    fun blackAndWhiteModeProducesOnlyBlackAndWhitePixels() {
        val source = bitmap(20, 10) { x, _ -> if (x < 10) Color.rgb(220, 40, 40) else Color.rgb(230, 230, 230) }
        val result = PhotoProcessor.applyFilter(source, PhotoFilterMode.BLACK_WHITE, 0f, 1f)
        val values = mutableSetOf<Int>()
        for (x in 0 until 20) {
            val color = pixelAt(result, x, 5)
            assertEquals(red(color), green(color))
            assertEquals(green(color), blue(color))
            values += red(color)
        }
        assertEquals(setOf(0, 255), values)
    }

    @Test
    fun documentAndWhiteboardModesBrightenPaperAndKeepTextReadable() {
        val source = bitmap(10, 10) { x, _ -> if (x < 5) Color.rgb(180, 180, 180) else Color.rgb(40, 40, 40) }
        val document = PhotoProcessor.applyFilter(source, PhotoFilterMode.DOCUMENT, 0f, 1f)
        assertTrue(red(pixelAt(document, 1, 1)) > 180)
        assertTrue(red(pixelAt(document, 7, 7)) < 80)

        val whiteboard = PhotoProcessor.applyFilter(source, PhotoFilterMode.WHITEBOARD, 0f, 1f)
        assertTrue("Whiteboard paper should be much brighter", red(pixelAt(whiteboard, 1, 1)) > 220)
        assertTrue("Whiteboard ink should stay dark", red(pixelAt(whiteboard, 7, 7)) < 80)
    }

    @Test
    fun magicColorMakesAColorPixelMoreVivid() {
        val source = bitmap(4, 4) { _, _ -> Color.rgb(220, 40, 40) }
        val result = PhotoProcessor.applyFilter(source, PhotoFilterMode.MAGIC_COLOR, 0f, 1f)
        val color = pixelAt(result, 1, 1)
        assertTrue(red(color) > red(Color.rgb(220, 40, 40)))
        assertTrue(green(color) < 40)
        assertTrue(blue(color) < 40)
    }

    @Test
    fun brightnessMovesMidGrayUpAndDown() {
        val source = bitmap(4, 4) { _, _ -> Color.rgb(128, 128, 128) }
        val brighter = PhotoProcessor.applyFilter(source, PhotoFilterMode.GRAYSCALE, 0.3f, 1f)
        val darker = PhotoProcessor.applyFilter(source, PhotoFilterMode.GRAYSCALE, -0.3f, 1f)
        assertTrue(red(pixelAt(brighter, 1, 1)) > 180)
        assertTrue(red(pixelAt(darker, 1, 1)) < 70)
    }

    @Test
    fun contrastIncreasesTheDistanceBetweenLightAndDark() {
        val source = bitmap(10, 4) { x, _ -> if (x < 5) Color.rgb(100, 100, 100) else Color.rgb(160, 160, 160) }
        val flat = PhotoProcessor.applyFilter(source, PhotoFilterMode.GRAYSCALE, 0f, 0.6f)
        val strong = PhotoProcessor.applyFilter(source, PhotoFilterMode.GRAYSCALE, 0f, 1.8f)
        val flatDiff = red(pixelAt(flat, 7, 1)) - red(pixelAt(flat, 1, 1))
        val strongDiff = red(pixelAt(strong, 7, 1)) - red(pixelAt(strong, 1, 1))
        assertTrue(strongDiff > flatDiff)
    }

    @Test
    fun applyEditsCropsThenFilters() {
        val source = sample()
        val edited = PhotoProcessor.applyEdits(source, RectF(0.25f, 0.25f, 0.75f, 0.75f), PhotoFilterMode.GRAYSCALE, 0f, 1f)
        assertEquals(40, edited.width)
        assertEquals(30, edited.height)
        val color = pixelAt(edited, 5, 5)
        assertEquals(red(color), green(color))
        assertEquals(green(color), blue(color))
    }

    @Test
    fun rotateBitmapRotatesByQuarterTurns() {
        val source = sample()
        val rotated = PhotoProcessor.rotateBitmap(source, 90, recycleInput = false)
        assertEquals(60, rotated.width)
        assertEquals(80, rotated.height)
        val unchanged = PhotoProcessor.rotateBitmap(source, 360, recycleInput = false)
        assertTrue(unchanged === source)
    }

    @Test
    fun previewSourceLimitsTheLongSideWithoutTouchingTheOriginal() {
        val large = bitmap(1000, 500) { _, _ -> Color.GRAY }
        val preview = PhotoProcessor.previewSource(large, maxDimension = 960)
        assertEquals(960, preview.width)
        assertEquals(480, preview.height)
        assertEquals(1000, large.width)
    }

    @Test
    fun jpegRoundTripAndDecodeLimitWork() {
        val bytes = PhotoProcessor.encodeJpeg(sample())
        assertTrue(bytes.isNotEmpty())

        val decoded = runBlocking { PhotoProcessor.decodeBitmap(bytes) }
        assertNotNull(decoded)
        assertEquals(80, decoded!!.width)
        assertEquals(60, decoded.height)

        val large = bitmap(300, 200) { _, _ -> Color.rgb(120, 140, 160) }
        val largeBytes = PhotoProcessor.encodeJpeg(large)
        val small = PhotoProcessor.decodeBitmapBlocking(largeBytes, maxDimension = 100)
        assertNotNull(small)
        assertTrue(maxOf(small!!.width, small.height) <= 100)
    }

    @Test
    fun invalidBytesReturnNull() {
        assertNull(PhotoProcessor.decodeBitmapBlocking(ByteArray(0)))
        assertNull(PhotoProcessor.decodeBitmapBlocking(byteArrayOf(1, 2, 3, 4, 5)))
    }
}
