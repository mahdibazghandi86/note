package ir.vandad.note.ui.editor

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.whisper.FakeAudioDecoder
import ir.vandad.note.whisper.FakeNotifier
import ir.vandad.note.whisper.FakeWhisperEngine
import ir.vandad.note.whisper.FakeWhisperModelState
import ir.vandad.note.whisper.WhisperJobManager
import ir.vandad.note.whisper.WhisperJobState
import ir.vandad.note.whisper.WhisperModelInfo
import ir.vandad.note.whisper.insertWhisperText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WhisperConvertUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val model = WhisperModelInfo(
        name = "ggml-small.bin",
        sizeBytes = 487L * 1024 * 1024,
        path = "/data/user/0/ir.vandad.note/files/whisper/ggml-model.bin",
    )

    private class Harness(
        val text: MutableState<String>,
        val saves: MutableList<String>,
        val manager: WhisperJobManager,
        val engine: FakeWhisperEngine,
        val decoder: FakeAudioDecoder,
        val notifier: FakeNotifier,
        val modelState: FakeWhisperModelState,
        val root: java.io.File,
    ) {
        lateinit var pickAudio: (Uri, String) -> Unit
    }

    private fun render(
        initialText: String,
        installedModel: WhisperModelInfo? = model,
        engine: FakeWhisperEngine = FakeWhisperEngine(),
        decoder: FakeAudioDecoder = FakeAudioDecoder(chunkSamples = listOf(16_000)),
    ): Harness {
        val modelState = FakeWhisperModelState(installedModel)
        val notifier = FakeNotifier()
        val root = temp.newFolder()
        val manager = WhisperJobManager(
            modelInfoProvider = { modelState.model.value },
            engineProvider = { engine },
            decoder = decoder,
            audioCopier = { _, dest ->
                dest.parentFile?.mkdirs()
                dest.writeText("audio")
            },
            workDirProvider = { root },
            notifier = notifier,
            jobDispatcher = Dispatchers.Unconfined,
        )
        val text = mutableStateOf(initialText)
        val saves = mutableListOf<String>()
        val harness = Harness(text, saves, manager, engine, decoder, notifier, modelState, root)
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = text.value,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = { text.value = it },
                    onSave = { saves += text.value },
                    whisperModelStore = modelState,
                    whisperJobManager = manager,
                    whisperAudioPicker = { onPicked -> harness.pickAudio = onPicked },
                )
            }
        }
        return harness
    }

    private fun openWhisperDialog() {
        composeRule.onNodeWithTag("editor-whisper-button").performClick()
        composeRule.waitForIdle()
    }

    private fun pickLecture(h: Harness, name: String = "lecture.mp3") {
        composeRule.onNodeWithTag("whisper-pick-audio").performScrollTo().performClick()
        composeRule.waitForIdle()
        h.pickAudio(Uri.parse("content://notes.test/audio/$name"), name)
        composeRule.waitForIdle()
    }

    @Test
    fun missingModelDisablesOnlyStartAndLeavesTheEditorWorking() {
        val h = render("متن جزوه", installedModel = null)
        openWhisperDialog()

        composeRule.onNodeWithTag("whisper-dialog").assertExists()
        composeRule.onNodeWithTag("whisper-dialog-model-status").assertTextEquals("مدل نصب‌نشده")
        composeRule.onNodeWithTag("whisper-model-missing").assertExists()
        composeRule.onNodeWithTag("whisper-start").performScrollTo().assertIsNotEnabled()

        pickLecture(h)
        composeRule.onNodeWithTag("whisper-audio-name").assertExists()
        composeRule.onNodeWithTag("whisper-start").performScrollTo().assertIsNotEnabled()
        assertEquals(0, h.engine.openCount)
        assertEquals(0, h.notifier.starts)

        composeRule.onNodeWithTag("whisper-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("whisper-dialog").assertDoesNotExist()
        assertEquals("متن جزوه", h.text.value)
    }

    @Test
    fun conversionShowsPreviewInsertsAtCaretAndSaves() {
        val h = render("متن جزوه", engine = FakeWhisperEngine().apply {
            transcript = { _, _ -> "این متن آزمایشی است." }
        })
        openWhisperDialog()
        pickLecture(h, "lecture.m4a")

        composeRule.onNodeWithTag("whisper-audio-name").assertExists()
        composeRule.onNodeWithTag("whisper-lang-en").performScrollTo().performClick()
        composeRule.onNodeWithTag("whisper-start").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whisper-result-text")
            .performScrollTo()
            .assertTextEquals("این متن آزمایشی است.")
        assertEquals(listOf("chunk-1.wav" to "en"), h.engine.transcribeCalls)
        assertEquals(1, h.notifier.starts)
        assertEquals(1, h.notifier.stops)

        composeRule.onNodeWithTag("whisper-insert").performScrollTo().performClick()
        composeRule.waitForIdle()

        val expected = insertWhisperText(
            TextFieldValue("متن جزوه", TextRange("متن جزوه".length)),
            "این متن آزمایشی است.",
        ).text
        assertEquals("متن جزوه این متن آزمایشی است.", expected)
        assertEquals(expected, h.text.value)
        assertEquals(expected, h.saves.last())
        assertEquals(WhisperJobState.Idle, h.manager.state.value)
        composeRule.onNodeWithTag("whisper-dialog").assertDoesNotExist()
        assertTrue(h.root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun progressCancelAndRetryAreAvailable() {
        val h = render("متن")
        val engine = h.engine
        val gate = CompletableDeferred<Unit>()
        engine.beforeTranscribe = { index ->
            if (index == 0) withContext(NonCancellable) { gate.await() }
        }
        openWhisperDialog()
        pickLecture(h)

        composeRule.onNodeWithTag("whisper-start").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whisper-progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("whisper-status")
            .performScrollTo()
            .assertTextEquals("در حال تبدیل بخش ۱ از ۱…")
        composeRule.onNodeWithTag("whisper-cancel").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whisper-status")
            .performScrollTo()
            .assertTextEquals("در حال لغو…")
        composeRule.onNodeWithTag("whisper-cancel").performScrollTo().assertIsNotEnabled()

        gate.complete(Unit)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whisper-cancelled")
            .performScrollTo()
            .assertTextEquals("تبدیل لغو شد.")
        assertEquals(1, engine.transcribeCalls.size)
        assertEquals(1, h.notifier.stops)
        assertEquals("متن", h.text.value)
        composeRule.onNodeWithTag("whisper-start").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("تلاش دوباره", substring = true).assertExists()
    }

    @Test
    fun closingTheDialogDoesNotCancelTheBackgroundJobAndReopeningShowsResult() {
        val h = render("متن")
        val gate = CompletableDeferred<Unit>()
        h.engine.beforeTranscribe = { index ->
            if (index == 0) gate.await()
        }
        h.engine.transcript = { _, _ -> "نتیجهٔ پس‌زمینه" }
        openWhisperDialog()
        pickLecture(h)

        composeRule.onNodeWithTag("whisper-start").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(h.manager.state.value is WhisperJobState.Working)

        composeRule.onNodeWithTag("whisper-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("whisper-dialog").assertDoesNotExist()
        assertTrue(h.manager.state.value is WhisperJobState.Working)
        assertEquals(0, h.notifier.stops)

        gate.complete(Unit)
        composeRule.waitForIdle()
        assertTrue(h.manager.state.value is WhisperJobState.Done)
        assertEquals(1, h.notifier.stops)

        openWhisperDialog()
        composeRule.onNodeWithTag("whisper-result-text")
            .performScrollTo()
            .assertTextEquals("نتیجهٔ پس‌زمینه")
        composeRule.onNodeWithTag("whisper-insert").assertExists()
        assertFalse(h.saves.isNotEmpty())
    }

    @Test
    fun failedJobShowsMessageAndCanBeClosed() {
        val h = render("متن")
        h.engine.openError = IllegalStateException("bad model")
        openWhisperDialog()
        pickLecture(h)

        composeRule.onNodeWithTag("whisper-start").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whisper-error")
            .performScrollTo()
            .assertTextEquals(WhisperJobManager.MODEL_LOAD_ERROR_MESSAGE)
        composeRule.onNodeWithTag("whisper-dismiss").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("whisper-dialog").assertDoesNotExist()
        assertEquals(WhisperJobState.Idle, h.manager.state.value)
        assertEquals("متن", h.text.value)
    }
}
