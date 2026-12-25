package ir.vandad.note.ui.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.vandad.note.NoteApplication
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CoursesUiState(
    val loading: Boolean = true,
    val courses: List<Course> = emptyList(),
)

class CoursesViewModel(private val vault: VaultStore) : ViewModel() {
    private val _uiState = MutableStateFlow(CoursesUiState())
    val uiState: StateFlow<CoursesUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val courses = runCatching { vault.listCourses() }.getOrDefault(emptyList())
            _uiState.value = CoursesUiState(loading = false, courses = courses)
        }
    }

    fun createCourse(name: String, color: CourseColor) {
        viewModelScope.launch {
            runCatching { vault.createCourse(name, color) }
            val courses = runCatching { vault.listCourses() }.getOrDefault(_uiState.value.courses)
            _uiState.value = CoursesUiState(loading = false, courses = courses)
        }
    }

    fun deleteCourse(course: Course) {
        viewModelScope.launch {
            runCatching { vault.deleteCourse(course.id) }
            val courses = runCatching { vault.listCourses() }.getOrDefault(_uiState.value.courses)
            _uiState.value = CoursesUiState(loading = false, courses = courses)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as NoteApplication
                CoursesViewModel(app.vault)
            }
        }
    }
}
