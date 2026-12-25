package ir.vandad.note.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.vandad.note.NoteApplication
import ir.vandad.note.data.search.NoteSearchIndex
import ir.vandad.note.data.search.makeSearchSnippet
import ir.vandad.note.data.search.searchTokens
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchResultItem(
    val courseId: String,
    val courseName: String,
    val courseColor: CourseColor,
    val noteId: String,
    val title: String,
    val snippet: String,
    val updatedAt: Long,
)

data class SearchUiState(
    val query: String = "",
    val loadingIndex: Boolean = true,
    val indexError: Boolean = false,
    val searching: Boolean = false,
    val hasSearched: Boolean = false,
    val searchError: Boolean = false,
    val results: List<SearchResultItem> = emptyList(),
)

/**
 * Searches the local FTS5 index across every course and note.
 * The index is rebuilt from the markdown vault whenever this screen opens.
 */
class SearchViewModel(
    private val vault: VaultStore,
    private val searchIndex: NoteSearchIndex,
    private val debounceMillis: Long = SEARCH_DEBOUNCE_MILLIS,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var indexJob: Job? = null

    init {
        rebuildIndex()
    }

    fun rebuildIndex() {
        indexJob?.cancel()
        searchJob?.cancel()
        _uiState.update { it.copy(loadingIndex = true, indexError = false, searchError = false, searching = false) }
        indexJob = viewModelScope.launch {
            val notes = runCatching { vault.allNotes() }
            val built = notes.mapCatching { entries -> searchIndex.rebuild(entries) }
            if (built.isFailure) {
                _uiState.update { it.copy(loadingIndex = false, indexError = true, results = emptyList()) }
                return@launch
            }
            _uiState.update { it.copy(loadingIndex = false, indexError = false) }
            val query = _uiState.value.query
            if (query.isNotBlank()) {
                runSearch(query)
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(searching = false, hasSearched = false, searchError = false, results = emptyList())
            }
            return
        }
        if (_uiState.value.loadingIndex) return
        searchJob = viewModelScope.launch {
            delay(debounceMillis)
            runSearch(query)
        }
    }

    fun retry() {
        if (_uiState.value.indexError) {
            rebuildIndex()
        } else {
            val query = _uiState.value.query
            if (query.isNotBlank()) {
                searchJob?.cancel()
                searchJob = viewModelScope.launch { runSearch(query) }
            }
        }
    }

    private suspend fun runSearch(query: String) {
        val tokens = searchTokens(query)
        _uiState.update { it.copy(searching = true, hasSearched = true, searchError = false) }
        if (tokens.isEmpty()) {
            _uiState.update { it.copy(searching = false, results = emptyList()) }
            return
        }
        val result = runCatching { searchIndex.search(query) }
        val currentQuery = _uiState.value.query
        if (currentQuery != query) return
        result.fold(
            onSuccess = { hits ->
                val items = hits.map { hit ->
                    SearchResultItem(
                        courseId = hit.courseId,
                        courseName = hit.courseName,
                        courseColor = hit.courseColor,
                        noteId = hit.noteId,
                        title = hit.title,
                        snippet = makeSearchSnippet(hit.body, tokens),
                        updatedAt = hit.updatedAt,
                    )
                }
                _uiState.update { it.copy(searching = false, searchError = false, results = items) }
            },
            onFailure = {
                _uiState.update { it.copy(searching = false, searchError = true, results = emptyList()) }
            },
        )
    }

    companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 180L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as NoteApplication
                SearchViewModel(app.vault, app.searchIndex)
            }
        }
    }
}
