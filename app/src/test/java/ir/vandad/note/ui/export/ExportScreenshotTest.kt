package ir.vandad.note.ui.export

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.export.ExportFormat
import ir.vandad.note.export.ExportedFile
import ir.vandad.note.ui.captureScreenshot
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Writes screenshots/export_select_dark.png and screenshots/export_result_dark.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ExportScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val notes = listOf(
        NoteSummary("a", "مشتق و کاربردها", 1_760_000_000_000L, 1_760_100_000_000L, "مفهوم مشتق، حد و نرخ تغییر"),
        NoteSummary("b", "انتگرال معین", 1_760_000_000_000L, 1_760_200_000_000L, "مساحت زیر نمودار و قضیهٔ اساسی"),
        NoteSummary("c", "سری‌ها و دنباله‌ها", 1_760_000_000_000L, 1_760_300_000_000L, "همگرایی و آزمون‌های مقایسه"),
    )

    private fun setDarkContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    content()
                }
            }
        }
    }

    @Test
    fun exportSelectionDark() {
        setDarkContent {
            ExportScreen(
                state = ExportUiState(
                    loading = false,
                    courseName = "ریاضی ۱",
                    notes = notes,
                    selectedIds = setOf("a", "c"),
                    format = ExportFormat.PDF,
                ),
                onBack = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.captureScreenshot("export_select_dark.png")
    }

    @Test
    fun exportResultDark() {
        setDarkContent {
            ExportScreen(
                state = ExportUiState(
                    loading = false,
                    courseName = "ریاضی ۱",
                    notes = notes,
                    selectedIds = setOf("a", "b", "c"),
                    format = ExportFormat.PDF,
                    result = ExportedFile(
                        file = File("build/export-preview/ریاضی ۱ - جزوه‌ها.pdf"),
                        displayName = "ریاضی ۱ - جزوه‌ها.pdf",
                        format = ExportFormat.PDF,
                        sizeBytes = 248_000L,
                        noteCount = 3,
                        noteTitles = notes.map { it.title },
                    ),
                ),
                onBack = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.captureScreenshot("export_result_dark.png")
    }
}
