package ir.vandad.note.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the activity window into a PNG under screenshots/.
 * Robolectric runs this on the computer, so these are not photos of a real phone.
 */
fun <R : TestRule> AndroidComposeTestRule<R, ComponentActivity>.captureScreenshot(name: String) {
    waitForIdle()
    val view: View = activity.window.decorView
    if (view.width == 0 || view.height == 0) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2673, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1233, 2673)
    }
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))

    val dir = File(System.getProperty("screenshot.dir") ?: "screenshots").apply { mkdirs() }
    val file = File(dir, name)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    assertTrue("Screenshot is empty: $file", file.length() > 0 && bitmap.width > 0)
}
