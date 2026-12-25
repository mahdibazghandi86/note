package ir.vandad.note

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Draws the launcher icon on its dark background for the README (screenshots/icon.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class IconPreviewTest {

    @Test
    fun launcherIconPreview() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#0D1117"))
        // Draw the adaptive icon inside a rounded square so the preview looks like a phone icon.
        val drawable = context.getDrawable(R.drawable.ic_launcher_foreground)
        requireNotNull(drawable) { "ic_launcher_foreground is missing" }
        val inset = (size * 0.08f).toInt()
        drawable.setBounds(-inset, -inset, size + inset, size + inset)
        drawable.draw(canvas)

        val dir = File(System.getProperty("screenshot.dir") ?: "screenshots").apply { mkdirs() }
        val file = File(dir, "icon.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("Icon preview is empty: $file", file.length() > 0)
    }
}
