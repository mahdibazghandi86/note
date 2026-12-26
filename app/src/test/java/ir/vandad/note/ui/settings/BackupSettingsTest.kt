package ir.vandad.note.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ir.vandad.note.data.backup.BackupSummary
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BackupSettingsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setSettings(
        busy: BackupBusy? = null,
        message: String? = null,
        error: String? = null,
        onCreate: () -> Unit = {},
        onRestore: () -> Unit = {},
    ) {
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                SettingsScreen(
                    themeMode = ThemeMode.DARK,
                    onThemeChange = {},
                    editorTextScale = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                    onEditorTextScaleChange = {},
                    versionName = "1.0.0",
                    onBack = {},
                    backupBusy = busy,
                    backupMessage = message,
                    backupError = error,
                    onBackup = onCreate,
                    onRestore = onRestore,
                )
            }
        }
    }

    @Test
    fun backupSectionShowsExactButtonsAndTriggersCallbacks() {
        var creates = 0
        var restores = 0
        setSettings(onCreate = { creates += 1 }, onRestore = { restores += 1 })

        composeRule.onNodeWithTag("settings-backup-section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("پشتیبان‌گیری از همه جزوه‌ها").assertExists()
        composeRule.onNodeWithText("بازیابی از پشتیبان").assertExists()
        composeRule.onNodeWithTag("backup-create").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("backup-restore").assertIsEnabled().performClick()
        assertEquals(1, creates)
        assertEquals(1, restores)
    }

    @Test
    fun busyDisablesBothButtonsAndShowsOperationStatus() {
        setSettings(busy = BackupBusy.CREATING)
        composeRule.onNodeWithTag("settings-backup-section").performScrollTo()
        composeRule.onNodeWithTag("backup-create").assertIsNotEnabled()
        composeRule.onNodeWithTag("backup-restore").assertIsNotEnabled()
        composeRule.onNodeWithTag("backup-busy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("در حال ساخت فایل پشتیبان…").assertExists()
    }

    @Test
    fun restoringStatusAndMessagesAreShown() {
        setSettings(
            busy = BackupBusy.RESTORING,
            message = "فایل پشتیبان در حافظه ذخیره شد.",
            error = "خواندن یا بازیابی این پشتیبان ممکن نشد.",
        )
        composeRule.onNodeWithTag("settings-backup-section").performScrollTo()
        composeRule.onNodeWithText("در حال بازیابی پشتیبان…").assertExists()
        composeRule.onNodeWithTag("backup-message").performScrollTo()
            .assertTextEquals("فایل پشتیبان در حافظه ذخیره شد.")
        composeRule.onNodeWithTag("backup-error").performScrollTo()
            .assertTextEquals("خواندن یا بازیابی این پشتیبان ممکن نشد.")
    }

    @Test
    fun restoreConfirmDialogShowsSummaryAndConfirmCancelCallbacks() {
        var confirms = 0
        var dismisses = 0
        composeRule.setContent {
            NoteTheme(mode = ThemeMode.DARK) {
                RestoreBackupConfirmDialog(
                    summary = BackupSummary(
                        createdAt = 1_700_000_000_000L,
                        date = "۱۴۰۵/۱۰/۰۴",
                        courseCount = 2,
                        noteCount = 3,
                        fileCount = 8,
                    ),
                    onConfirm = { confirms += 1 },
                    onDismiss = { dismisses += 1 },
                )
            }
        }
        composeRule.onNodeWithText("بازیابی از پشتیبان").assertExists()
        composeRule.onNodeWithText("این کار برگشت‌پذیر نیست", substring = true).assertExists()
        composeRule.onNodeWithTag("restore-summary-date").assertTextEquals("تاریخ پشتیبان: ۱۴۰۵/۱۰/۰۴")
        composeRule.onNodeWithTag("restore-summary-counts").assertTextEquals("شامل ۲ درس و ۳ جزوه")
        composeRule.onNodeWithTag("backup-restore-cancel").performClick()
        assertEquals(1, dismisses)
        composeRule.onNodeWithTag("backup-restore-confirm").performClick()
        assertEquals(1, confirms)
    }
}
