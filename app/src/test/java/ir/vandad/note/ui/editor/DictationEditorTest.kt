package ir.vandad.note.ui.editor

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.dictation.DictationLanguage
import ir.vandad.note.dictation.FakeAudioInput
import ir.vandad.note.dictation.FakeSpeechEngine
import ir.vandad.note.dictation.SpeechUpdate
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DictationEditorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class Harness(
        val text: MutableState<String>,
        val saves: MutableList<String>,
        val engine: FakeSpeechEngine,
        val audio: FakeAudioInput,
    )

    private fun grantRecordAudio() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Shadows.shadowOf(composeRule.activity).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    private fun render(
        initialText: String,
        engine: FakeSpeechEngine = FakeSpeechEngine(),
        audio: FakeAudioInput = FakeAudioInput(),
        language: DictationLanguage = DictationLanguage.AUTO,
    ): Harness {
        val text = mutableStateOf(initialText)
        val saves = mutableListOf<String>()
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
                    dictationEngineFactory = { engine },
                    dictationAudioFactory = { audio },
                    initialDictationLanguage = language,
                    dictationWorkerDispatcher = Dispatchers.Unconfined,
                    dictationCallbackDispatcher = Dispatchers.Unconfined,
                )
            }
        }
        return Harness(text, saves, engine, audio)
    }

    private fun emit(h: Harness, raw: String, endpoint: Boolean = false) {
        h.engine.session.response = { SpeechUpdate(raw, endpoint) }
        h.audio.emit()
        composeRule.waitForIdle()
    }

    @Test
    fun buttonIsPinnedBesideToolbarAndStartsOfflineDictation() {
        grantRecordAudio()
        val h = render("")
        h.engine.session.finishUpdate = null
        composeRule.onNodeWithTag("fmt-dictate").assertExists()
        composeRule.onNodeWithTag("fmt-image").assertExists()
        composeRule.onNodeWithTag("fmt-voice").assertExists()
        composeRule.onNodeWithTag("dictation-panel").assertDoesNotExist()

        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        assertTrue(h.audio.started)
        assertEquals(1, h.engine.openCount)
        composeRule.onNodeWithTag("dictation-panel").assertExists()
        composeRule.onNodeWithTag("dictation-status").assertTextEquals("در حال شنیدن…")
        composeRule.onNodeWithTag("dictation-partial").assertTextContains("می‌توانی", substring = true)
    }

    @Test
    fun typesLiveAtCaretAndKeyboardPunctuationSpaceEnterContinueWithoutRepeats() {
        grantRecordAudio()
        val engine = FakeSpeechEngine()
        val audio = FakeAudioInput()
        engine.session.finishUpdate = SpeechUpdate("سلام دنیا خوبی ادامه خط بعد پایان", isEndpoint = true)
        val h = render("شروع: ", engine, audio)

        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()

        emit(h, "سلام")
        assertEquals("شروع: سلام", h.text.value)
        composeRule.onNodeWithTag("dictation-partial").assertTextEquals("سلام")

        emit(h, "سلام دنیا")
        assertEquals("شروع: سلام دنیا", h.text.value)
        composeRule.onNodeWithTag("editor-active-block")
            .assertTextContains("شروع: سلام دنیا", substring = true)

        // The user types a Persian comma while dictation stays active.
        composeRule.onNodeWithTag("editor-active-block").performTextInput("،")
        composeRule.waitForIdle()
        assertEquals("شروع: سلام دنیا،", h.text.value)
        emit(h, "سلام دنیا خوبی")
        assertEquals("شروع: سلام دنیا، خوبی", h.text.value)

        // Space from the keyboard.
        composeRule.onNodeWithTag("editor-active-block").performTextInput(" ")
        composeRule.waitForIdle()
        assertEquals("شروع: سلام دنیا، خوبی ", h.text.value)
        emit(h, "سلام دنیا خوبی ادامه")
        assertEquals("شروع: سلام دنیا، خوبی ادامه", h.text.value)

        // Enter from the keyboard.
        composeRule.onNodeWithTag("editor-active-block").performTextInput("\n")
        composeRule.waitForIdle()
        assertEquals("شروع: سلام دنیا، خوبی ادامه\n", h.text.value)
        emit(h, "سلام دنیا خوبی ادامه خط بعد")
        assertEquals("شروع: سلام دنیا، خوبی ادامه\nخط بعد", h.text.value)

        assertEquals(1, Regex("سلام").findAll(h.text.value).count())
        assertEquals(1, Regex("خوبی").findAll(h.text.value).count())

        // Ending flushes the final words, saves, releases the microphone and hides the panel.
        composeRule.onNodeWithTag("dictation-stop").performClick()
        composeRule.waitForIdle()

        assertEquals("شروع: سلام دنیا، خوبی ادامه\nخط بعد پایان", h.text.value)
        assertTrue(audio.stopped)
        assertTrue(audio.released)
        assertTrue(engine.session.closed)
        assertEquals(h.text.value, h.saves.last())
        composeRule.onNodeWithTag("dictation-panel").assertDoesNotExist()
        composeRule.onNodeWithTag("dictation-status").assertDoesNotExist()
    }

    @Test
    fun manualEditInTheMiddleDoesNotRewriteOrRepeatEarlierWords() {
        grantRecordAudio()
        val h = render("")
        h.engine.session.finishUpdate = null
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        emit(h, "سلام دنیا")
        assertEquals("سلام دنیا", h.text.value)

        // The user shortens the last word by hand while dictation is still running.
        composeRule.onNodeWithTag("editor-active-block").performTextReplacement("سلام دنی")
        composeRule.waitForIdle()
        assertEquals("سلام دنی", h.text.value)

        emit(h, "سلام دنیا خوبی")
        assertEquals("سلام دنی خوبی", h.text.value)
        assertFalse(h.text.value.contains("دنیا"))
        assertEquals(1, Regex("سلام").findAll(h.text.value).count())
    }

    @Test
    fun livePersianSpellFixAndManualLanguageChips() {
        grantRecordAudio()
        val h = render("")
        h.engine.session.finishUpdate = null
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        emit(h, "میشود")
        assertEquals("می‌شود", h.text.value)
        composeRule.onNodeWithTag("dictation-detected-row").assertTextEquals("شناسایی: فارسی")

        // Force English: the old Persian word stays frozen and English is not corrected.
        composeRule.onNodeWithTag("dictation-lang-en").performClick()
        composeRule.waitForIdle()
        emit(h, "میشود hello")
        assertEquals("می‌شود hello", h.text.value)

        // Back to Persian: only the new word gets the local Persian spelling fix.
        composeRule.onNodeWithTag("dictation-lang-fa").performClick()
        composeRule.waitForIdle()
        emit(h, "میشود hello میشه")
        assertEquals("می‌شود hello می‌شه", h.text.value)
        composeRule.onNodeWithTag("dictation-detected-row").assertTextEquals("شناسایی: فارسی")

        // Auto is still selectable at any time without changing the text already written.
        composeRule.onNodeWithTag("dictation-lang-auto").performClick()
        composeRule.waitForIdle()
        assertEquals("می‌شود hello می‌شه", h.text.value)
    }

    @Test
    fun englishManualModeKeepsEnglishWordsAndAutoDetectsEnglish() {
        grantRecordAudio()
        val h = render("", language = DictationLanguage.ENGLISH)
        h.engine.session.finishUpdate = null
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        emit(h, "The derivative of x squared is 2x")
        assertEquals("The derivative of x squared is 2x", h.text.value)
        composeRule.onNodeWithTag("dictation-detected-row").assertTextEquals("شناسایی: English")
        composeRule.onNodeWithTag("dictation-lang-en").assertExists()
    }

    @Test
    fun modelFailureShowsErrorAndCloseButtonDismissesPanel() {
        grantRecordAudio()
        val engine = FakeSpeechEngine().apply { failOnOpen = IllegalStateException("model missing") }
        val audio = FakeAudioInput()
        val h = render("", engine = engine, audio = audio)
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dictation-status").assertTextEquals("تبدیل صدا ممکن نشد")
        composeRule.onNodeWithTag("dictation-stop").assertTextContains("بستن")
        assertTrue(audio.released)
        assertFalse(h.text.value.isNotEmpty())

        composeRule.onNodeWithTag("dictation-stop").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictation-panel").assertDoesNotExist()

        // A second tap retries cleanly after the error.
        engine.failOnOpen = null
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dictation-status").assertTextEquals("در حال شنیدن…")
        composeRule.onNodeWithTag("dictation-stop").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun withoutPermissionDictationDoesNotStart() {
        val h = render("")
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()

        assertFalse(h.audio.started)
        assertEquals(0, h.engine.openCount)
        composeRule.onNodeWithTag("dictation-panel").assertDoesNotExist()
    }
}
