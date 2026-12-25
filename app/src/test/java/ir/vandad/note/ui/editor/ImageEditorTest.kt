package ir.vandad.note.ui.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * JVM checks for the image block: rendered picture when unfocused, raw markdown
 * while focused, viewer opening/closing, and source text staying unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ImageEditorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val imagePath = "assets/img-1.jpg"

    private val markdown = "جملهٔ اول دربارهٔ مشتق.\n\n![عکس](assets/img-1.jpg)\n\nجملهٔ دوم دربارهٔ انتگرال."

    private fun fakeImage(): ImageBitmap {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(200, 180, 140))
        return bitmap.asImageBitmap()
    }

    @Test
    fun imageBlockRendersWhenUnfocusedAndShowsRawMarkdownWhenFocused() {
        val value = mutableStateOf(TextFieldValue(markdown, TextRange(0)))
        val request = mutableStateOf<EditorFocusRequest?>(null)
        var token = 0
        val image = fakeImage()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ObsidianEditor(
                        value = value.value,
                        onValueChange = { value.value = it },
                        focusRequest = request.value,
                        loadImage = { image },
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("note-image-$imagePath"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-image-$imagePath").assertExists()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        assertEquals("Rendering must not change the markdown source", markdown, value.value.text)

        val imageBlock = splitMarkdownBlocks(markdown)[1]
        assertEquals(imagePath, parseNoteImageBlock(imageBlock.raw)?.path)
        composeRule.runOnIdle {
            token += 1
            request.value = EditorFocusRequest(imageBlock.start, token)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block")
            .assertTextContains("![عکس]($imagePath)", substring = true)
        composeRule.onNodeWithTag("note-image-$imagePath").assertDoesNotExist()
        assertEquals(markdown, value.value.text)

        composeRule.onNodeWithTag("editor-live-root").performTouchInput {
            click(Offset(12f, height - 8f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertDoesNotExist()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("note-image-$imagePath"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-image-$imagePath").assertExists()
        assertEquals(markdown, value.value.text)
    }

    @Test
    fun editButtonOnImageReturnsToRawMarkdown() {
        val value = mutableStateOf(TextFieldValue(markdown, TextRange(0)))
        val image = fakeImage()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ObsidianEditor(
                        value = value.value,
                        onValueChange = { value.value = it },
                        loadImage = { image },
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("note-block-1"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-block-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor-active-block").assertExists()
        composeRule.onNodeWithTag("editor-active-block")
            .assertTextContains("![عکس]($imagePath)", substring = true)
        assertEquals(markdown, value.value.text)
    }

    @Test
    fun tappingRenderedImageOpensViewerAndCloseReturnsToEditor() {
        val image = fakeImage()
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = markdown,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = {},
                    onSave = {},
                    loadImage = { image },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("note-image-$imagePath"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-image-$imagePath").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image-viewer").assertExists()
        composeRule.onNodeWithTag("image-viewer-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image-viewer").assertDoesNotExist()
    }

    @Test
    fun toolbarImageButtonOpensSourceDialogWithCameraAndGallery() {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = "متن",
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = {},
                    onSave = {},
                )
            }
        }
        composeRule.onNodeWithTag("fmt-image").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-source-dialog").assertExists()
        composeRule.onNodeWithTag("photo-source-camera").assertIsDisplayed()
        composeRule.onNodeWithTag("photo-source-gallery").assertIsDisplayed()
        composeRule.onNodeWithTag("photo-source-scan").assertExists()
    }

    @Test
    fun smartScanRowOpensScanSourceDialogWithCameraAndGallery() {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = "متن",
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = {},
                    onSave = {},
                )
            }
        }
        composeRule.onNodeWithTag("fmt-image").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo-source-scan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scan-source-dialog").assertExists()
        composeRule.onNodeWithTag("scan-source-camera").assertIsDisplayed()
        composeRule.onNodeWithTag("scan-source-gallery").assertIsDisplayed()
    }

    @Test
    fun missingImageShowsPlaceholderInsteadOfCrashing() {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                EditorScreen(
                    state = EditorUiState(
                        loading = false,
                        title = "جزوه",
                        text = markdown,
                        updatedAt = 1_700_000_000_000L,
                    ),
                    onBack = {},
                    onTextChange = {},
                    onSave = {},
                    loadImage = { null },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("note-image-missing"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("note-image-missing").assertExists()
        composeRule.onNodeWithTag("note-block-1").assertExists()
    }

}
