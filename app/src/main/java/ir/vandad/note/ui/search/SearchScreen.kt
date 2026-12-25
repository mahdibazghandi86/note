package ir.vandad.note.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.R
import ir.vandad.note.data.search.highlightRanges
import ir.vandad.note.data.search.searchTokens
import ir.vandad.note.ui.components.ErrorState
import ir.vandad.note.ui.components.MonogramTile
import ir.vandad.note.ui.components.NotebookArt
import ir.vandad.note.ui.components.noteTextFieldColors
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.TabularNumbers
import ir.vandad.note.ui.theme.colorFor
import ir.vandad.note.util.formatRelativeDate
import ir.vandad.note.util.persianCount

@Composable
fun SearchRoute(
    onBack: () -> Unit,
    onOpenNote: (courseId: String, noteId: String) -> Unit,
) {
    val viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onRetry = viewModel::retry,
        onOpenNote = onOpenNote,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenNote: (courseId: String, noteId: String) -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.search_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    titleContentColor = colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .focusRequester(focusRequester)
                    .testTag("global-search-field"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        color = colors.muted,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.muted,
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.search_clear),
                                tint = colors.muted,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
                colors = noteTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
            )

            when {
                state.loadingIndex -> CenterLoading(stringResource(R.string.search_preparing))
                state.indexError -> ErrorState(
                    title = stringResource(R.string.search_error_title),
                    body = stringResource(R.string.search_error_body),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                state.query.isBlank() -> SearchHint()
                state.searchError -> ErrorState(
                    title = stringResource(R.string.search_error_title),
                    body = stringResource(R.string.search_error_body),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                state.searching && state.results.isEmpty() -> CenterLoading(stringResource(R.string.search_searching))
                state.hasSearched && state.results.isEmpty() -> SearchNoResult(state.query)
                else -> SearchResults(
                    query = state.query,
                    results = state.results,
                    searching = state.searching,
                    onOpenNote = onOpenNote,
                )
            }
        }
    }
}

@Composable
private fun CenterLoading(label: String) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = colorScheme.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    }
}

@Composable
private fun SearchHint() {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            NotebookArt(accent = colorScheme.primary, spine = colors.success)
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, bottom = 4.dp)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.search_hint_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.search_hint_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    }
}

@Composable
private fun SearchNoResult(query: String) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(42.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.search_no_result_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.search_no_result_body, query.trim()),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    }
}

@Composable
private fun SearchResults(
    query: String,
    results: List<SearchResultItem>,
    searching: Boolean,
    onOpenNote: (courseId: String, noteId: String) -> Unit,
) {
    val colors = NoteTheme.colors
    val tokens = remember(query) { searchTokens(query) }
    val grouped = remember(results) { results.groupBy { it.courseId to it.courseName } }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("search-results"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.search_summary,
                        persianCount(results.size),
                        persianCount(grouped.size),
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                    color = colors.muted,
                )
                if (searching) {
                    CircularProgressIndicator(
                        color = colors.muted,
                        strokeWidth = 1.5.dp,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        grouped.forEach { (courseKey, notes) ->
            val courseName = courseKey.second
            val accent = notes.first().courseColor
            item(key = "header-${courseKey.first}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(4.dp, 18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NoteTheme.colors.colorFor(accent)),
                    )
                    Text(
                        text = courseName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.search_course_count, persianCount(notes.size)),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                        color = NoteTheme.colors.muted,
                    )
                }
            }
            items(notes, key = { "${it.courseId}/${it.noteId}" }) { note ->
                SearchResultCard(
                    note = note,
                    tokens = tokens,
                    onClick = { onOpenNote(note.courseId, note.noteId) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    note: SearchResultItem,
    tokens: List<String>,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val accent = colors.colorFor(note.courseColor)
    val title = remember(note.title, tokens) { highlight(note.title, tokens, colorScheme.primary) }
    val snippet = remember(note.snippet, tokens) { highlight(note.snippet, tokens, colorScheme.primary) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search-result-${note.courseId}/${note.noteId}"),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.snippet.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
                        color = colors.muted,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = formatRelativeDate(note.updatedAt),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp).merge(TabularNumbers),
                    color = colors.muted,
                )
            }
        }
    }
}

private fun highlight(
    text: String,
    tokens: List<String>,
    accent: Color,
): AnnotatedString {
    val ranges = highlightRanges(text, tokens)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var cursor = 0
        for (range in ranges) {
            val start = range.start.coerceIn(cursor, text.length)
            val end = range.end.coerceIn(start, text.length)
            if (start > cursor) append(text.substring(cursor, start))
            if (end > start) {
                withStyle(
                    SpanStyle(
                        color = accent,
                        background = accent.copy(alpha = 0.18f),
                        fontWeight = FontWeight.SemiBold,
                    ),
                ) {
                    append(text.substring(start, end))
                }
            }
            cursor = end
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}
