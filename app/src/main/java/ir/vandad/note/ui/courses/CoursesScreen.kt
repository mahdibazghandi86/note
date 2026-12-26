package ir.vandad.note.ui.courses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.NoteApplication
import ir.vandad.note.R
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.data.vault.Course
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.ui.components.ConfirmDeleteDialog
import ir.vandad.note.ui.components.EmptyState
import ir.vandad.note.ui.components.ErrorState
import ir.vandad.note.ui.components.MonogramTile
import ir.vandad.note.ui.components.NoteTopBar
import ir.vandad.note.ui.components.NotebookArt
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.TabularNumbers
import ir.vandad.note.ui.theme.colorFor
import ir.vandad.note.util.formatRelativeDate
import ir.vandad.note.util.persianCount

@Composable
fun CoursesRoute(
    onOpenCourse: (Course) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as NoteApplication
    val viewModel: CoursesViewModel = viewModel(factory = CoursesViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by app.settings.themeMode.collectAsStateWithLifecycle()
    val vaultRevision by app.vault.revision.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Reload immediately after a backup restore replaces the vault.
    LaunchedEffect(vaultRevision) {
        if (vaultRevision > 0) viewModel.refresh()
    }

    // Refresh the list when coming back from a course (note counts and dates change).
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CoursesScreen(
        state = state,
        themeMode = themeMode,
        onThemeChange = app.settings::setThemeMode,
        onCreateCourse = viewModel::createCourse,
        onDeleteCourse = viewModel::deleteCourse,
        onOpenCourse = onOpenCourse,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onRetry = viewModel::refresh,
    )
}

@Composable
fun CoursesScreen(
    state: CoursesUiState,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onCreateCourse: (String, CourseColor) -> Unit,
    onDeleteCourse: (Course) -> Unit,
    onOpenCourse: (Course) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    var showNewCourse by rememberSaveable { mutableStateOf(false) }
    var courseToDelete by remember { mutableStateOf<Course?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        topBar = {
            NoteTopBar(
                themeMode = themeMode,
                onThemeChange = onThemeChange,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewCourse = true },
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
                        text = stringResource(R.string.course_new),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                CoursesHeader(
                    totalCourses = state.courses.size,
                    totalNotes = state.courses.sumOf { it.noteCount },
                )
            }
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

                state.loadError && state.courses.isEmpty() -> item(key = "error") {
                    ErrorState(
                        title = stringResource(R.string.load_error_title),
                        body = stringResource(R.string.load_error_body),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = onRetry,
                    )
                }

                state.courses.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        title = stringResource(R.string.courses_empty_title),
                        body = stringResource(R.string.courses_empty_body),
                        actionLabel = stringResource(R.string.courses_empty_action),
                        onAction = { showNewCourse = true },
                        art = { NotebookArt() },
                    )
                }

                else -> items(state.courses, key = { it.id }) { course ->
                    CourseCard(
                        course = course,
                        onClick = { onOpenCourse(course) },
                        onDelete = { courseToDelete = course },
                    )
                }
            }
        }
    }

    if (showNewCourse) {
        NewCourseDialog(
            existingNames = state.courses.map { it.name },
            onDismiss = { showNewCourse = false },
            onCreate = { name, color ->
                showNewCourse = false
                onCreateCourse(name, color)
            },
        )
    }

    courseToDelete?.let { course ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_course_title),
            body = stringResource(R.string.delete_course_body, course.name),
            onConfirm = {
                courseToDelete = null
                onDeleteCourse(course)
            },
            onDismiss = { courseToDelete = null },
        )
    }
}

@Composable
private fun CoursesHeader(totalCourses: Int, totalNotes: Int) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(modifier = Modifier.padding(top = 10.dp, bottom = 14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.success),
            )
            Text(
                text = stringResource(R.string.courses_eyebrow),
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.9.sp),
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.courses_title),
            style = MaterialTheme.typography.displaySmall,
            color = colorScheme.onBackground,
        )
        if (totalCourses > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (totalNotes > 0) {
                    stringResource(
                        R.string.courses_summary,
                        persianCount(totalCourses),
                        persianCount(totalNotes),
                    )
                } else {
                    stringResource(R.string.courses_summary_no_notes, persianCount(totalCourses))
                },
                style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers),
                color = colors.muted,
            )
        }
    }
}

/** A course card that looks like a notebook cover: colored spine, monogram, name and count. */
@Composable
private fun CourseCard(
    course: Course,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val accent = colors.colorFor(course.color)
    val countLabel = if (course.noteCount == 0) {
        stringResource(R.string.course_no_notes)
    } else {
        stringResource(R.string.course_notes_count, persianCount(course.noteCount))
    }
    val meta = course.lastEditedAt?.let { "$countLabel · ${formatRelativeDate(it)}" } ?: countLabel
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 4.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonogramTile(name = course.name, accent = accent, size = 50.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onSurface,
                        maxLines = 1,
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
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.course_options),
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
}
