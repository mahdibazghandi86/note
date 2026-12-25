package ir.vandad.note.export

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NoteExportServiceTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var vault: VaultStore
    private lateinit var service: NoteExportService

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        vault = VaultStore(File(temp.root, "vault")).also { it.ensureVault() }
        service = NoteExportService(context, vault, formulaRenderer = fakeFormulaRenderer())
    }

    @Test
    fun exportsSelectedNotesAsPdfAndDocxWithoutAudioAndSavesWithSaf() = runBlocking {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE, now = 1_000L)
        val first = vault.createNote(course.id, "مشتق", now = 2_000L)
        val second = vault.createNote(course.id, "انتگرال", now = 3_000L)
        val imagePath = vault.writeImageAsset(course.id, sampleChartPng(), now = 4_000L, extension = "png")
        assertNotNull(imagePath)
        val voiceBytes = ByteArray(512) { (it * 7 + 3).toByte() }
        val voicePath = vault.writeVoiceAsset(course.id, voiceBytes, durationMs = 42_000L, now = 5_000L)
        assertNotNull(voicePath)

        val body = buildString {
            append("# مشتق\n\n")
            append("متن **پررنگ** و *مورب* و ${'$'}x^2${'$'} و `dy/dx`.\n\n")
            append("![نمودار]($imagePath)\n\n")
            append("![[$voicePath|راز صوتی]]\n\n")
            append("- [x] تمرین حل شد\n")
        }
        vault.writeNote(course.id, first.id, body, now = 6_000L)
        vault.writeNote(course.id, second.id, "## انتگرال\n\nمتن دوم جزوه.", now = 7_000L)
        val ids = listOf(first.id, second.id)

        val pdf = service.export(course.id, course.name, ids, ExportFormat.PDF)
        assertTrue(pdf.file.isFile)
        assertEquals("ریاضی ۱ - جزوه‌ها.pdf", pdf.displayName)
        assertEquals(ExportFormat.PDF, pdf.format)
        assertEquals(2, pdf.noteCount)
        assertEquals(listOf("مشتق", "انتگرال"), pdf.noteTitles)
        assertEquals(pdf.file.length(), pdf.sizeBytes)
        val pdfBytes = pdf.file.readBytes()
        assertEquals("%PDF-", String(pdfBytes, 0, 5, Charsets.US_ASCII))
        Loader.loadPDF(pdfBytes).use { document -> assertTrue(document.numberOfPages >= 1) }
        assertFalse("Audio bytes leaked into PDF", containsBytes(pdfBytes, voiceBytes))
        assertFalse(pdfBytes.toString(Charsets.ISO_8859_1).contains(".m4a"))

        val docx = service.export(course.id, course.name, ids, ExportFormat.DOCX)
        assertTrue(docx.file.isFile)
        assertEquals("ریاضی ۱ - جزوه‌ها.docx", docx.displayName)
        assertEquals(2, docx.noteCount)
        assertFalse("Latest export should replace the old cache file", pdf.file.exists())
        val docxBytes = docx.file.readBytes()
        assertTrue(docxBytes[0] == 'P'.code.toByte() && docxBytes[1] == 'K'.code.toByte())
        assertFalse("Audio bytes leaked into DOCX", containsBytes(docxBytes, voiceBytes))
        val entryNames = zipEntryNames(docxBytes)
        assertTrue(entryNames.any { it.startsWith("word/media/") })
        assertFalse(entryNames.any { it.endsWith(".m4a") || it.endsWith(".json") })
        val extracted = unzipText(docxBytes, "word/document.xml")
        assertTrue(extracted.contains("ویس"))
        assertFalse(extracted.contains("راز صوتی"))
        assertFalse(extracted.contains(".m4a"))

        // SAF output stream copy.
        val uri = Uri.parse("content://ir.vandad.note.test/export/1")
        val sink = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, sink)
        assertTrue(service.saveTo(docx, uri))
        assertTrue(sink.toByteArray().contentEquals(docxBytes))
    }

    @Test
    fun singleNoteNameUsesTheNoteTitle() = runBlocking {
        val course = vault.createCourse("فیزیک", CourseColor.GREEN, now = 1_000L)
        val note = vault.createNote(course.id, "نوسان", now = 2_000L)
        vault.writeNote(course.id, note.id, "متن ساده", now = 3_000L)
        val pdf = service.export(course.id, course.name, listOf(note.id), ExportFormat.PDF)
        assertEquals("فیزیک - نوسان.pdf", pdf.displayName)
        assertEquals(1, pdf.noteCount)
        assertTrue(pdf.file.isFile)
    }

    private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || needle.size > haystack.size) return false
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    private fun zipEntryNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) names += entry.name
            }
        }
        return names
    }

    private fun unzipText(bytes: ByteArray, name: String): String {
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == name) return zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        error("Entry not found: $name")
    }
}
