package ir.vandad.note.whisper

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboCursor
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WhisperModelStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var store: WhisperModelStore
    private lateinit var modelFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = WhisperModelStore(context)
        store.delete()
        modelFile = File(File(context.filesDir, "whisper"), WhisperModelStore.MODEL_FILE_NAME)
    }

    private fun registerPickedFile(uri: Uri, bytes: ByteArray, displayName: String? = null) {
        val shadow = Shadows.shadowOf(context.contentResolver)
        shadow.registerInputStream(uri, ByteArrayInputStream(bytes))
        if (displayName != null) {
            val cursor = RoboCursor().apply {
                setColumnNames(listOf(OpenableColumns.DISPLAY_NAME))
                setResults(arrayOf(arrayOf<Any>(displayName)))
            }
            shadow.setCursor(uri, cursor)
        }
    }

    @Test
    fun startsNotInstalled() {
        assertNull(store.model.value)
        assertFalse(store.installing.value)
        assertFalse(modelFile.exists())
    }

    @Test
    fun installFromUriCopiesModelIntoPrivateStorageAndPersistsMetadata() = runBlocking {
        val uri = Uri.parse("content://downloads.test/model/ggml-small.bin")
        val bytes = ByteArray(1_000_100) { (it % 251).toByte() }
        registerPickedFile(uri, bytes, displayName = "ggml-small.bin")

        val result = store.installFromUri(uri)

        assertTrue(result.isSuccess)
        val info = store.model.value
        assertNotNull(info)
        assertEquals("ggml-small.bin", info!!.name)
        assertEquals(bytes.size.toLong(), info.sizeBytes)
        assertEquals(modelFile.absolutePath, info.path)
        assertTrue(info.installedAt > 0L)
        assertTrue(modelFile.exists())
        assertArrayEquals(bytes, modelFile.readBytes())
        assertEquals(WhisperModelStore.MODEL_FILE_NAME, modelFile.name)
        assertEquals("whisper", modelFile.parentFile?.name)
        assertFalse(store.installing.value)
        assertTrue(File(modelFile.parentFile, "${modelFile.name}.tmp").exists().not())
    }

    @Test
    fun displayNameFallsBackToUriFileNameWhenProviderDoesNotAnswer() = runBlocking {
        val uri = Uri.parse("content://downloads.test/models/nava-persian.bin")
        registerPickedFile(uri, ByteArray(1_000_050))

        val result = store.installFromUri(uri)

        assertTrue(result.isSuccess)
        assertEquals("nava-persian.bin", store.model.value!!.name)
    }

    @Test
    fun tooSmallFileIsRejectedAndLeavesPreviousStateIntact() = runBlocking {
        val tooSmall = Uri.parse("content://downloads.test/model/empty.bin")
        registerPickedFile(tooSmall, ByteArray(128))

        val result = store.installFromUri(tooSmall)

        assertTrue(result.isFailure)
        assertNull(store.model.value)
        assertFalse(modelFile.exists())
        assertFalse(File(modelFile.parentFile, "${modelFile.name}.tmp").exists())
        assertFalse(store.installing.value)

        // Install a valid model, then try a bad one: the valid one must stay active.
        val goodUri = Uri.parse("content://downloads.test/model/good.bin")
        val goodBytes = ByteArray(1_000_200) { 7 }
        registerPickedFile(goodUri, goodBytes, displayName = "good.bin")
        assertTrue(store.installFromUri(goodUri).isSuccess)

        val badUri = Uri.parse("content://downloads.test/model/bad.bin")
        registerPickedFile(badUri, ByteArray(10))
        assertTrue(store.installFromUri(badUri).isFailure)
        assertEquals("good.bin", store.model.value!!.name)
        assertEquals(goodBytes.size.toLong(), store.model.value!!.sizeBytes)
        assertArrayEquals(goodBytes, modelFile.readBytes())
    }

    @Test
    fun secondInstallReplacesModelAndDeleteRemovesIt() = runBlocking {
        val firstUri = Uri.parse("content://downloads.test/model/first.bin")
        registerPickedFile(firstUri, ByteArray(1_000_010) { 1 }, displayName = "first.bin")
        assertTrue(store.installFromUri(firstUri).isSuccess)

        val secondUri = Uri.parse("content://downloads.test/model/second.bin")
        val secondBytes = ByteArray(1_100_000) { 2 }
        registerPickedFile(secondUri, secondBytes, displayName = "second.bin")
        assertTrue(store.installFromUri(secondUri).isSuccess)

        assertEquals("second.bin", store.model.value!!.name)
        assertEquals(secondBytes.size.toLong(), modelFile.length())

        store.delete()

        assertNull(store.model.value)
        assertFalse(modelFile.exists())
        assertFalse(File(modelFile.parentFile, "${modelFile.name}.tmp").exists())
    }

    @Test
    fun installedModelIsReadBackAfterStoreIsRecreated() = runBlocking {
        val uri = Uri.parse("content://downloads.test/model/ggml-medium.bin")
        registerPickedFile(uri, ByteArray(1_000_300), displayName = "ggml-medium.bin")
        assertTrue(store.installFromUri(uri).isSuccess)

        val recreated = WhisperModelStore(context)
        val info = recreated.model.value
        assertNotNull(info)
        assertEquals("ggml-medium.bin", info!!.name)
        assertEquals(1_000_300L, info.sizeBytes)
        assertEquals(modelFile.absolutePath, info.path)
    }
}
