package ir.vandad.note.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
class SettingsScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent(
        mode: ThemeMode = ThemeMode.DARK,
        scale: Float = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
        onThemeChange: (ThemeMode) -> Unit = {},
        onScaleChange: (Float) -> Unit = {},
    ) {
        composeRule.setContent {
            NoteTheme(mode = mode) {
                SettingsScreen(
                    themeMode = mode,
                    onThemeChange = onThemeChange,
                    editorTextScale = scale,
                    onEditorTextScaleChange = onScaleChange,
                    versionName = "0.3.0",
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun showsAllThreeThemesAndCurrentVersion() {
        setContent()
        composeRule.onNodeWithText("تم").assertIsDisplayed()
        composeRule.onNodeWithText("تیره").assertIsDisplayed()
        composeRule.onNodeWithText("روشن").assertIsDisplayed()
        composeRule.onNodeWithText("مثل سیستم").assertIsDisplayed()
        // The new high-quality voice section made Settings taller; the About card needs a scroll.
        composeRule.onNodeWithText("نسخه 0.3.0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("آفلاین").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tappingThemeRowsCallsBackWithTheRightMode() {
        var selected: ThemeMode? = null
        setContent(onThemeChange = { selected = it })
        composeRule.onNodeWithTag("theme-light").performClick()
        assertEquals(ThemeMode.LIGHT, selected)
        composeRule.onNodeWithTag("theme-system").performClick()
        assertEquals(ThemeMode.SYSTEM, selected)
        composeRule.onNodeWithTag("theme-dark").performClick()
        assertEquals(ThemeMode.DARK, selected)
    }

    @Test
    fun tappingTextScaleOptionsCallsBackWithTheirValues() {
        val picked = mutableListOf<Float>()
        setContent(onScaleChange = { picked += it })
        composeRule.onNodeWithTag("text-scale-0.9").performClick()
        composeRule.onNodeWithTag("text-scale-1.0").performClick()
        composeRule.onNodeWithTag("text-scale-1.15").performClick()
        assertEquals(
            listOf(
                SettingsStore.SMALL_EDITOR_TEXT_SCALE,
                SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                SettingsStore.LARGE_EDITOR_TEXT_SCALE,
            ),
            picked,
        )
    }

    @Test
    fun sampleTextPreviewIsShown() {
        setContent()
        composeRule.onNodeWithTag("editor-text-preview").assertIsDisplayed()
        composeRule.onNodeWithText("نمونهٔ متن جزوه", substring = true).assertIsDisplayed()
    }
}
