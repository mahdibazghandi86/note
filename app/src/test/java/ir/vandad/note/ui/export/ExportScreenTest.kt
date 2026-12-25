package ir.vandad.note.ui.export

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.export.ExportFormat
import ir.vandad.note.export.ExportedFile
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ExportScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val notes = listOf(
        NoteSummary("a", "مشتق و کاربردها", 1_760_000_000_000L, 1_760_100_000_000L, "مفهوم مشتق، حد و نرخ تغییر"),
        NoteSummary("b", "انتگرال معین", 1_760_000_000_000L, 1_760_200_000_000L, "مساحت زیر نمودار و قضیهٔ اساسی"),
        NoteSummary("c", "سری‌ها و دنباله‌ها", 1_760_000_000_000L, 1_760_300_000_000L, "همگرایی و آزمون‌های مقایسه"),
    )

    @Test
    fun selectionSupportsToggleAllNotesAndFormatWithEnabledState() {
        var state by mutableStateOf(
            ExportUiState(
                loading = false,
                courseName = "ریاضی ۱",
                notes = notes,
                selectedIds = setOf("a", "c"),
                format = ExportFormat.PDF,
            ),
        )
        var exportClicks = 0
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ExportScreen(
                        state = state,
                        onBack = {},
                        onToggleNote = { id ->
                            state = state.copy(
                                selectedIds = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id,
                            )
                        },
                        onToggleAll = {
                            state = state.copy(
                                selectedIds = if (state.allSelected) emptySet() else notes.map { it.id }.toSet(),
                            )
                        },
                        onSelectFormat = { format -> state = state.copy(format = format) },
                        onExport = { exportClicks++ },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("جزوه‌های خروجی را انتخاب کن").assertIsDisplayed()
        composeRule.onNodeWithText("۲ از ۳ جزوه انتخاب شده").assertIsDisplayed()
        composeRule.onNodeWithText("مشتق و کاربردها").assertIsDisplayed()
        composeRule.onNodeWithTag("export-create").assertIsEnabled()

        // Selecting the one remaining note makes "all selected" true.
        composeRule.onNodeWithTag("export-note-b").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("a", "b", "c"), state.selectedIds)
        composeRule.onNodeWithText("۳ از ۳ جزوه انتخاب شده").assertIsDisplayed()

        // "Select all" clears the selection when everything is selected, then selects all.
        composeRule.onNodeWithTag("export-select-all").performClick()
        composeRule.waitForIdle()
        assertEquals(emptySet<String>(), state.selectedIds)
        composeRule.onNodeWithTag("export-create").assertIsNotEnabled()
        composeRule.onNodeWithText("۰ از ۳ جزوه انتخاب شده").assertIsDisplayed()
        composeRule.onNodeWithTag("export-create").performClick()
        assertEquals(0, exportClicks)

        composeRule.onNodeWithTag("export-select-all").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("a", "b", "c"), state.selectedIds)
        composeRule.onNodeWithTag("export-create").assertIsEnabled()

        composeRule.onNodeWithTag("export-format-docx").performClick()
        composeRule.waitForIdle()
        assertEquals(ExportFormat.DOCX, state.format)
        composeRule.onNodeWithText("ساخت Word").assertIsDisplayed()

        composeRule.onNodeWithTag("export-create").performClick()
        assertEquals(1, exportClicks)

        composeRule.onNodeWithTag("export-format-pdf").performClick()
        composeRule.waitForIdle()
        assertEquals(ExportFormat.PDF, state.format)
        composeRule.onNodeWithText("ساخت PDF").assertIsDisplayed()

        composeRule.onNodeWithTag("export-note-a").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("b", "c"), state.selectedIds)
    }

    @Test
    fun selectionShowsErrorMessageWhenExportFails() {
        var state by mutableStateOf(
            ExportUiState(
                loading = false,
                courseName = "ریاضی ۱",
                notes = notes.take(1),
                selectedIds = setOf("a"),
                exportFailed = true,
            ),
        )
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ExportScreen(state = state, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export-error").assertIsDisplayed()
        composeRule.onNodeWithText("ساخت خروجی انجام نشد. دوباره تلاش کن.").assertIsDisplayed()
    }

    @Test
    fun resultShowsSuccessAndInvokesShareSaveAndAgain() {
        val exported = ExportedFile(
            file = File("build/export-preview/result.pdf"),
            displayName = "ریاضی ۱ - جزوه‌ها.pdf",
            format = ExportFormat.PDF,
            sizeBytes = 248_000L,
            noteCount = 3,
            noteTitles = listOf("مشتق و کاربردها", "انتگرال معین", "سری‌ها و دنباله‌ها"),
        )
        var state by mutableStateOf(
            ExportUiState(
                loading = false,
                courseName = "ریاضی ۱",
                notes = notes,
                selectedIds = setOf("a", "b", "c"),
                result = exported,
            ),
        )
        var shared: ExportedFile? = null
        var saved: ExportedFile? = null
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ExportScreen(
                        state = state,
                        onBack = {},
                        onShare = { shared = it },
                        onSave = { saved = it },
                        onDismissResult = { state = state.copy(result = null) },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("export-success").assertIsDisplayed()
        composeRule.onNodeWithText("خروجی با موفقیت ساخته شد").assertIsDisplayed()
        composeRule.onNodeWithText("ریاضی ۱ - جزوه‌ها.pdf").assertIsDisplayed()
        composeRule.onNodeWithText("ساخت خروجی دیگر").assertIsDisplayed()

        composeRule.onNodeWithTag("export-share").performClick()
        assertNotNull(shared)
        assertEquals(exported, shared)

        composeRule.onNodeWithTag("export-save").performClick()
        assertNotNull(saved)
        assertEquals(exported, saved)

        composeRule.onNodeWithTag("export-again").performClick()
        composeRule.waitForIdle()
        assertNull(state.result)
        composeRule.onNodeWithTag("export-selection").assertIsDisplayed()
        composeRule.onNodeWithTag("export-create").assertIsEnabled()
    }
}
