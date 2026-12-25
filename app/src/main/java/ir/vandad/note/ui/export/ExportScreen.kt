package ir.vandad.note.ui.export

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.R
import ir.vandad.note.data.vault.NoteSummary
import ir.vandad.note.export.ExportFormat
import ir.vandad.note.export.ExportedFile
import ir.vandad.note.export.shareExportedFile
import ir.vandad.note.ui.components.EmptyState
import ir.vandad.note.ui.components.ErrorState
import ir.vandad.note.ui.components.NotebookArt
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.TabularNumbers
import ir.vandad.note.util.formatDateTime
import ir.vandad.note.util.persianCount
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExportRoute(
    courseId: String,
    onBack: () -> Unit,
) {
    val viewModel: ExportViewModel = viewModel(
        key = "export_$courseId",
        factory = ExportViewModel.factory(courseId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareFailed = stringResource(R.string.export_share_failed)
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            viewModel.saveTo(uri)
        }
    }

    ExportScreen(
        state = state,
        onBack = onBack,
        onToggleNote = viewModel::toggleNote,
        onToggleAll = viewModel::toggleSelectAll,
        onSelectFormat = viewModel::selectFormat,
        onExport = viewModel::export,
        onRetry = viewModel::refresh,
        onShare = { exported ->
            runCatching { shareExportedFile(context, exported) }
                .onFailure { Toast.makeText(context, shareFailed, Toast.LENGTH_SHORT).show() }
        },
        onSave = { exported ->
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = exported.format.mimeType
                putExtra(Intent.EXTRA_TITLE, exported.displayName)
            }
            runCatching { saveLauncher.launch(intent) }
                .onFailure { Toast.makeText(context, shareFailed, Toast.LENGTH_SHORT).show() }
        },
        onConsumeNotice = viewModel::consumeNotice,
        onDismissResult = viewModel::dismissResult,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    state: ExportUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleNote: (String) -> Unit = {},
    onToggleAll: () -> Unit = {},
    onSelectFormat: (ExportFormat) -> Unit = {},
    onExport: () -> Unit = {},
    onRetry: () -> Unit = {},
    onShare: (ExportedFile) -> Unit = {},
    onSave: (ExportedFile) -> Unit = {},
    onConsumeNotice: () -> Unit = {},
    onDismissResult: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.export_saved)
    val saveFailedMessage = stringResource(R.string.export_save_failed)

    LaunchedEffect(state.notice) {
        when (state.notice) {
            ExportNotice.SAVED -> {
                snackbarHostState.showSnackbar(savedMessage)
                onConsumeNotice()
            }
            ExportNotice.SAVE_FAILED -> {
                snackbarHostState.showSnackbar(saveFailedMessage)
                onConsumeNotice()
            }
            null -> Unit
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.export_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.courseName.isNotBlank()) {
                            Text(
                                text = state.courseName,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    titleContentColor = colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        when {
            state.loading -> Box(
                modifier = contentModifier,
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp),
                )
            }

            state.loadFailed -> Box(
                modifier = contentModifier,
                contentAlignment = Alignment.TopCenter,
            ) {
                ErrorState(
                    title = stringResource(R.string.load_error_title),
                    body = stringResource(R.string.load_error_body),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRetry,
                )
            }

            state.courseMissing -> Box(
                modifier = contentModifier,
                contentAlignment = Alignment.TopCenter,
            ) {
                EmptyState(
                    title = stringResource(R.string.note_missing),
                    body = "",
                    actionLabel = stringResource(R.string.note_missing_action),
                    onAction = onBack,
                    art = { NotebookArt(accent = colorScheme.primary) },
                )
            }

            state.result != null -> ExportResultContent(
                exported = state.result,
                courseName = state.courseName,
                onShare = { onShare(state.result) },
                onSave = { onSave(state.result) },
                onDismissResult = onDismissResult,
                modifier = contentModifier,
            )

            else -> ExportSelectionContent(
                state = state,
                onToggleNote = onToggleNote,
                onToggleAll = onToggleAll,
                onSelectFormat = onSelectFormat,
                onExport = onExport,
                onBack = onBack,
                modifier = contentModifier,
            )
        }
    }
}

