package ir.vandad.note

import android.app.Application
import ir.vandad.note.data.backup.VaultBackup
import ir.vandad.note.dictation.SherpaStreamingSpeechEngine
import ir.vandad.note.dictation.StreamingSpeechEngine
import ir.vandad.note.ocr.OcrEngine
import ir.vandad.note.ocr.OcrJobManager
import ir.vandad.note.ocr.PpOcrEngine
import ir.vandad.note.whisper.AndroidAudioDecoder
import ir.vandad.note.whisper.WhisperCppEngine
import ir.vandad.note.whisper.WhisperJobManager
import ir.vandad.note.whisper.WhisperModelStore
import ir.vandad.note.whisper.WhisperServiceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ir.vandad.note.data.search.FtsSearchStore
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.export.NoteExportService
import java.io.File

/** Holds the app-wide vault, settings and local search index. */
class NoteApplication : Application() {
    private val vaultDir: File get() = File(filesDir, "vault")

    val vault: VaultStore by lazy {
        VaultStore(vaultDir).also { it.ensureVault() }
    }

    val settings: SettingsStore by lazy { SettingsStore(this) }

    /** Derived FTS5 index in private storage; rebuilt from the markdown vault when needed. */
    val searchIndex: FtsSearchStore by lazy {
        FtsSearchStore(BundledSQLiteDriver(), File(filesDir, "index/notes.db"))
    }

    /** Offline PDF and Word export (PdfKmp + OOXML). */
    val exportService: NoteExportService by lazy { NoteExportService(this, vault) }

    /** Offline streaming speech recognizer with the bundled Shenava Rizeh v1.6 model. */
    val dictationEngine: StreamingSpeechEngine by lazy { SherpaStreamingSpeechEngine(this) }

    /** User-installed GGML Whisper model in private app storage (never bundled). */
    val whisperModelStore: WhisperModelStore by lazy { WhisperModelStore(this) }

    /** Background high-quality whisper conversion that survives leaving the screen. */
    val whisperJobManager: WhisperJobManager by lazy {
        WhisperJobManager(
            modelInfoProvider = { whisperModelStore.model.value },
            engineProvider = { WhisperCppEngine(this) },
            decoder = AndroidAudioDecoder(),
            audioCopier = { uri, dest ->
                withContext(Dispatchers.IO) {
                    dest.parentFile?.mkdirs()
                    val input = contentResolver.openInputStream(uri)
                        ?: throw IOException("Cannot open audio file")
                    input.use { source ->
                        FileOutputStream(dest).use { target ->
                            source.copyTo(target, 1024 * 1024)
                        }
                    }
                }
            },
            workDirProvider = { File(cacheDir, "whisper_jobs") },
            notifier = WhisperServiceController(this),
        )
    }

    /** Offline PaddleOCR PP-OCRv5 engine with bundled Persian/English models. */
    val ocrEngine: OcrEngine by lazy { PpOcrEngine(this) }

    /** Single background OCR job shared by the three photo/text-recognition entry points. */
    val ocrJobManager: OcrJobManager by lazy {
        OcrJobManager(engineProvider = { ocrEngine })
    }

    /** Offline zip backup and restore of the whole vault through SAF. */
    val vaultBackup: VaultBackup by lazy {
        VaultBackup(vaultRoot = vaultDir, cacheDir = File(cacheDir, "backup"))
    }
}
