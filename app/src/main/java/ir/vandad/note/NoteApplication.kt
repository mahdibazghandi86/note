package ir.vandad.note

import android.app.Application
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.vault.VaultStore
import java.io.File

/** Holds the app-wide vault and settings. */
class NoteApplication : Application() {
    val vault: VaultStore by lazy {
        VaultStore(File(filesDir, "vault")).also { it.ensureVault() }
    }

    val settings: SettingsStore by lazy { SettingsStore(this) }
}
