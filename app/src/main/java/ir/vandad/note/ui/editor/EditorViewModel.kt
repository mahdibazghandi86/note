package ir.vandad.note.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.vandad.note.NoteApplication
import ir.vandad.note.data.vault.VaultNames
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SaveState { SAVED, SAVING, ERROR }

data class EditorUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val title: String = "",
    val text: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val saveState: SaveState = SaveState.SAVED,
)

/**
 * Loads one note and saves it to its markdown file.
 *
 * Typing updates the state at once. The file is written 500 ms after the last
 * change, on demand with [saveNow], and when the screen closes with [saveOnExit].
 * The exit save runs in its own scope because the ViewModel scope is cancelled
 * when the screen is removed.
 */
class EditorViewModel(
    private val vault: VaultStore,
    private val courseId: String,
    private val noteId: String,
    private val autosaveDelayMillis: Long = AUTOSAVE_DELAY_MILLIS,
) : ViewModel() {
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var latestText: String? = null
    private var savedText: String? = null
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            val note = runCatching { vault.readNote(courseId, noteId) }.getOrNull()
            if (note == null) {
                _uiState.value = EditorUiState(
                    loading = false,
                    missing = true,
                    title = VaultNames.titleFromNoteFile(noteId),
                )
            } else {
                latestText = note.body
                savedText = note.body
                _uiState.value = EditorUiState(
                    loading = false,
                    title = note.title,
                    text = note.body,
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                    saveState = SaveState.SAVED,
                )
            }
        }
    }

    fun onTextChange(text: String) {
        if (latestText == null) return
        if (latestText == text) return
        latestText = text
        _uiState.update {
            it.copy(
                text = text,
                saveState = if (text == savedText) SaveState.SAVED else SaveState.SAVING,
            )
        }
        saveJob?.cancel()
        if (text == savedText) return
        saveJob = viewModelScope.launch {
            delay(autosaveDelayMillis)
            persist()
        }
    }

    /** Writes image bytes into the course assets folder; returns the markdown-relative path or null. */
    suspend fun saveImageJpeg(bytes: ByteArray): String? =
        runCatching { vault.writeImageAsset(courseId, bytes) }.getOrNull()

    /** Writes voice bytes (.m4a) and its length into the course assets folder. */
    suspend fun saveVoice(bytes: ByteArray, durationMs: Long): String? =
        runCatching { vault.writeVoiceAsset(courseId, bytes, durationMs) }.getOrNull()

    /** Deletes a voice asset from assets when no note references it anymore. */
    suspend fun deleteVoiceAsset(relativePath: String) {
        runCatching { vault.deleteVoiceAsset(courseId, relativePath) }
    }

    /** Saves immediately, for example when the user taps Back or the app goes to background. */
    fun saveNow() {
        if (latestText == null || latestText == savedText) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch { persist() }
    }

    /** Last-chance save with its own scope; safe to call more than once. */
    fun saveOnExit() {
        val text = latestText ?: return
        if (text == savedText) return
        savedText = text
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { vault.writeNote(courseId, noteId, text) }
        }
    }

    override fun onCleared() {
        saveOnExit()
        super.onCleared()
    }

    private suspend fun persist() {
        val text = latestText ?: return
        if (text == savedText) {
            _uiState.update { it.copy(saveState = SaveState.SAVED) }
            return
        }
        val note = runCatching { vault.writeNote(courseId, noteId, text) }.getOrNull()
        if (note != null) {
            savedText = text
            _uiState.update {
                it.copy(
                    updatedAt = note.updatedAt,
                    saveState = if (latestText == text) SaveState.SAVED else SaveState.SAVING,
                )
            }
        } else {
            _uiState.update { it.copy(saveState = SaveState.ERROR) }
        }
    }

    companion object {
        const val AUTOSAVE_DELAY_MILLIS = 500L

        fun factory(courseId: String, noteId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as NoteApplication
                EditorViewModel(app.vault, courseId, noteId)
            }
        }
    }
}
