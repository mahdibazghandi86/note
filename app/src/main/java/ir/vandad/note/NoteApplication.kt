package ir.vandad.note

import android.app.Application
import ir.vandad.note.dictation.SherpaStreamingSpeechEngine
import ir.vandad.note.dictation.StreamingSpeechEngine
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ir.vandad.note.data.search.FtsSearchStore
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.export.NoteExportService
import java.io.File

/** Holds the app-wide vault, settings and local search index. */
class NoteApplication : Application() {
    val vault: VaultStore by lazy {
        VaultStore(File(filesDir, "vault")).also { it.ensureVault() }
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
}
