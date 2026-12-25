package ir.vandad.note.ui.editor

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.dictation.FakeAudioInput
import ir.vandad.note.dictation.FakeSpeechEngine
import ir.vandad.note.dictation.SpeechUpdate
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the live dictation state and writes screenshots/dictation_dark.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DictationScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    @Test
    fun dictationListeningWithLivePersianText() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Shadows.shadowOf(composeRule.activity).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val engine = FakeSpeechEngine()
        val audio = FakeAudioInput()
        engine.session.finishUpdate = null
        engine.session.response = {
            SpeechUpdate("و قاعدهٔ زنجیره‌ای می‌گوید مشتق تابع مرکب برابر است با", isEndpoint = false)
        }
        val initial = "مشتق تابع در نقطه برابر است با حد نسبت تغییرات. "
        val text = mutableStateOf(initial)
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "فصل ۳ - مشتق",
                        text = text.value,
                        createdAt = now - 86_400_000L,
                        updatedAt = now - 12 * 60_000L,
                        saveState = SaveState.SAVED,
                    ),
                    onBack = {},
                    onTextChange = { text.value = it },
                    onSave = {},
                    dictationEngineFactory = { engine },
                    dictationAudioFactory = { audio },
                    dictationWorkerDispatcher = Dispatchers.Unconfined,
                    dictationCallbackDispatcher = Dispatchers.Unconfined,
                )
            }
        }
        composeRule.onNodeWithTag("fmt-dictate").performClick()
        composeRule.waitForIdle()
        audio.emit()
        composeRule.waitForIdle()
        composeRule.captureScreenshot("dictation_dark.png")
    }
}
