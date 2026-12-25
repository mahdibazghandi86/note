package ir.vandad.note.ui.courses

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the courses screen on the JVM with Robolectric and writes
 * screenshots/courses_dark.png, courses_light.png and courses_empty.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CoursesScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    private fun sampleCourses(): List<Course> = listOf(
        Course(
            id = "ریاضی ۱",
            name = "ریاضی ۱",
            color = CourseColor.BLUE,
            createdAt = now,
            noteCount = 4,
            lastEditedAt = now - 12 * 60_000L,
        ),
        Course(
            id = "فیزیک ۲",
            name = "فیزیک ۲",
            color = CourseColor.GREEN,
            createdAt = now,
            noteCount = 2,
            lastEditedAt = now - 26 * 3_600_000L,
        ),
        Course(
            id = "آمار و احتمال",
            name = "آمار و احتمال",
            color = CourseColor.AMBER,
            createdAt = now,
            noteCount = 1,
            lastEditedAt = now - 3 * 86_400_000L,
        ),
        Course(
            id = "برنامه‌نویسی پیشرفته",
            name = "برنامه‌نویسی پیشرفته",
            color = CourseColor.VIOLET,
            createdAt = now,
            noteCount = 0,
            lastEditedAt = null,
        ),
    )

    private fun setCourses(mode: ThemeMode, courses: List<Course>) {
        composeRule.setContent {
            NoteTheme(mode = mode) {
                CoursesScreen(
                    state = CoursesUiState(loading = false, courses = courses),
                    themeMode = mode,
                    onThemeChange = {},
                    onCreateCourse = { _, _ -> },
                    onDeleteCourse = {},
                    onOpenCourse = {},
                )
            }
        }
    }

    @Test
    fun coursesDark() {
        setCourses(ThemeMode.DARK, sampleCourses())
        composeRule.captureScreenshot("courses_dark.png")
    }

    @Test
    fun coursesLight() {
        setCourses(ThemeMode.LIGHT, sampleCourses())
        composeRule.captureScreenshot("courses_light.png")
    }

    @Test
    fun coursesEmpty() {
        setCourses(ThemeMode.DARK, emptyList())
        composeRule.captureScreenshot("courses_empty.png")
    }
}
