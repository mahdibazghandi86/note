package ir.vandad.note.ui.course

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.R
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.ui.components.ConfirmDeleteDialog
import ir.vandad.note.ui.components.EmptyState
import ir.vandad.note.ui.components.ErrorState
import ir.vandad.note.ui.components.MonogramTile
import ir.vandad.note.ui.components.NotebookArt
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.TabularNumbers
import ir.vandad.note.ui.theme.colorFor
import ir.vandad.note.util.formatDateTime
import ir.vandad.note.util.formatRelativeDate
import ir.vandad.note.util.persianCount

@Composable
fun CourseRoute(
    courseId: String,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenExport: () -> Unit = {},
) {
    val viewModel: CourseViewModel = viewModel(
        key = "course_$courseId",
        factory = CourseViewModel.factory(courseId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh when coming back from a note editor (title snippet and edit time change).
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CourseScreen(
        state = state,
        onBack = onBack,
        onCreateNote = viewModel::createNote,
        onDeleteNote = viewModel::deleteNote,
        onDeleteCourse = { viewModel.deleteCourse(onDeleted = onBack) },
        onOpenNote = onOpenNote,
        onRetry = viewModel::refresh,
        onOpenExport = onOpenExport,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseScreen(
    state: CourseUiState,
    onBack: () -> Unit,
    onCreateNote: (String, (ir.vandad.note.data.vault.Note) -> Unit) -> Unit,
    onDeleteNote: (NoteSummary) -> Unit,
    onDeleteCourse: () -> Unit,
    onOpenNote: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    onOpenExport: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val course = state.course
    val accent = colors.colorFor(course?.color ?: ir.vandad.note.data.vault.CourseColor.BLUE)
    var showNewNote by rememberSaveable { mutableStateOf(false) }
    var noteToDelete by remember { mutableStateOf<NoteSummary?>(null) }
    var confirmDeleteCourse by remember { mutableStateOf(false) }
    var courseMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = course?.name ?: "",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    if (course != null) {
                        Box {
                            IconButton(onClick = { courseMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.course_options),
                                    tint = colors.muted,
                                )
                            }
                            DropdownMenu(
                                expanded = courseMenuExpanded,
                                onDismissRequest = { courseMenuExpanded = false },
                                containerColor = colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.export_menu),
                                            color = colorScheme.onSurface,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.FileDownload,
                                            contentDescription = null,
                                            tint = colors.muted,
                                        )
                                    },
                                    onClick = {
                                        courseMenuExpanded = false
                                        onOpenExport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.action_delete),
                                            color = colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        courseMenuExpanded = false
                                        confirmDeleteCourse = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    titleContentColor = colorScheme.onSurface,
                ),
            )
        },
        floatingActionButton = {
            if (course != null) {
                ExtendedFloatingActionButton(
                    onClick = { showNewNote = true },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                    ),
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = {
                        Text(
                            text = stringResource(R.string.note_new),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                state.loading -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                state.loadError -> item(key = "error") {
                    ErrorState(
                        title = stringResource(R.string.load_error_title),
                        body = stringResource(R.string.load_error_body),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = onRetry,
                    )
                }

                course == null -> item(key = "missing") {
                    EmptyState(
                        title = stringResource(R.string.note_missing),
                        body = "",
                        actionLabel = stringResource(R.string.note_missing_action),
                        onAction = onBack,
                        art = { NotebookArt(accent = colorScheme.primary) },
                    )
                }

                else -> {
                    item(key = "banner") { CourseBanner(course) }
                    item(key = "export") {
                        Surface(
                            onClick = onOpenExport,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("course-export"),
                            shape = RoundedCornerShape(14.dp),
                            color = accent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileDownload,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.export_menu),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    if (state.notes.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(
                                title = stringResource(R.string.note_empty_title),
                                body = stringResource(R.string.note_empty_body),
                                actionLabel = stringResource(R.string.note_empty_action),
                                onAction = { showNewNote = true },
                                art = { NotebookArt(accent = accent, spine = accent.copy(alpha = 0.75f)) },
                            )
                        }
                    } else {
                        items(state.notes, key = { it.id }) { note ->
                            NoteRow(
                                note = note,
                                accent = accent,
                                onClick = { onOpenNote(note.id) },
                                onDelete = { noteToDelete = note },
                            )
                        }
                    }
                }
            }
        }
    }

    val currentCourse = course
    if (showNewNote && currentCourse != null) {
        NewNoteDialog(
            courseName = currentCourse.name,
            accent = accent,
            existingTitles = state.notes.map { it.title },
            onDismiss = { showNewNote = false },
            onCreate = { title ->
                showNewNote = false
                onCreateNote(title) { note -> onOpenNote(note.id) }
            },
        )
    }

    noteToDelete?.let { note ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_note_title),
            body = stringResource(R.string.delete_note_body, note.title),
            onConfirm = {
                noteToDelete = null
                onDeleteNote(note)
            },
            onDismiss = { noteToDelete = null },
        )
    }

    if (confirmDeleteCourse && currentCourse != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_course_title),
            body = stringResource(R.string.delete_course_body, currentCourse.name),
            onConfirm = {
                confirmDeleteCourse = false
                onDeleteCourse()
            },
            onDismiss = { confirmDeleteCourse = false },
        )
    }
}

@Composable
private fun CourseBanner(course: Course) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val accent = colors.colorFor(course.color)
    val countLabel = if (course.noteCount == 0) {
        stringResource(R.string.course_no_notes)
    } else {
        stringResource(R.string.course_notes_count, persianCount(course.noteCount))
    }
    val meta = course.lastEditedAt?.let { "$countLabel · ${formatRelativeDate(it)}" } ?: countLabel

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonogramTile(
                name = course.name,
                accent = accent,
                size = 56.dp,
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NoteRow(
    note: NoteSummary,
    accent: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.snippet.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = note.snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatDateTime(note.updatedAt),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.note_options),
                        tint = colors.muted,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
