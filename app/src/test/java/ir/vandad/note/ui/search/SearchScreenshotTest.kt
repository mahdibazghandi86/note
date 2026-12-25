package ir.vandad.note.ui.search

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Writes screenshots/search_results_dark.png, search_results_light.png and search_hint_dark.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SearchScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    private val results = listOf(
        SearchResultItem(
            courseId = "ریاضی ۱",
            courseName = "ریاضی ۱",
            courseColor = CourseColor.BLUE,
            noteId = "مشتق.md",
            title = "مشتق و قاعدهٔ زنجیره‌ای",
            snippet = "مشتق تابع f(x) در نقطهٔ x برابر است با حد آهنگ تغییر. قاعدهٔ زنجیره‌ای برای توابع مرکب استفاده می‌شود.",
            updatedAt = now - 12 * 60_000L,
        ),
        SearchResultItem(
            courseId = "ریاضی ۱",
            courseName = "ریاضی ۱",
            courseColor = CourseColor.BLUE,
            noteId = "انتگرال.md",
            title = "انتگرال و قضیهٔ اساسی",
            snippet = "مشتق و انتگرال دو مفهوم وارون یکدیگرند. انتگرال معین مساحت زیر نمودار را می‌دهد.",
            updatedAt = now - 26 * 3_600_000L,
        ),
        SearchResultItem(
            courseId = "فیزیک ۲",
            courseName = "فیزیک ۲",
            courseColor = CourseColor.GREEN,
            noteId = "قوانین نیوتن.md",
            title = "قوانین نیوتن و مشتق مکان",
            snippet = "مشتق مکان نسبت به زمان، سرعت است و مشتق سرعت، شتاب. قانون دوم نیوتن نیرو را با شتاب مرتبط می‌کند.",
            updatedAt = now - 2 * 86_400_000L,
        ),
    )

    private fun setContent(mode: ThemeMode, state: SearchUiState) {
        composeRule.setContent {
            NoteTheme(mode = mode) {
                SearchScreen(
                    state = state,
                    onBack = {},
                    onQueryChange = {},
                    onRetry = {},
                    onOpenNote = { _, _ -> },
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun resultsDark() {
        setContent(
            ThemeMode.DARK,
            SearchUiState(query = "مشتق", loadingIndex = false, hasSearched = true, results = results),
        )
        composeRule.captureScreenshot("search_results_dark.png")
    }

    @Test
    fun resultsLight() {
        setContent(
            ThemeMode.LIGHT,
            SearchUiState(query = "مشتق", loadingIndex = false, hasSearched = true, results = results),
        )
        composeRule.captureScreenshot("search_results_light.png")
    }

    @Test
    fun searchHint() {
        setContent(ThemeMode.DARK, SearchUiState(loadingIndex = false))
        composeRule.captureScreenshot("search_hint_dark.png")
    }
}
