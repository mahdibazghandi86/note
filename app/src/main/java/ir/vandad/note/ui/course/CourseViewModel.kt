package ir.vandad.note.ui.course

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.vandad.note.NoteApplication
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.Note
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CourseUiState(
    val loading: Boolean = true,
    val course: Course? = null,
    val notes: List<NoteSummary> = emptyList(),
)

class CourseViewModel(
    private val vault: VaultStore,
    private val courseId: String,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CourseUiState())
    val uiState: StateFlow<CourseUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { load() }
    }

    fun createNote(title: String, onCreated: (Note) -> Unit) {
        viewModelScope.launch {
            val note = runCatching { vault.createNote(courseId, title) }.getOrNull()
            load()
            if (note != null) onCreated(note)
        }
    }

    fun deleteNote(note: NoteSummary) {
        viewModelScope.launch {
            runCatching { vault.deleteNote(courseId, note.id) }
            load()
        }
    }

    fun deleteCourse(onDeleted: () -> Unit) {
        viewModelScope.launch {
            runCatching { vault.deleteCourse(courseId) }
            onDeleted()
        }
    }

    private suspend fun load() {
        val course = runCatching { vault.listCourses().firstOrNull { it.id == courseId } }.getOrNull()
        val notes = if (course == null) {
            emptyList()
        } else {
            runCatching { vault.listNotes(courseId) }.getOrDefault(emptyList())
        }
        _uiState.value = CourseUiState(loading = false, course = course, notes = notes)
    }

    companion object {
        fun factory(courseId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as NoteApplication
                CourseViewModel(app.vault, courseId)
            }
        }
    }
}
