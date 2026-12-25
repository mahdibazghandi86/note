package ir.vandad.note.ui.search

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ir.vandad.note.data.search.FtsSearchStore
import ir.vandad.note.data.search.NoteSearchHit
import ir.vandad.note.data.search.NoteSearchIndex
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultNoteEntry
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var vault: VaultStore
    private lateinit var searchIndex: FtsSearchStore

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        vault = VaultStore(File(temp.root, "vault"))
        runBlockingSetup()
        searchIndex = FtsSearchStore(BundledSQLiteDriver(), File(temp.root, "index/notes.db"))
    }

    private fun runBlockingSetup() {
        kotlinx.coroutines.runBlocking { vault.ensureVault() }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun awaitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Condition was not met in $timeoutMillis ms", condition())
    }

    private fun seedNotes(): String {
        return kotlinx.coroutines.runBlocking {
            val math = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
            val physics = vault.createCourse("فیزیک ۲", CourseColor.GREEN)
            val derivative = vault.createNote(math.id, "مشتق")
            vault.writeNote(
                math.id,
                derivative.id,
                "در این جزوه می‌شود از تابع مشتق گرفت. derivative rules are here.",
            )
            val newton = vault.createNote(physics.id, "قوانین نیوتن")
            vault.writeNote(physics.id, newton.id, "نیرو برابر جرم ضرب در شتاب است.")
            math.id
        }
    }

    private fun readyViewModel(index: NoteSearchIndex = searchIndex, debounce: Long = 10L): SearchViewModel {
        val viewModel = SearchViewModel(vault, index, debounceMillis = debounce)
        awaitUntil { !viewModel.uiState.value.loadingIndex }
        return viewModel
    }

    @Test
    fun blankQueryShowsNoResultsAndNoSearchYet() {
        seedNotes()
        val viewModel = readyViewModel()
        val state = viewModel.uiState.value
        assertEquals("", state.query)
        assertFalse(state.loadingIndex)
        assertFalse(state.hasSearched)
        assertTrue(state.results.isEmpty())
    }

    @Test
    fun typingFindsNotesAcrossCoursesWithCourseInfoAndSnippet() {
        seedNotes()
        val viewModel = readyViewModel()
        viewModel.onQueryChange("مي‌شود")
        awaitUntil { viewModel.uiState.value.hasSearched && !viewModel.uiState.value.searching }

        val state = viewModel.uiState.value
        assertEquals(1, state.results.size)
        val result = state.results.single()
        assertEquals("ریاضی ۱", result.courseName)
        assertEquals("مشتق", result.title)
        assertEquals("مشتق.md", result.noteId)
        assertEquals(CourseColor.BLUE, result.courseColor)
        assertTrue(result.snippet.contains("می‌شود"))
    }

    @Test
    fun findingInTwoCoursesKeepsBothGroups() {
        seedNotes()
        val viewModel = readyViewModel()
        viewModel.onQueryChange("در")
        awaitUntil { viewModel.uiState.value.hasSearched && !viewModel.uiState.value.searching }
        val state = viewModel.uiState.value
        assertEquals(2, state.results.size)
        assertEquals(setOf("ریاضی ۱", "فیزیک ۲"), state.results.map { it.courseName }.toSet())
    }

    @Test
    fun unknownWordGivesEmptyResultAndHasSearched() {
        seedNotes()
        val viewModel = readyViewModel()
        viewModel.onQueryChange("ناموجود")
        awaitUntil { viewModel.uiState.value.hasSearched && !viewModel.uiState.value.searching }
        val state = viewModel.uiState.value
        assertTrue(state.results.isEmpty())
        assertFalse(state.searchError)
    }

    @Test
    fun clearingQueryClearsResults() {
        seedNotes()
        val viewModel = readyViewModel()
        viewModel.onQueryChange("مشتق")
        awaitUntil { viewModel.uiState.value.results.isNotEmpty() }
        viewModel.onQueryChange("   ")
        val state = viewModel.uiState.value
        assertTrue(state.results.isEmpty())
        assertFalse(state.hasSearched)
        assertFalse(state.searching)
    }

    @Test
    fun indexFailureShowsErrorAndRetryRebuildsIndex() {
        seedNotes()
        var failRebuild = true
        val flaky = object : NoteSearchIndex {
            override suspend fun rebuild(notes: List<VaultNoteEntry>) {
                if (failRebuild) throw IOException("disk full")
                searchIndex.rebuild(notes)
            }

            override suspend fun search(query: String): List<NoteSearchHit> {
                if (failRebuild) throw IOException("disk full")
                return searchIndex.search(query)
            }
        }
        val viewModel = SearchViewModel(vault, flaky, debounceMillis = 10L)
        awaitUntil { !viewModel.uiState.value.loadingIndex }
        assertTrue(viewModel.uiState.value.indexError)

        failRebuild = false
        viewModel.retry()
        awaitUntil { !viewModel.uiState.value.loadingIndex && !viewModel.uiState.value.indexError }
        viewModel.onQueryChange("نیوتن")
        awaitUntil { viewModel.uiState.value.results.isNotEmpty() }
        assertEquals("قوانین نیوتن", viewModel.uiState.value.results.single().title)
    }

    @Test
    fun searchFailureShowsErrorAndRetryRunsTheSameQuery() {
        seedNotes()
        var failSearch = true
        val flaky = object : NoteSearchIndex {
            override suspend fun rebuild(notes: List<VaultNoteEntry>) {
                searchIndex.rebuild(notes)
            }

            override suspend fun search(query: String): List<NoteSearchHit> {
                if (failSearch) throw IOException("corrupt index")
                return searchIndex.search(query)
            }
        }
        val viewModel = SearchViewModel(vault, flaky, debounceMillis = 10L)
        awaitUntil { !viewModel.uiState.value.loadingIndex }
        viewModel.onQueryChange("مشتق")
        awaitUntil { viewModel.uiState.value.searchError }
        assertTrue(viewModel.uiState.value.results.isEmpty())

        failSearch = false
        viewModel.retry()
        awaitUntil { viewModel.uiState.value.results.isNotEmpty() }
        assertFalse(viewModel.uiState.value.searchError)
        assertEquals("مشتق", viewModel.uiState.value.results.single().title)
    }

    @Test
    fun rebuildIndexPicksUpNewNotes() {
        seedNotes()
        val viewModel = readyViewModel(debounce = 10L)
        kotlinx.coroutines.runBlocking {
            val courses = vault.listCourses()
            val physics = courses.first { it.name == "فیزیک ۲" }
            val extra = vault.createNote(physics.id, "انرژی")
            vault.writeNote(physics.id, extra.id, "انرژی جنبشی و پتانسیل")
        }
        viewModel.rebuildIndex()
        awaitUntil { !viewModel.uiState.value.loadingIndex }
        viewModel.onQueryChange("جنبشی")
        awaitUntil { viewModel.uiState.value.results.isNotEmpty() }
        assertEquals("انرژی", viewModel.uiState.value.results.single().title)
    }
}
