package ir.vandad.note.ui.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Checks the live-preview contract on the JVM: a focused block shows raw
 * markdown, leaving the block removes the raw editor, and rendering never
 * changes the source text. The native renderer itself is checked on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LiveEditorBehaviorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val d = "$"
    private val markdown = """
        مقدمه

        فرمول درون‌خطی ${d}x^2${d} در پاراگراف

        ${d}${d}
        \frac{a}{b} = c
        ${d}${d}

        | نام | مقدار |
        | --- | --- |
        | سرعت | ۱۰ |
    """.trimIndent()

    private fun showEditor(
        initialText: String,
        mode: EditorMode = EditorMode.LIVE,
        onText: (String) -> Unit = {},
    ): Pair<() -> String, (EditorFocusRequest) -> Unit> {
        val value = mutableStateOf(TextFieldValue(initialText, TextRange(0)))
        val request = mutableStateOf<EditorFocusRequest?>(null)
        var token = 0
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (mode) {
                        EditorMode.LIVE -> ObsidianEditor(
                            value = value.value,
                            onValueChange = {
                                value.value = it
                                onText(it.text)
                            },
                            placeholder = "بنویس…",
                            focusRequest = request.value,
                        )

                        EditorMode.SOURCE -> MarkdownSourceEditor(
                            value = value.value,
                            onValueChange = {
                                value.value = it
                                onText(it.text)
                            },
                            placeholder = "بنویس…",
                            focusRequest = request.value,
                        )
                    }
                }
            }
        }
        return Pair({ value.value.text }, { newRequest ->
            token += 1
            request.value = newRequest.copy(token = token)
        })
    }

    private fun blurActiveBlock() {
        composeRule.onNodeWithTag("editor-live-root").performTouchInput {
            click(Offset(12f, height - 8f))
        }
        composeRule.waitForIdle()
    }

    @Test
    fun inlineFormulaBlockShowsRawTextOnlyWhileFocused() {
        val blocks = splitMarkdownBlocks(markdown)
        val inline = blocks[1]
        assertEquals(MarkdownBlockKind.PARAGRAPH, inline.kind)
        val (text, focus) = showEditor(markdown)

        composeRule.onNodeWithTag("note-block-1").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()

        composeRule.runOnIdle { focus(EditorFocusRequest(inline.start, 0)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertTextContains("${d}x^2${d}", substring = true)
        assertEquals(markdown, text())

        blurActiveBlock()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        composeRule.onNodeWithTag("note-block-1").assertExists()
        assertEquals("Rendering must not change the markdown source", markdown, text())

        // Returning focus shows the raw block again.
        composeRule.runOnIdle { focus(EditorFocusRequest(inline.start, 0)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertTextContains("${d}x^2${d}", substring = true)
        assertEquals(markdown, text())
    }

    @Test
    fun blockFormulaShowsRawTextOnlyWhileFocused() {
        val blocks = splitMarkdownBlocks(markdown)
        val math = blocks[2]
        assertEquals(MarkdownBlockKind.MATH, math.kind)
        val (text, focus) = showEditor(markdown)

        composeRule.runOnIdle { focus(EditorFocusRequest(math.start, 0)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block")
            .assertTextContains("${d}${d}\n\\frac{a}{b} = c\n${d}${d}", substring = true)
        assertEquals(markdown, text())

        blurActiveBlock()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        composeRule.onNodeWithTag("note-block-2").assertExists()
        assertEquals(markdown, text())
    }

    @Test
    fun tableBlockShowsRawMarkdownOnlyWhileFocused() {
        val blocks = splitMarkdownBlocks(markdown)
        val table = blocks[3]
        assertEquals(MarkdownBlockKind.TABLE, table.kind)
        val (text, focus) = showEditor(markdown)

        composeRule.runOnIdle { focus(EditorFocusRequest(table.start, 0)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertTextContains("| نام | مقدار |", substring = true)
        composeRule.onNodeWithTag("editor-active-block").assertTextContains("| --- | --- |", substring = true)
        assertEquals(markdown, text())

        blurActiveBlock()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        composeRule.onNodeWithTag("note-block-3").assertExists()
        assertEquals(markdown, text())
    }

    @Test
    fun editingInTheActiveBlockChangesOnlyThatBlockText() {
        val blocks = splitMarkdownBlocks(markdown)
        val inline = blocks[1]
        val (text, focus) = showEditor(markdown)
        composeRule.runOnIdle { focus(EditorFocusRequest(inline.end, 0)) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("editor-active-block").performTextInput("!")
        composeRule.waitForIdle()
        val expected = markdown.substring(0, inline.end) + "!" + markdown.substring(inline.end)
        assertEquals(expected, text())
        blurActiveBlock()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        assertEquals(expected, text())
    }

    @Test
    fun editorSearchFindsTextInTheNoteAndKeepsTheSource() {
        var latest = markdown
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "فصل ۳",
                        text = markdown,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = { latest = it },
                    onSave = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("جستجو در جزوه").performClick()
        composeRule.onNodeWithTag("note-search-field").performTextInput("مقدار")
        composeRule.onNodeWithTag("note-search-count").assertTextEquals("۱ از ۱")
        composeRule.onNodeWithContentDescription("نتیجهٔ بعدی").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertTextContains("مقدار", substring = true)
        assertEquals(markdown, latest)
    }

    @Test
    fun sourceModeAndLivePreviewToggleWithoutChangingTheSource() {
        var latest = markdown
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "فصل ۳",
                        text = markdown,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = { latest = it },
                    onSave = {},
                )
            }
        }
        composeRule.onNodeWithTag("editor-live-root").assertExists()
        composeRule.onNodeWithContentDescription("حالت منبع").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-source-root").assertExists()
        composeRule.onNodeWithTag("editor-live-root").assertDoesNotExist()
        assertEquals(markdown, latest)

        composeRule.onNodeWithContentDescription("پیش‌نمایش زنده").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-live-root").assertExists()
        composeRule.onNodeWithTag("editor-source-root").assertDoesNotExist()
        assertEquals(markdown, latest)
    }
}
