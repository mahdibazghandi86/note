package ir.vandad.note.ui.export

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.vandad.note.NoteApplication
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.export.ExportFormat
import ir.vandad.note.export.ExportedFile
import ir.vandad.note.export.NoteExportService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ExportNotice { SAVED, SAVE_FAILED }

data class ExportUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val courseMissing: Boolean = false,
    val courseName: String = "",
    val notes: List<NoteSummary> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val format: ExportFormat = ExportFormat.PDF,
    val exporting: Boolean = false,
    val exportFailed: Boolean = false,
    val result: ExportedFile? = null,
    val notice: ExportNotice? = null,
) {
    val allSelected: Boolean get() = notes.isNotEmpty() && selectedIds.size == notes.size
}

class ExportViewModel(
    private val vault: VaultStore,
    private val service: NoteExportService,
    private val courseId: String,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load()
    }

    fun refresh() {
        load()
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, loadFailed = false, courseMissing = false)
            val courses = runCatching { vault.listCourses() }
            if (courses.isFailure) {
                _uiState.value = _uiState.value.copy(loading = false, loadFailed = true)
                return@launch
            }
            val course = courses.getOrNull()?.firstOrNull { it.id == courseId }
            if (course == null) {
                _uiState.value = ExportUiState(loading = false, courseMissing = true)
                return@launch
            }
            val notesResult = runCatching { vault.listNotes(courseId) }
            notesResult.fold(
                onSuccess = { notes ->
                    val validIds = notes.map { it.id }.toSet()
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        loadFailed = false,
                        courseMissing = false,
                        courseName = course.name,
                        notes = notes,
                        selectedIds = _uiState.value.selectedIds.intersect(validIds),
                    )
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        loadFailed = true,
                        courseName = course.name,
                    )
                },
            )
        }
    }

    fun toggleNote(noteId: String) {
        val state = _uiState.value
        if (state.notes.none { it.id == noteId }) return
        val next = if (noteId in state.selectedIds) state.selectedIds - noteId else state.selectedIds + noteId
        _uiState.value = state.copy(selectedIds = next, exportFailed = false)
    }

    fun toggleSelectAll() {
        val state = _uiState.value
        if (state.notes.isEmpty()) return
        val next = if (state.allSelected) emptySet() else state.notes.map { it.id }.toSet()
        _uiState.value = state.copy(selectedIds = next, exportFailed = false)
    }

    fun selectFormat(format: ExportFormat) {
        _uiState.value = _uiState.value.copy(format = format, exportFailed = false)
    }

    fun export() {
        val state = _uiState.value
        if (state.exporting || state.selectedIds.isEmpty() || state.notes.isEmpty()) return
        val orderedIds = state.notes.map { it.id }.filter { it in state.selectedIds }
        val format = state.format
        _uiState.value = state.copy(exporting = true, exportFailed = false)
        viewModelScope.launch {
            val exported = runCatching {
                service.export(courseId, state.courseName, orderedIds, format)
            }.getOrNull()
            val latest = _uiState.value
            _uiState.value = if (exported != null) {
                latest.copy(exporting = false, exportFailed = false, result = exported)
            } else {
                latest.copy(exporting = false, exportFailed = true)
            }
        }
    }

    fun saveTo(uri: Uri) {
        val exported = _uiState.value.result ?: return
        viewModelScope.launch {
            val saved = service.saveTo(exported, uri)
            _uiState.value = _uiState.value.copy(
                notice = if (saved) ExportNotice.SAVED else ExportNotice.SAVE_FAILED,
            )
        }
    }

    fun consumeNotice() {
        _uiState.value = _uiState.value.copy(notice = null)
    }

    fun dismissResult() {
        _uiState.value = _uiState.value.copy(result = null, exportFailed = false, notice = null)
    }

    fun clearExportError() {
        _uiState.value = _uiState.value.copy(exportFailed = false)
    }

    companion object {
        fun factory(courseId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as NoteApplication
                ExportViewModel(app.vault, app.exportService, courseId)
            }
        }
    }
}
