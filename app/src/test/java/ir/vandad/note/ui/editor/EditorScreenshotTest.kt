package ir.vandad.note.ui.editor

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the note editor and writes screenshots/editor.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class EditorScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    private val d = "\$"
    private val markdown = """
        ## مشتق و قاعدهٔ زنجیره‌ای

        مشتق تابع ${d}f(x)${d} در نقطهٔ ${d}x${d} برابر است با:

        ${d}${d}f'(x) = \lim_{h \to 0} \frac{f(x+h) - f(x)}{h}${d}${d}

        - مشتق جمع: ${d}(f+g)' = f' + g'${d}
        - [x] حل تمرین ۱
        - [ ] حل تمرین ۲

        > نکته: قاعدهٔ زنجیره‌ای را فراموش نکن.

        Review: derivative of ${d}x^2${d} is ${d}2x${d}.
    """.trimIndent()

    @Test
    fun editorWithSampleNote() {
        val state = EditorUiState(
            loading = false,
            missing = false,
            title = "فصل ۳ - مشتق",
            text = markdown,
            createdAt = now - 86_400_000L,
            updatedAt = now - 12 * 60_000L,
            saveState = SaveState.SAVED,
        )
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                // Robolectric runs on the computer and cannot load the Android native
                // markdown/math libraries, so this JVM screenshot shows the source mode.
                EditorScreen(
                    state = state,
                    onBack = {},
                    onTextChange = {},
                    onSave = {},
                    initialMode = EditorMode.SOURCE,
                )
            }
        }
        composeRule.captureScreenshot("editor.png")
    }
}
