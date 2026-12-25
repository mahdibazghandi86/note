package ir.vandad.note.ui.editor

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.voice.FakeVoicePlayback
import ir.vandad.note.ui.voice.FakeVoiceRecorderEngine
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class VoiceEditorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val path = "assets/voice-1735.m4a"
    private val markdown = "جملهٔ اول.\n\n![[$path|ویس کلاس]]\n\nجملهٔ دوم."

    private fun tempVoice(): File =
        File.createTempFile("voice-editor-", ".m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }

    private fun renderEditor(
        text: MutableState<String>,
        loadVoice: suspend (String) -> NoteVoiceData? = { NoteVoiceData(tempVoice(), 12_000L) },
        onSaveVoice: suspend (ByteArray, Long) -> String? = { _, _ -> "assets/voice-new.m4a" },
        onDeleteVoiceAsset: suspend (String) -> Unit = {},
        recorder: FakeVoiceRecorderEngine = FakeVoiceRecorderEngine(),
        playback: FakeVoicePlayback = FakeVoicePlayback(12_000L),
    ) {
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
                    onSave = {},
                    loadVoice = loadVoice,
                    onSaveVoice = onSaveVoice,
                    onDeleteVoiceAsset = onDeleteVoiceAsset,
                    voiceRecorderFactory = { recorder },
                    voicePlaybackFactory = { playback },
                )
            }
        }
    }

    @Test
    fun obsidianEditorRendersVoiceBlockAndRawMarkdownWhenFocused() {
        val value = mutableStateOf(TextFieldValue(markdown, TextRange(0)))
        val request = mutableStateOf<EditorFocusRequest?>(null)
        var token = 0
        val voiceFile = tempVoice()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ObsidianEditor(
                        value = value.value,
                        onValueChange = { value.value = it },
                        focusRequest = request.value,
                        loadVoice = { NoteVoiceData(voiceFile, 12_000L) },
                        voicePlaybackFactory = { FakeVoicePlayback(12_000L) },
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-$path")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-voice-$path").assertExists()
        composeRule.onNodeWithTag("note-block-1-title").assertTextContains("ویس کلاس")
        composeRule.onNodeWithTag("note-block-1-duration").assertTextContains("۰:۱۲")
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        assertEquals("Rendering must not change the markdown source", markdown, value.value.text)

        val voiceBlock = splitMarkdownBlocks(markdown)[1]
        composeRule.runOnIdle {
            token += 1
            request.value = EditorFocusRequest(voiceBlock.start, token)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block")
            .assertTextContains("![[$path|ویس کلاس]]", substring = true)
        composeRule.onNodeWithTag("note-voice-$path").assertDoesNotExist()
        assertEquals(markdown, value.value.text)

        composeRule.onNodeWithTag("editor-live-root").performTouchInput {
            click(Offset(12f, height - 8f))
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-$path")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-voice-$path").assertExists()
        assertEquals(markdown, value.value.text)
    }

    @Test
    fun renameUpdatesOnlyTheMarkerLabel() {
        val text = mutableStateOf(markdown)
        renderEditor(text)
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-$path")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-block-1-rename").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note-block-1-rename-field").assertExists()
        composeRule.onNodeWithTag("note-block-1-rename-field").performTextReplacement("نام تازه")
        composeRule.onNodeWithTag("note-block-1-rename-save").performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            text.value == "جملهٔ اول.\n\n![[$path|نام تازه]]\n\nجملهٔ دوم."
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note-block-1-title").assertTextContains("نام تازه")
    }

    @Test
    fun deleteAsksForConfirmationThenRemovesMarkerAndAsset() {
        val text = mutableStateOf(markdown)
        val deleted = mutableListOf<String>()
        renderEditor(text, onDeleteVoiceAsset = { deleted += it })
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-$path")).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("note-block-1-delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-dialog").assertExists()
        composeRule.onNodeWithTag("voice-delete-cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(markdown, text.value)
        assertTrue(deleted.isEmpty())

        composeRule.onNodeWithTag("note-block-1-delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-confirm").performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            text.value == "جملهٔ اول.\n\nجملهٔ دوم."
        }
        composeRule.waitUntil(timeoutMillis = 4_000) { deleted.contains(path) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note-voice-$path").assertDoesNotExist()
    }

    @Test
    fun replaceRecordsNewVoiceKeepsLabelAndDeletesOldAsset() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Shadows.shadowOf(composeRule.activity).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val text = mutableStateOf(markdown)
        val saved = mutableListOf<Pair<ByteArray, Long>>()
        val deleted = mutableListOf<String>()
        val recorder = FakeVoiceRecorderEngine(byteArrayOf(5, 6, 7, 8))
        renderEditor(
            text = text,
            onSaveVoice = { bytes, duration ->
                saved += bytes to duration
                "assets/voice-new.m4a"
            },
            onDeleteVoiceAsset = { deleted += it },
            recorder = recorder,
        )
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-$path")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-block-1-replace").performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("voice-stop")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("جایگزینی ویس").assertExists()
        composeRule.onNodeWithTag("voice-stop").performClick()

        composeRule.waitUntil(timeoutMillis = 4_000) {
            text.value == "جملهٔ اول.\n\n![[assets/voice-new.m4a|ویس کلاس]]\n\nجملهٔ دوم."
        }
        composeRule.waitUntil(timeoutMillis = 4_000) { deleted.contains(path) }
        assertEquals(1, saved.size)
        assertTrue(saved[0].first.contentEquals(byteArrayOf(5, 6, 7, 8)))
        assertTrue(saved[0].second >= 1_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-record-dialog").assertDoesNotExist()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("note-voice-assets/voice-new.m4a"))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun toolbarVoiceButtonShowsPermissionGateWithoutStartingRecorder() {
        val recorder = FakeVoiceRecorderEngine()
        renderEditor(mutableStateOf(""), recorder = recorder)
        composeRule.onNodeWithTag("fmt-voice").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("voice-record-dialog")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("اجازه دادن").assertExists()
        assertEquals("Recorder must not start before the permission is granted", 0, recorder.startCount)
        assertFalse(recorder.stopCount > 0)
    }

    @Test
    fun recordingSavesVoiceAndInsertsMarkerAtCursor() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Shadows.shadowOf(composeRule.activity).grantPermissions(Manifest.permission.RECORD_AUDIO)

        val recorder = FakeVoiceRecorderEngine(byteArrayOf(1, 2, 3, 4))
        val saved = mutableListOf<Pair<ByteArray, Long>>()
        val text = mutableStateOf("")
        renderEditor(
            text = text,
            onSaveVoice = { bytes, duration ->
                saved += bytes to duration
                "assets/voice-1.m4a"
            },
            recorder = recorder,
        )
        composeRule.onNodeWithTag("fmt-voice").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("voice-stop")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, recorder.startCount)
        composeRule.onNodeWithTag("voice-stop").performClick()

        composeRule.waitUntil(timeoutMillis = 4_000) {
            text.value.contains("![[assets/voice-1.m4a]]")
        }
        assertEquals("![[assets/voice-1.m4a]]", text.value)
        assertEquals(1, saved.size)
        assertTrue(saved[0].first.contentEquals(byteArrayOf(1, 2, 3, 4)))
        assertTrue(saved[0].second >= 1_000L)
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("voice-record-dialog")).fetchSemanticsNodes().isEmpty()
        }
    }
}
