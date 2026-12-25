package ir.vandad.note.data.search

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultNoteEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FtsSearchStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var dbFile: File
    private lateinit var store: FtsSearchStore

    private val notes = listOf(
        VaultNoteEntry(
            courseId = "ریاضی ۱",
            courseName = "ریاضی ۱",
            courseColor = CourseColor.BLUE,
            noteId = "مشتق.md",
            title = "مشتق",
            body = "در این جزوه می‌شود از تابع مشتق گرفت. derivative rules are here.",
            updatedAt = 2_000L,
        ),
        VaultNoteEntry(
            courseId = "فیزیک ۲",
            courseName = "فیزیک ۲",
            courseColor = CourseColor.GREEN,
            noteId = "قوانین نیوتن.md",
            title = "قوانین نیوتن",
            body = "نیرو برابر جرم ضرب در شتاب است. Force equals mass times acceleration.",
            updatedAt = 1_000L,
        ),
    )

    @Before
    fun setUp() {
        dbFile = File(temp.root, "index/notes.db")
        store = FtsSearchStore(BundledSQLiteDriver(), dbFile)
    }

    @Test
    fun findsTheSameNoteWithArabicYehHalfSpaceAndWithSpace() = runBlocking {
        store.rebuild(notes)

        val arabicYehHalfSpace = "\u0645\u064A\u200C\u0634\u0648\u062F"
        val persianSpace = "\u0645\u06CC \u0634\u0648\u062F"
        val persianHalfSpace = "\u0645\u06CC\u200C\u0634\u0648\u062F"

        for (query in listOf(arabicYehHalfSpace, persianSpace, persianHalfSpace)) {
            val hits = store.search(query)
            assertEquals("Query: $query", listOf("مشتق.md"), hits.map { it.noteId })
        }
    }

    @Test
    fun searchIsCaseInsensitiveForEnglish() = runBlocking {
        store.rebuild(notes)
        val hits = store.search("DERIVATIVE")
        assertEquals(listOf("مشتق.md"), hits.map { it.noteId })
        assertEquals("ریاضی ۱", hits.single().courseName)
        assertEquals(CourseColor.BLUE, hits.single().courseColor)
    }

    @Test
    fun titleMatchRanksBeforeBodyOnlyMatch() = runBlocking {
        store.rebuild(
            notes + VaultNoteEntry(
                courseId = "فیزیک ۲",
                courseName = "فیزیک ۲",
                courseColor = CourseColor.GREEN,
                noteId = "تمرین.md",
                title = "تمرین‌ها",
                body = "این تمرین درباره مشتق و انتگرال است.",
                updatedAt = 3_000L,
            ),
        )
        val hits = store.search("مشتق")
        assertEquals(2, hits.size)
        assertEquals("مشتق.md", hits.first().noteId)
    }

    @Test
    fun queryRequiresAllWords() = runBlocking {
        store.rebuild(notes)
        assertTrue(store.search("مشتق فیزیک").isEmpty())
        assertEquals(listOf("مشتق.md"), store.search("مشتق تابع").map { it.noteId })
    }

    @Test
    fun rebuildRemovesDeletedNotesAndIndexPersistsOnDisk() = runBlocking {
        store.rebuild(notes)
        store.rebuild(notes.drop(1))
        assertTrue(store.search("مشتق").isEmpty())
        assertEquals(listOf("قوانین نیوتن.md"), store.search("نیوتن").map { it.noteId })

        val reopened = FtsSearchStore(BundledSQLiteDriver(), dbFile)
        assertEquals(listOf("قوانین نیوتن.md"), reopened.search("نیرو").map { it.noteId })
    }

    @Test
    fun blankQueryReturnsNoResults() = runBlocking {
        store.rebuild(notes)
        assertTrue(store.search("").isEmpty())
        assertTrue(store.search("   ").isEmpty())
        assertTrue(store.search("...").isEmpty())
    }

    @Test
    fun ftsQueryQuotesAndRequiresEveryToken() {
        assertEquals("\"می\"* AND \"شود\"*", buildFtsQuery(listOf("می", "شود")))
    }
}
