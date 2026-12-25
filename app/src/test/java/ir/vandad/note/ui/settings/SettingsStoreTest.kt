package ir.vandad.note.ui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultsAreDarkThemeAndNormalText() {
        val store = SettingsStore(context)
        assertEquals(ThemeMode.DARK, store.themeMode.value)
        assertEquals(SettingsStore.DEFAULT_EDITOR_TEXT_SCALE, store.editorTextScale.value, 0.001f)
    }

    @Test
    fun themeAndTextScaleAreSavedAndReadBack() {
        val first = SettingsStore(context)
        first.setThemeMode(ThemeMode.LIGHT)
        first.setEditorTextScale(SettingsStore.LARGE_EDITOR_TEXT_SCALE)

        val second = SettingsStore(context)
        assertEquals(ThemeMode.LIGHT, second.themeMode.value)
        assertEquals(SettingsStore.LARGE_EDITOR_TEXT_SCALE, second.editorTextScale.value, 0.001f)
    }

    @Test
    fun textScaleIsClampedToSafeRange() {
        val store = SettingsStore(context)
        store.setEditorTextScale(5f)
        assertEquals(1.3f, store.editorTextScale.value, 0.001f)
        store.setEditorTextScale(0.1f)
        assertEquals(0.85f, store.editorTextScale.value, 0.001f)
    }
}
