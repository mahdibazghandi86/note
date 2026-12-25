package ir.vandad.note

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the launcher icon on its real adaptive background for the README
 * (screenshots/icon.png) and checks that every opaque mark is pure white on a
 * neutral dark background with no green or blue tint.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class IconPreviewTest {

    @Test
    fun launcherIconPreview() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val background = context.getColor(R.color.ic_launcher_background)
        val bgRed = Color.red(background)
        val bgGreen = Color.green(background)
        val bgBlue = Color.blue(background)
        assertEquals("Icon background must be neutral (no color tint)", bgRed, bgGreen)
        assertEquals("Icon background must be neutral (no color tint)", bgGreen, bgBlue)
        assertTrue("Icon background must be dark", bgRed < 64)

        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)
        val drawable = context.getDrawable(R.drawable.ic_launcher_foreground)
        requireNotNull(drawable) { "ic_launcher_foreground is missing" }
        // Inset like the adaptive icon viewport, with a little breathing room.
        val inset = (size * 0.04f).toInt()
        drawable.setBounds(-inset, -inset, size + inset, size + inset)
        drawable.draw(canvas)

        var pureWhite = 0
        var colored = 0
        var inked = 0
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            if (r != g || g != b) colored++
            if (r == 255 && g == 255 && b == 255) pureWhite++
            if (r > bgRed) inked++
        }
        assertEquals("Icon mark must be white/gray only, with no green or blue tint", 0, colored)
        assertTrue("Icon mark must contain pure white pixels (found $pureWhite)", pureWhite > 2_000)
        assertTrue("Icon mark must be visible on the dark background", inked > 2_000)

        val dir = File(System.getProperty("screenshot.dir") ?: "screenshots").apply { mkdirs() }
        val file = File(dir, "icon.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("Icon preview is empty: $file", file.length() > 0)

        // The launcher label must be exactly "Note" (the in-app brand stays Persian).
        val label = context.getString(R.string.launcher_name)
        assertEquals("Note", label)
        assertEquals(label, context.applicationInfo.loadLabel(context.packageManager).toString())
    }
}