@Composable
private fun ExportSelectionContent(
    state: ExportUiState,
    onToggleNote: (String) -> Unit,
    onToggleAll: () -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors

    if (state.notes.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
            EmptyState(
                title = stringResource(R.string.export_no_notes_title),
                body = stringResource(R.string.export_no_notes_body),
                actionLabel = stringResource(R.string.action_back),
                onAction = onBack,
                art = { NotebookArt(accent = colorScheme.primary) },
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.testTag("export-selection"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "intro") {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = stringResource(R.string.export_select_heading),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.export_select_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }

        item(key = "select_all") {
            Surface(
                onClick = onToggleAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export-select-all"),
                shape = RoundedCornerShape(16.dp),
                color = if (state.allSelected) colorScheme.primary.copy(alpha = 0.10f) else colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (state.allSelected) colorScheme.primary.copy(alpha = 0.55f) else colors.border,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.allSelected,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = colorScheme.primary,
                            checkmarkColor = colorScheme.onPrimary,
                            uncheckedColor = colors.muted,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.export_select_all),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                R.string.export_selected_count,
                                persianCount(state.selectedIds.size),
                                persianCount(state.notes.size),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
            }
        }

        items(state.notes, key = { it.id }) { note ->
            ExportNoteCard(
                note = note,
                selected = note.id in state.selectedIds,
                onClick = { onToggleNote(note.id) },
            )
        }

        item(key = "format") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = stringResource(R.string.export_format_section),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FormatCard(
                        selected = state.format == ExportFormat.PDF,
                        icon = Icons.Rounded.PictureAsPdf,
                        label = stringResource(R.string.export_format_pdf),
                        hint = stringResource(R.string.export_format_pdf_hint),
                        tag = "export-format-pdf",
                        onClick = { onSelectFormat(ExportFormat.PDF) },
                        modifier = Modifier.weight(1f),
                    )
                    FormatCard(
                        selected = state.format == ExportFormat.DOCX,
                        icon = Icons.Rounded.Description,
                        label = stringResource(R.string.export_format_docx),
                        hint = stringResource(R.string.export_format_docx_hint),
                        tag = "export-format-docx",
                        onClick = { onSelectFormat(ExportFormat.DOCX) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (state.exportFailed) {
            item(key = "error") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export-error"),
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.40f)),
                ) {
                    Text(
                        text = stringResource(R.string.export_failed),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.error,
                    )
                }
            }
        }

        item(key = "create") {
            Button(
                onClick = onExport,
                enabled = state.selectedIds.isNotEmpty() && !state.exporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(top = 4.dp)
                    .testTag("export-create"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    disabledContainerColor = colorScheme.primary.copy(alpha = 0.28f),
                    disabledContentColor = colorScheme.onPrimary.copy(alpha = 0.55f),
                ),
            ) {
                if (state.exporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.export_creating),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (state.format == ExportFormat.PDF) R.string.export_create_pdf else R.string.export_create_docx,
                        ),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        item(key = "privacy") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.export_privacy),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ExportNoteCard(
    note: NoteSummary,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export-note-${note.id}"),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colorScheme.primary.copy(alpha = 0.09f) else colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) colorScheme.primary.copy(alpha = 0.55f) else colors.border,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = colorScheme.primary,
                    checkmarkColor = colorScheme.onPrimary,
                    uncheckedColor = colors.muted,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.snippet.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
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
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumbers),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FormatCard(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    hint: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        modifier = modifier
            .testTag(tag)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colorScheme.primary.copy(alpha = 0.12f) else colorScheme.surface,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) colorScheme.primary else colors.border,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) colorScheme.primary else colors.muted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) colorScheme.primary else colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
fun ExportResultContent(
    exported: ExportedFile,
    courseName: String,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDismissResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val isPdf = exported.format == ExportFormat.PDF
    val formatLabel = stringResource(if (isPdf) R.string.export_format_pdf else R.string.export_format_docx)
    val meta = stringResource(
        R.string.export_meta,
        formatLabel,
        persianCount(exported.noteCount),
        formatFileSize(exported.sizeBytes),
    )
    val titlePreview = if (exported.noteTitles.isEmpty()) {
        ""
    } else if (exported.noteTitles.size <= 2) {
        exported.noteTitles.joinToString("، ")
    } else {
        exported.noteTitles.take(2).joinToString("، ") + " و " + persianCount(exported.noteTitles.size - 2)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 36.dp)
            .testTag("export-result"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .testTag("export-success"),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = colors.success.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.success.copy(alpha = 0.35f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.export_success_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.export_success_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.primary.copy(alpha = 0.14f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = exported.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                            color = colors.muted,
                        )
                    }
                }
                if (titlePreview.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = titlePreview,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onShare,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("export-share"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.export_share),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("export-save"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
        ) {
            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.export_save),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = onDismissResult,
            modifier = Modifier.testTag("export-again"),
        ) {
            Text(
                text = stringResource(R.string.export_again),
                style = MaterialTheme.typography.labelLarge,
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.export_privacy),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = stringResource(R.string.export_font_note),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return persianDigits(bytes.toString()) + " بایت"
    val kb = bytes / 1024.0
    if (kb < 1024.0) {
        val rounded = if (kb >= 100.0) kb.roundToInt().toString() else String.format(Locale.US, "%.1f", kb).trimEnd('0').trimEnd('.')
        return persianDigits(rounded) + " کیلوبایت"
    }
    val mb = kb / 1024.0
    val rounded = String.format(Locale.US, "%.1f", mb).trimEnd('0').trimEnd('.')
    return persianDigits(rounded) + " مگابایت"
}

private fun persianDigits(value: String): String =
    value.map { ch -> if (ch in '0'..'9') '۰' + (ch - '0') else ch }.joinToString("")
