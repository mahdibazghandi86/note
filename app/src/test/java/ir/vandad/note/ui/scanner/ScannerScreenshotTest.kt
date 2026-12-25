package ir.vandad.note.ui.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Writes screenshots/scanner_dark.png using a synthetic photographed page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScannerScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun samplePhoto(): Bitmap {
        val width = 900
        val height = 650
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Dark wooden desk with a soft light on the left.
        val desk = Paint().apply { color = Color.rgb(72, 62, 52) }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), desk)
        val lamp = Paint().apply {
            color = Color.argb(55, 255, 225, 170)
            style = Paint.Style.STROKE
            strokeWidth = 150f
        }
        canvas.drawCircle(130f, 140f, 100f, lamp)

        val corners = listOf(
            floatArrayOf(120f, 80f),
            floatArrayOf(790f, 135f),
            floatArrayOf(700f, 585f),
            floatArrayOf(75f, 500f),
        )
        val page = Path().apply {
            moveTo(corners[0][0], corners[0][1])
            lineTo(corners[1][0], corners[1][1])
            lineTo(corners[2][0], corners[2][1])
            lineTo(corners[3][0], corners[3][1])
            close()
        }
        // Shadow under the page.
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 0, 0, 0) }
        canvas.save()
        canvas.translate(10f, 12f)
        canvas.drawPath(page, shadow)
        canvas.restore()

        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(233, 226, 209) }
        canvas.drawPath(page, paper)
        canvas.save()
        canvas.clipPath(page)

        // A shadow gradient across the right side of the page.
        val shadowPaint = Paint().apply {
            shader = android.graphics.LinearGradient(
                420f, 0f, 800f, 520f,
                Color.argb(0, 0, 0, 0), Color.argb(120, 20, 18, 16),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadowPaint)

        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(42, 108, 168) }
        canvas.drawRoundRect(150f, 130f, 750f, 190f, 16f, 16f, header)
        val headerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 243, 252) }
        canvas.drawRoundRect(430f, 148f, 715f, 170f, 10f, 10f, headerLine)

        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(46, 50, 60)
            strokeWidth = 15f
            strokeCap = Paint.Cap.ROUND
        }
        val ends = listOf(680f, 730f, 620f, 700f, 560f, 650f, 600f, 520f)
        ends.forEachIndexed { index, end ->
            val y = 250f + index * 40f
            canvas.drawLine(165f + index * 4f, y, end, y + index * 5f, ink)
        }
        val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 250, 220, 80) }
        canvas.drawRoundRect(160f, 408f, 470f, 432f, 10f, 10f, mark)
        val note = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(196, 62, 58) }
        canvas.drawRoundRect(165f, 520f, 215f, 545f, 6f, 6f, note)
        val chart = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(56, 140, 96) }
        canvas.drawRoundRect(500f, 470f, 650f, 560f, 14f, 14f, chart)
        canvas.restore()
        return bitmap
    }

    @Test
    fun scannerDark() {
        val source = samplePhoto()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                ScannerContent(source = source, onDismiss = {}, onApply = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasTestTag("scanner-status")).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodes(hasTestTag("scanner-preview-image")).fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(300)
        composeRule.waitForIdle()
        composeRule.captureScreenshot("scanner_dark.png")
    }
}
