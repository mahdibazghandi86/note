package ir.vandad.note.ui.course

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the course notes screen and writes screenshots/course.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CourseScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    @Test
    fun courseWithNotes() {
        val notes = listOf(
            NoteSummary(
                id = "فصل ۳ - مشتق.md",
                title = "فصل ۳ - مشتق",
                createdAt = now,
                updatedAt = now - 15 * 60_000L,
                snippet = "قاعدهٔ زنجیره‌ای: مشتق تابع مرکب برابر است با مشتق بیرونی ضرب در مشتق درونی.",
            ),
            NoteSummary(
                id = "فصل ۲ - حد و پیوستگی.md",
                title = "فصل ۲ - حد و پیوستگی",
                createdAt = now,
                updatedAt = now - 2 * 3_600_000L,
                snippet = "حد یک‌طرفه و پیوستگی؛ تمرین‌های ۱ تا ۱۲.",
            ),
            NoteSummary(
                id = "تمرین‌های سری ۴.md",
                title = "تمرین‌های سری ۴",
                createdAt = now,
                updatedAt = now - 26 * 3_600_000L,
            ),
            NoteSummary(
                id = "یادداشت کلاس ۱۲ آذر.md",
                title = "یادداشت کلاس ۱۲ آذر",
                createdAt = now,
                updatedAt = now - 5 * 86_400_000L,
                snippet = "استاد گفت این بخش در امتحان می‌آید.",
            ),
        )
        val state = CourseUiState(
            loading = false,
            course = Course(
                id = "ریاضی ۱",
                name = "ریاضی ۱",
                color = CourseColor.BLUE,
                createdAt = now,
                noteCount = notes.size,
                lastEditedAt = notes.maxOf { it.updatedAt },
            ),
            notes = notes,
        )
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                CourseScreen(
                    state = state,
                    onBack = {},
                    onCreateNote = { _, _ -> },
                    onDeleteNote = {},
                    onDeleteCourse = {},
                    onOpenNote = {},
                )
            }
        }
        composeRule.captureScreenshot("course.png")
    }
}
