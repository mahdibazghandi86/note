package ir.vandad.note.ui.editor

import ir.vandad.note.data.vault.VaultStore

/** Loads voice files of one course from the vault assets folder for the editor. */
class NoteVoiceLoader(
    private val vault: VaultStore,
    private val courseId: String,
) {
    suspend fun load(path: String): NoteVoiceData? {
        if (!isLocalAssetVoicePath(path)) return null
        val file = vault.voiceFile(courseId, path) ?: return null
        val duration = vault.readVoiceDurationMs(courseId, path) ?: 0L
        return NoteVoiceData(file = file, durationMs = duration)
    }
}
