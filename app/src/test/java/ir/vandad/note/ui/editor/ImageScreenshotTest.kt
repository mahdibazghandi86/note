package ir.vandad.note.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.photo.PhotoEditorContent
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Writes screenshots/photo_editor_dark.png, image_viewer_dark.png and
 * editor_image_block.png on the JVM. These are synthetic images, not phone photos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ImageScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun samplePageBitmap(): Bitmap {
        val width = 900
        val height = 620
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(196, 186, 170))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Desk shadow and paper sheet, slightly tilted like a phone photo of a notebook.
        paint.color = Color.argb(70, 0, 0, 0)
        canvas.drawRoundRect(RectF(38f, 48f, 872f, 600f), 18f, 18f, paint)
        canvas.save()
        canvas.rotate(-1.6f, width / 2f, height / 2f)
        paint.color = Color.rgb(248, 244, 233)
        canvas.drawRoundRect(RectF(26f, 26f, width - 26f, height - 22f), 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.rgb(205, 196, 180)
        canvas.drawRoundRect(RectF(26f, 26f, width - 26f, height - 22f), 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        // Ruled lines.
        paint.color = Color.rgb(181, 198, 216)
        paint.strokeWidth = 2f
        for (i in 0..11) {
            val y = 150f + i * 34f
            canvas.drawLine(70f, y, width - 56f, y, paint)
        }
        // Red margin.
        paint.color = Color.rgb(224, 120, 120)
        canvas.drawLine(105f, 70f, 105f, height - 40f, paint)

        // Header band with title bars.
        paint.color = Color.rgb(42, 110, 170)
        canvas.drawRoundRect(RectF(130f, 58f, width - 70f, 104f), 12f, 12f, paint)
        paint.color = Color.rgb(236, 244, 252)
        canvas.drawRoundRect(RectF(width - 360f, 72f, width - 96f, 88f), 7f, 7f, paint)

        // Dark ink text lines.
        paint.color = Color.rgb(48, 55, 66)
        val lineEnds = listOf(640f, 760f, 700f, 520f, 730f, 610f, 470f)
        lineEnds.forEachIndexed { index, end ->
            val y = 150f + index * 68f
            paint.strokeWidth = 12f
            canvas.drawLine(135f, y, end, y, paint)
            if (index % 2 == 0) {
                paint.strokeWidth = 9f
                canvas.drawLine(135f, y + 24f, end - 150f, y + 24f, paint)
            }
        }

        // Colored chart block on the right side.
        paint.color = Color.rgb(232, 241, 235)
        canvas.drawRoundRect(RectF(590f, 350f, 820f, 540f), 16f, 16f, paint)
        paint.strokeWidth = 5f
        paint.color = Color.rgb(70, 80, 92)
        canvas.drawLine(620f, 370f, 620f, 510f, paint)
        canvas.drawLine(620f, 510f, 800f, 510f, paint)
        paint.color = Color.rgb(232, 150, 48)
        canvas.drawRoundRect(RectF(646f, 448f, 676f, 508f), 5f, 5f, paint)
        paint.color = Color.rgb(64, 160, 110)
        canvas.drawRoundRect(RectF(696f, 408f, 726f, 508f), 5f, 5f, paint)
        paint.color = Color.rgb(70, 126, 210)
        canvas.drawRoundRect(RectF(746f, 382f, 776f, 508f), 5f, 5f, paint)

        // Highlight marks.
        paint.color = Color.argb(110, 250, 220, 80)
        canvas.drawRoundRect(RectF(130f, 268f, 390f, 286f), 8f, 8f, paint)
        paint.color = Color.argb(100, 120, 210, 170)
        canvas.drawRoundRect(RectF(130f, 470f, 320f, 488f), 8f, 8f, paint)

        canvas.restore()
        return bitmap
    }

    @Test
    fun photoEditorDark() {
        val source = samplePageBitmap()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                PhotoEditorContent(source = source, onDismiss = {}, onApply = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("photo-crop-area").fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(350)
        composeRule.waitForIdle()
        composeRule.captureScreenshot("photo_editor_dark.png")
    }

    @Test
    fun imageViewerDark() {
        val image = samplePageBitmap().asImageBitmap()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                NoteImageViewerContent(
                    state = NoteImageViewerState(alt = "عکس تخته", path = "assets/img-1.jpg", image = image),
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.captureScreenshot("image_viewer_dark.png")
    }

    @Test
    fun editorImageBlockShowcase() {
        val image = samplePageBitmap().asImageBitmap()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                    ) {
                        Text(
                            text = "آخرین ویرایش: جمعه ۴ دی ۱۴۰۵",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoteTheme.colors.muted,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "مشتق و کاربرد آن در فیزیک",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "در این جلسه دیدیم که مشتق مکان نسبت به زمان، سرعت است.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 28.sp),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(10.dp))
                        NoteImageBlockShowcase(image = image, onOpen = {})
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "ادامهٔ متن بعد از عکس: شتاب، مشتق دوم مکان نسبت به زمان است.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 28.sp),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("note-image-assets/img-1.jpg").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.captureScreenshot("editor_image_block.png")
    }

    @Composable
    private fun NoteImageBlockShowcase(image: androidx.compose.ui.graphics.ImageBitmap, onOpen: () -> Unit) {
        NoteImageBlockView(
            image = NoteImageBlock("عکس تخته", "assets/img-1.jpg"),
            tag = "note-block-1",
            loadImage = { image },
            onOpenImage = { _, _ -> onOpen() },
            onEdit = {},
        )
    }
}
