package ir.vandad.note.ui.editor

import ir.vandad.note.data.vault.Frontmatter
import ir.vandad.note.data.vault.NoteMeta
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val courseId = "ریاضی ۱"
    private val noteId = "فصل ۳.md"
    private lateinit var vault: VaultStore
    private lateinit var notesDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val vaultDir = File(temp.root, "vault")
        vault = VaultStore(vaultDir)
        vault.ensureVault()
        val courseDir = File(vaultDir, "courses/$courseId")
        notesDir = File(courseDir, "notes").apply { mkdirs() }
        File(courseDir, "assets").mkdirs()
        File(courseDir, "course.json").writeText(
            """{"name":"$courseId","color":"blue","createdAt":1000}""",
            Charsets.UTF_8,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun writeNote(body: String, created: Long, updated: Long) {
        File(notesDir, noteId).writeText(
            Frontmatter.render(NoteMeta(created, updated), body),
            Charsets.UTF_8,
        )
    }

    private fun fileText(): String = File(notesDir, noteId).readText(Charsets.UTF_8)

    private fun readNote() = runBlocking { vault.readNote(courseId, noteId) }

    private fun awaitUntil(timeoutMillis: Long = 4_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Condition was not met in ${timeoutMillis} ms", condition())
    }

    @Test
    fun loadsNoteFromDisk() {
        writeNote("متن اول", created = 1_000L, updated = 2_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)

        awaitUntil { !viewModel.uiState.value.loading }
        val state = viewModel.uiState.value
        assertFalse(state.missing)
        assertEquals("فصل ۳", state.title)
        assertEquals("متن اول", state.text)
        assertEquals(1_000L, state.createdAt)
        assertEquals(2_000L, state.updatedAt)
        assertEquals(SaveState.SAVED, state.saveState)
    }

    @Test
    fun missingNoteShowsMissingState() {
        val viewModel = EditorViewModel(vault, courseId, "نیست.md", autosaveDelayMillis = 20L)

        awaitUntil { !viewModel.uiState.value.loading }
        assertTrue(viewModel.uiState.value.missing)
        assertEquals("نیست", viewModel.uiState.value.title)
    }

    @Test
    fun autosaveWritesTheBodyAfterTheDelay() {
        writeNote("متن اول", created = 1_000L, updated = 2_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)
        awaitUntil { !viewModel.uiState.value.loading }

        viewModel.onTextChange("متن جدید")
        assertEquals(SaveState.SAVING, viewModel.uiState.value.saveState)
        assertEquals("متن جدید", viewModel.uiState.value.text)

        awaitUntil { fileText().contains("متن جدید") }
        awaitUntil { viewModel.uiState.value.saveState == SaveState.SAVED }
        val saved = readNote()
        assertEquals("متن جدید", saved?.body)
        assertEquals(1_000L, saved?.createdAt)
        assertTrue((saved?.updatedAt ?: 0L) >= 2_000L)
        assertTrue(viewModel.uiState.value.updatedAt >= 2_000L)
    }

    @Test
    fun typingBackToSavedTextDoesNotSaveAgain() {
        writeNote("متن اول", created = 1_000L, updated = 2_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)
        awaitUntil { !viewModel.uiState.value.loading }

        viewModel.onTextChange("چیز دیگر")
        assertEquals(SaveState.SAVING, viewModel.uiState.value.saveState)
        viewModel.onTextChange("متن اول")
        assertEquals(SaveState.SAVED, viewModel.uiState.value.saveState)
        Thread.sleep(80)
        assertEquals(2_000L, readNote()?.updatedAt)
    }

    @Test
    fun saveOnExitWritesImmediately() {
        writeNote("متن اول", created = 1_000L, updated = 2_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 60_000L)
        awaitUntil { !viewModel.uiState.value.loading }

        viewModel.onTextChange("خروجی")
        viewModel.saveOnExit()

        awaitUntil { fileText().contains("خروجی") }
        assertEquals("خروجی", readNote()?.body)
    }

    @Test
    fun saveNowSkipsTheAutosaveDelay() {
        writeNote("متن اول", created = 1_000L, updated = 2_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 60_000L)
        awaitUntil { !viewModel.uiState.value.loading }

        viewModel.onTextChange("فوری")
        viewModel.saveNow()

        awaitUntil { fileText().contains("فوری") }
        awaitUntil { viewModel.uiState.value.saveState == SaveState.SAVED }
        assertEquals("فوری", readNote()?.body)
    }

    @Test
    fun savesPersianAndEnglishMarkdownExactly() {
        writeNote("", created = 1_000L, updated = 1_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)
        awaitUntil { !viewModel.uiState.value.loading }

        val body = "## تیتر\n\nمتن انگلیسی و فارسی: \$x^2\$\n\n- [ ] کار"
        viewModel.onTextChange(body)
        awaitUntil { fileText().contains("- [ ] کار") }
        awaitUntil { viewModel.uiState.value.saveState == SaveState.SAVED }

        assertEquals(body, readNote()?.body)
    }

    @Test
    fun saveImageJpegWritesIntoCourseAssetsAndRejectsEmptyBytes() {
        writeNote("", created = 1_000L, updated = 1_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)
        awaitUntil { !viewModel.uiState.value.loading }

        val bytes = byteArrayOf(1, 2, 3, 4)
        val path = runBlocking { viewModel.saveImageJpeg(bytes) }
        assertNotNull(path)
        assertTrue(path!!.startsWith("assets/img-"))
        assertTrue(path.endsWith(".jpg"))
        val stored = runBlocking { vault.readAsset(courseId, path) }
        assertTrue(stored!!.contentEquals(bytes))
        assertNull(runBlocking { viewModel.saveImageJpeg(ByteArray(0)) })
    }

    @Test
    fun saveVoiceWritesM4aAndLengthIntoCourseAssets() {
        writeNote("", created = 1_000L, updated = 1_000L)
        val viewModel = EditorViewModel(vault, courseId, noteId, autosaveDelayMillis = 20L)
        awaitUntil { !viewModel.uiState.value.loading }

        val bytes = byteArrayOf(5, 6, 7, 8)
        val path = runBlocking { viewModel.saveVoice(bytes, 9_500L) }
        assertNotNull(path)
        assertTrue(path!!.startsWith("assets/voice-"))
        assertTrue(path.endsWith(".m4a"))
        assertTrue(runBlocking { vault.voiceFile(courseId, path) }?.readBytes()?.contentEquals(bytes) == true)
        assertEquals(9_500L, runBlocking { vault.readVoiceDurationMs(courseId, path) })
        assertNull(runBlocking { viewModel.saveVoice(ByteArray(0), 1_000L) })

        runBlocking { viewModel.deleteVoiceAsset(path) }
        assertNull(runBlocking { vault.voiceFile(courseId, path) })
        assertNull(runBlocking { vault.readVoiceDurationMs(courseId, path) })
    }
}
