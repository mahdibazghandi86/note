package ir.vandad.note.ui.voice

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.editor.NoteVoiceBlock
import ir.vandad.note.ui.editor.NoteVoiceBlockView
import ir.vandad.note.ui.editor.NoteVoiceData
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class VoiceBlockViewTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val path = "assets/voice-1735.m4a"
    private val tag = "vtest"

    private fun tempVoice(): File =
        File.createTempFile("voice-unit-", ".m4a").apply {
            writeBytes(byteArrayOf(9, 8, 7))
            deleteOnExit()
        }

    private fun show(
        voice: NoteVoiceBlock = NoteVoiceBlock(path, "توضیح استاد"),
        data: NoteVoiceData? = NoteVoiceData(tempVoice(), 12_000L),
        playback: FakeVoicePlayback = FakeVoicePlayback(12_000L),
        onEdit: () -> Unit = {},
        onRename: (String) -> Unit = {},
        onReplace: () -> Unit = {},
        onDelete: () -> Unit = {},
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    NoteVoiceBlockView(
                        voice = voice,
                        tag = tag,
                        loadVoice = { data },
                        playbackFactory = { playback },
                        onEdit = onEdit,
                        onRename = onRename,
                        onReplace = onReplace,
                        onDelete = onDelete,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("$tag-play")).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodes(hasTestTag("$tag-missing")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun showsLabelTimesProgressAndTogglesPlayPauseAndEnd() {
        val playback = FakeVoicePlayback(12_000L)
        show(playback = playback)
        composeRule.onNodeWithTag("$tag-title").assertTextContains("توضیح استاد")
        composeRule.onNodeWithTag("$tag-position").assertTextContains("۰:۰۰")
        composeRule.onNodeWithTag("$tag-duration").assertTextContains("۰:۱۲")
        composeRule.onNodeWithTag("$tag-progress").assertExists()
        composeRule.onNodeWithContentDescription("پخش ویس").assertExists()
        assertNotNull(playback.sourceFile)

        composeRule.onNodeWithTag("$tag-play").performClick()
        composeRule.waitForIdle()
        assertTrue(playback.playing)
        composeRule.onNodeWithContentDescription("توقف پخش ویس").assertExists()

        composeRule.onNodeWithTag("$tag-play").performClick()
        composeRule.waitForIdle()
        assertFalse(playback.playing)
        composeRule.onNodeWithContentDescription("پخش ویس").assertExists()

        composeRule.onNodeWithTag("$tag-play").performClick()
        composeRule.waitForIdle()
        assertTrue(playback.playing)
        playback.advanceTo(12_000L)
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("$tag-position")).fetchSemanticsNodes().isNotEmpty() &&
                nodeText("$tag-position") == "۰:۱۲"
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("پخش ویس").assertExists()

        // After the end, pressing play restarts from zero.
        composeRule.onNodeWithTag("$tag-play").performClick()
        composeRule.waitForIdle()
        assertEquals(0L, playback.position)
        assertTrue(playback.playing)
        composeRule.onNodeWithTag("$tag-position").assertTextContains("۰:۰۰")
    }

    @Test
    fun blankLabelFallsBackToDefaultTitle() {
        show(voice = NoteVoiceBlock(path, ""))
        composeRule.onNodeWithTag("$tag-title").assertTextContains("ویس")
    }

    @Test
    fun renameDialogEditsOnlyTheLabel() {
        var renamed: String? = null
        show(onRename = { renamed = it })
        composeRule.onNodeWithTag("$tag-rename").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("$tag-rename-field").assertExists()
        composeRule.onNodeWithTag("$tag-rename-field").assertTextContains("توضیح استاد")
        composeRule.onNodeWithTag("$tag-rename-field").performTextReplacement("[جلسهٔ] دوم")
        composeRule.onNodeWithTag("$tag-rename-save").performClick()
        composeRule.waitForIdle()
        assertEquals("جلسهٔ دوم", renamed)
        composeRule.onNodeWithTag("$tag-rename-field").assertDoesNotExist()
    }

    @Test
    fun cancelRenameLeavesLabelUntouched() {
        var renamed: String? = null
        show(onRename = { renamed = it })
        composeRule.onNodeWithTag("$tag-rename").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("$tag-rename-field").assertExists()
        composeRule.onNodeWithTag("$tag-rename-cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(null, renamed)
        composeRule.onNodeWithTag("$tag-rename-field").assertDoesNotExist()
    }

    @Test
    fun deleteNeedsConfirmationBeforeCallingBack() {
        var deleted = 0
        show(onDelete = { deleted += 1 })
        composeRule.onNodeWithTag("$tag-delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-dialog").assertExists()
        assertEquals(0, deleted)

        composeRule.onNodeWithTag("voice-delete-cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-dialog").assertDoesNotExist()
        assertEquals(0, deleted)

        composeRule.onNodeWithTag("$tag-delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(1, deleted)
        composeRule.onNodeWithTag("voice-delete-dialog").assertDoesNotExist()
    }

    @Test
    fun replacePausesPlaybackThenCallsBack() {
        val playback = FakeVoicePlayback(12_000L)
        var replaced = 0
        show(playback = playback, onReplace = { replaced += 1 })
        composeRule.onNodeWithTag("$tag-play").performClick()
        composeRule.waitForIdle()
        assertTrue(playback.playing)

        composeRule.onNodeWithTag("$tag-replace").performClick()
        composeRule.waitForIdle()
        assertEquals(1, replaced)
        assertFalse(playback.playing)
    }

    @Test
    fun tappingTitleRequestsRawMarkdownEdit() {
        var edited = 0
        show(onEdit = { edited += 1 })
        composeRule.onNodeWithTag("$tag-title").performClick()
        composeRule.waitForIdle()
        assertEquals(1, edited)
    }

    @Test
    fun missingVoiceShowsPlaceholderButStillAllowsEditAndDelete() {
        var edited = 0
        var deleted = 0
        show(data = null, onEdit = { edited += 1 }, onDelete = { deleted += 1 })
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("$tag-missing")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("ویس پیدا نشد").assertExists()
        composeRule.onNodeWithText(path).assertExists()
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
        assertEquals(1, edited)

        composeRule.onNodeWithTag("$tag-delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice-delete-confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(1, deleted)
    }

    private fun nodeText(tag: String): String {
        val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        return node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
    }
}
