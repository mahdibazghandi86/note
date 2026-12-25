package ir.vandad.note.ui.search

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SearchScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_700_000_000_000L

    private val results = listOf(
        SearchResultItem(
            courseId = "ریاضی ۱",
            courseName = "ریاضی ۱",
            courseColor = CourseColor.BLUE,
            noteId = "مشتق.md",
            title = "مشتق",
            snippet = "در این جزوه می‌شود از تابع مشتق گرفت.",
            updatedAt = now,
        ),
        SearchResultItem(
            courseId = "ریاضی ۱",
            courseName = "ریاضی ۱",
            courseColor = CourseColor.BLUE,
            noteId = "انتگرال.md",
            title = "انتگرال",
            snippet = "مشتق و انتگرال دو مفهوم مرتبط‌اند.",
            updatedAt = now - 60_000L,
        ),
        SearchResultItem(
            courseId = "فیزیک ۲",
            courseName = "فیزیک ۲",
            courseColor = CourseColor.GREEN,
            noteId = "قوانین نیوتن.md",
            title = "قوانین نیوتن",
            snippet = "مشتق مکان نسبت به زمان، سرعت است.",
            updatedAt = now - 3_600_000L,
        ),
    )

    private fun setContent(
        state: SearchUiState,
        onQueryChange: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onOpenNote: (String, String) -> Unit = { _, _ -> },
        onBack: () -> Unit = {},
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                SearchScreen(
                    state = state,
                    onBack = onBack,
                    onQueryChange = onQueryChange,
                    onRetry = onRetry,
                    onOpenNote = onOpenNote,
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun blankQueryShowsSearchHint() {
        setContent(SearchUiState(loadingIndex = false))
        composeRule.onNodeWithText("همهٔ جزوه‌ها را بگرد").assertIsDisplayed()
        composeRule.onNodeWithTag("search-results").assertDoesNotExist()
    }

    @Test
    fun loadingIndexShowsPreparingMessage() {
        setContent(SearchUiState(loadingIndex = true))
        composeRule.onNodeWithText("در حال آماده‌سازی جستجو…").assertIsDisplayed()
    }

    @Test
    fun typingCallsOnQueryChange() {
        var typed = ""
        setContent(SearchUiState(loadingIndex = false), onQueryChange = { typed += it })
        composeRule.onNodeWithTag("global-search-field").performTextInput("مشتق")
        assertEquals("مشتق", typed)
    }

    @Test
    fun resultsAreGroupedByCourseAndOpenTheTappedNote() {
        var opened: Pair<String, String>? = null
        setContent(
            SearchUiState(
                query = "مشتق",
                loadingIndex = false,
                hasSearched = true,
                results = results,
            ),
            onOpenNote = { courseId, noteId -> opened = courseId to noteId },
        )
        composeRule.onNodeWithText("۳ نتیجه در ۲ درس").assertIsDisplayed()
        composeRule.onNodeWithTag("search-result-ریاضی ۱/مشتق.md").assertIsDisplayed()
        composeRule.onNodeWithText("قوانین نیوتن").assertIsDisplayed()
        composeRule.onNodeWithTag("search-result-فیزیک ۲/قوانین نیوتن.md").performClick()
        assertEquals("فیزیک ۲" to "قوانین نیوتن.md", opened)
    }

    @Test
    fun noResultsStateNamesTheQuery() {
        setContent(
            SearchUiState(
                query = "ناموجود",
                loadingIndex = false,
                hasSearched = true,
                results = emptyList(),
            ),
        )
        composeRule.onNodeWithText("چیزی پیدا نشد").assertIsDisplayed()
        composeRule.onNodeWithText("برای «ناموجود» نتیجه‌ای نبود. کلمهٔ دیگری را امتحان کن.").assertIsDisplayed()
    }

    @Test
    fun searchErrorShowsRetryAndCallsIt() {
        var retried = 0
        setContent(
            SearchUiState(query = "مشتق", loadingIndex = false, searchError = true),
            onRetry = { retried += 1 },
        )
        composeRule.onNodeWithText("جستجو انجام نشد").assertIsDisplayed()
        composeRule.onNodeWithText("تلاش دوباره").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun indexErrorShowsRetryAndCallsIt() {
        var retried = 0
        setContent(
            SearchUiState(loadingIndex = false, indexError = true),
            onRetry = { retried += 1 },
        )
        composeRule.onNodeWithText("جستجو انجام نشد").assertIsDisplayed()
        composeRule.onNodeWithText("تلاش دوباره").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun clearButtonAppearsWithQueryAndClearsIt() {
        var latest = "خیر"
        setContent(
            SearchUiState(query = "مشتق", loadingIndex = false, hasSearched = true, results = results),
            onQueryChange = { latest = it },
        )
        composeRule.onNodeWithTag("global-search-field").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("پاک کردن جستجو").performClick()
        assertTrue(latest.isEmpty())
    }
}
