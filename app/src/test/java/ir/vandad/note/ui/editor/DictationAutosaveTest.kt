package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.data.vault.Frontmatter
import ir.vandad.note.data.vault.NoteMeta
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.dictation.DictationSession
import ir.vandad.note.dictation.SpeechUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Dictation updates go through the same 500 ms autosave as keyboard typing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class DictationAutosaveTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val courseId = "ریاضی ۱"
    private val noteId = "فصل ۳.md"
    private lateinit var vault: VaultStore
    private lateinit var noteFile: File

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val vaultDir = File(temp.root, "vault")
        vault = VaultStore(vaultDir)
        vault.ensureVault()
        val courseDir = File(vaultDir, "courses/$courseId")
        File(courseDir, "notes").mkdirs()
        File(courseDir, "assets").mkdirs()
        File(courseDir, "course.json").writeText(
            """{"name":"$courseId","color":"blue","createdAt":1000}""",
            Charsets.UTF_8,
        )
        noteFile = File(courseDir, "notes/$noteId")
        noteFile.writeText(
            Frontmatter.render(NoteMeta(createdAt = 1_000L, updatedAt = 2_000L), "متن اول"),
            Charsets.UTF_8,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun dictationUpdatesAreAutosavedAfter500ms() {
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 500L)
        awaitUntil { !viewModel.uiState.value.loading }

        val session = DictationSession(viewModel.uiState.value.text, TextRange(viewModel.uiState.value.text.length))
        var value = TextFieldValue(viewModel.uiState.value.text, TextRange(viewModel.uiState.value.text.length))
        value = session.onSpeechUpdate(SpeechUpdate("سلام"), value) ?: value
        viewModel.onTextChange(value.text)
        assertEquals(SaveState.SAVING, viewModel.uiState.value.saveState)

        value = session.onSpeechUpdate(SpeechUpdate("سلام دنیا"), value) ?: value
        viewModel.onTextChange(value.text)
        assertEquals("متن اول سلام دنیا", value.text)

        // The 500 ms autosave fires while dictation is still running.
        awaitUntil(timeoutMillis = 3_000) {
            noteFile.readText(Charsets.UTF_8).contains("متن اول سلام دنیا")
        }
        awaitUntil(timeoutMillis = 3_000) { viewModel.uiState.value.saveState == SaveState.SAVED }

        value = session.onSpeechUpdate(SpeechUpdate("سلام دنیا میشه"), value) ?: value
        viewModel.onTextChange(value.text)
        assertEquals("متن اول سلام دنیا می‌شه", value.text)
        session.finish()
        viewModel.saveNow()

        awaitUntil(timeoutMillis = 3_000) {
            noteFile.readText(Charsets.UTF_8).contains("متن اول سلام دنیا می‌شه")
        }
        assertTrue(viewModel.uiState.value.saveState == SaveState.SAVED)
    }

    private fun awaitUntil(timeoutMillis: Long = 4_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Condition was not met in ${timeoutMillis} ms", condition())
    }
}
