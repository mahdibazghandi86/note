package ir.vandad.note.ui.voice

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.editor.NoteVoiceBlock
import ir.vandad.note.ui.editor.NoteVoiceBlockView
import ir.vandad.note.ui.editor.NoteVoiceData
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Writes screenshots/voice_block_dark.png with the real voice block composable. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class VoiceScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun voiceBlockDark() {
        val file = File.createTempFile("voice-shot-", ".m4a").apply {
            writeBytes(ByteArray(64))
            deleteOnExit()
        }
        val playback = FakeVoicePlayback(42_000L)
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "جزوهٔ ریاضی — فصل مشتق",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "جلسهٔ دوم: قواعد مشتق‌گیری و تمرین‌های کلاس.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoteTheme.colors.muted,
                        )
                        NoteVoiceBlockView(
                            voice = NoteVoiceBlock(
                                path = "assets/voice-1735.m4a",
                                label = "توضیح استاد — جلسهٔ دوم",
                            ),
                            tag = "shot-voice",
                            loadVoice = { NoteVoiceData(file, 42_000L) },
                            playbackFactory = { playback },
                            onEdit = {},
                            onRename = {},
                            onReplace = {},
                            onDelete = {},
                        )
                        Text(
                            text = "ادامهٔ متن جزوه بعد از بلوک ویس…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 4_000) {
            composeRule.onAllNodes(hasTestTag("shot-voice-play")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.captureScreenshot("voice_block_dark.png")
    }
}
