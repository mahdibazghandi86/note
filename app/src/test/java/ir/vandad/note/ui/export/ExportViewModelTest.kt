package ir.vandad.note.ui.export

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.export.ExportFormat
import ir.vandad.note.export.NoteExportService
import ir.vandad.note.export.fakeFormulaRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var vault: VaultStore
    private lateinit var courseId: String
    private lateinit var firstId: String
    private lateinit var secondId: String

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        context = ApplicationProvider.getApplicationContext()
        vault = VaultStore(File(temp.root, "vault")).also { it.ensureVault() }
        runBlocking {
            val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE, now = 1_000L)
            courseId = course.id
            val first = vault.createNote(courseId, "مشتق", now = 2_000L)
            val second = vault.createNote(courseId, "انتگرال", now = 3_000L)
            firstId = first.id
            secondId = second.id
            vault.writeNote(courseId, firstId, "# مشتق\n\nمتن **پررنگ**", now = 4_000L)
            vault.writeNote(courseId, secondId, "## انتگرال\n\nمتن دوم", now = 5_000L)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsNotesTogglesSelectionSelectAllChangesFormatAndExports() {
        val service = NoteExportService(context, vault, formulaRenderer = fakeFormulaRenderer())
        val viewModel = ExportViewModel(vault, service, courseId)
        awaitUntil { !viewModel.uiState.value.loading }

        var state = viewModel.uiState.value
        assertEquals("ریاضی ۱", state.courseName)
        assertEquals(2, state.notes.size)
        assertTrue(state.selectedIds.isEmpty())
        assertFalse(state.allSelected)
        assertEquals(ExportFormat.PDF, state.format)

        viewModel.toggleNote("ناموجود")
        assertTrue(viewModel.uiState.value.selectedIds.isEmpty())

        viewModel.toggleNote(firstId)
        state = viewModel.uiState.value
        assertEquals(setOf(firstId), state.selectedIds)
        assertFalse(state.allSelected)

        viewModel.toggleSelectAll()
        state = viewModel.uiState.value
        assertEquals(setOf(firstId, secondId), state.selectedIds)
        assertTrue(state.allSelected)

        viewModel.toggleSelectAll()
        assertTrue(viewModel.uiState.value.selectedIds.isEmpty())

        viewModel.toggleSelectAll()
        viewModel.toggleNote(firstId)
        assertEquals(setOf(secondId), viewModel.uiState.value.selectedIds)

        viewModel.selectFormat(ExportFormat.DOCX)
        assertEquals(ExportFormat.DOCX, viewModel.uiState.value.format)

        viewModel.export()
        awaitUntil { !viewModel.uiState.value.exporting && viewModel.uiState.value.result != null }
        val result = viewModel.uiState.value.result
        assertNotNull(result)
        assertEquals(ExportFormat.DOCX, result!!.format)
        assertEquals(1, result.noteCount)
        assertEquals(listOf("انتگرال"), result.noteTitles)
        assertEquals("ریاضی ۱ - انتگرال.docx", result.displayName)
        assertTrue(result.file.isFile)
        assertFalse(viewModel.uiState.value.exportFailed)

        val uri = Uri.parse("content://ir.vandad.note.test/save/1")
        val sink = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, sink)
        viewModel.saveTo(uri)
        awaitUntil { viewModel.uiState.value.notice != null }
        assertEquals(ExportNotice.SAVED, viewModel.uiState.value.notice)
        assertTrue(sink.toByteArray().isNotEmpty())

        viewModel.consumeNotice()
        assertNull(viewModel.uiState.value.notice)

        viewModel.dismissResult()
        assertNull(viewModel.uiState.value.result)
        assertEquals(setOf(secondId), viewModel.uiState.value.selectedIds)
    }

    @Test
    fun exportDoesNothingWithoutSelectionAndMissingCourseIsReported() {
        val service = NoteExportService(context, vault, formulaRenderer = fakeFormulaRenderer())
        val viewModel = ExportViewModel(vault, service, courseId)
        awaitUntil { !viewModel.uiState.value.loading }
        viewModel.export()
        assertNull(viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.exporting)

        val missing = ExportViewModel(vault, service, "درس-ناموجود")
        awaitUntil { !missing.uiState.value.loading }
        assertTrue(missing.uiState.value.courseMissing)
    }

    private fun awaitUntil(timeoutMillis: Long = 10_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Condition was not met in $timeoutMillis ms", condition())
    }
}
