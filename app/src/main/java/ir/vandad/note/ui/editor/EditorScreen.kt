package ir.vandad.note.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.util.formatDateTime

@Composable
fun EditorRoute(
    courseId: String,
    noteId: String,
    onBack: () -> Unit,
) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor_${courseId}_$noteId",
        factory = EditorViewModel.factory(courseId, noteId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Save when the app goes to background and when the screen is closed.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.saveNow()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.saveOnExit()
        }
    }

    EditorScreen(
        state = state,
        onBack = onBack,
        onTextChange = viewModel::onTextChange,
        onSave = viewModel::saveNow,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    var editorValue by remember(state.title) { mutableStateOf<TextFieldValue?>(null) }
    var focusToken by remember { mutableStateOf(0) }
    var focusRequest by remember { mutableStateOf<EditorFocusRequest?>(null) }
    val placeholder = stringResource(R.string.editor_placeholder)
    val value = editorValue ?: TextFieldValue(state.text, TextRangeAtEnd(state.text))

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onSave()
                            onBack()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.title.ifEmpty { stringResource(R.string.note_new) },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!state.loading && !state.missing) {
                            SaveStatus(state.saveState)
                        }
                    }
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
            when {
                state.loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                state.missing -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.note_missing),
                                style = MaterialTheme.typography.titleLarge,
                                color = colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = onBack,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                ),
                            ) {
                                Text(stringResource(R.string.note_missing_action))
                            }
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.note_meta, formatDateTime(state.updatedAt)),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                            color = colors.muted,
                        )
                        Spacer(Modifier.height(10.dp))
                        ObsidianEditor(
                            value = value,
                            onValueChange = { newValue ->
                                editorValue = newValue
                                onTextChange(newValue.text)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = placeholder,
                            focusRequest = focusRequest,
                        )
                        Spacer(Modifier.height(28.dp))
                    }
                    FormattingBar(
                        onAction = { action ->
                            val current = editorValue ?: TextFieldValue(state.text, TextRangeAtEnd(state.text))
                            val updated = applyMarkup(current, action)
                            editorValue = updated
                            onTextChange(updated.text)
                            focusToken += 1
                            focusRequest = EditorFocusRequest(
                                line = lineIndexAt(updated.text, updated.selection.min),
                                token = focusToken,
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun TextRangeAtEnd(text: String) = androidx.compose.ui.text.TextRange(text.length)

private fun lineIndexAt(text: String, offset: Int): Int {
    val safe = offset.coerceIn(0, text.length)
    var line = 0
    for (index in 0 until safe) {
        if (text[index] == '\n') line++
    }
    return line
}

@Composable
private fun SaveStatus(saveState: SaveState) {
    val colors = NoteTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val text: String
    val tint = when (saveState) {
        SaveState.SAVED -> {
            text = stringResource(R.string.save_saved)
            colors.success
        }

        SaveState.SAVING -> {
            text = stringResource(R.string.save_saving)
            colors.muted
        }

        SaveState.ERROR -> {
            text = stringResource(R.string.save_error)
            colorScheme.error
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Medium),
            color = tint,
        )
    }
}

private data class ToolbarItem(
    val action: MarkupAction,
    val labelRes: Int,
    val icon: ImageVector,
)

private val toolbarItems = listOf(
    ToolbarItem(MarkupAction.HEADING, R.string.fmt_heading, Icons.Rounded.Title),
    ToolbarItem(MarkupAction.BOLD, R.string.fmt_bold, Icons.Rounded.FormatBold),
    ToolbarItem(MarkupAction.ITALIC, R.string.fmt_italic, Icons.Rounded.FormatItalic),
    ToolbarItem(MarkupAction.LIST, R.string.fmt_list, Icons.Rounded.FormatListBulleted),
    ToolbarItem(MarkupAction.CHECKBOX, R.string.fmt_checklist, Icons.Rounded.Checklist),
    ToolbarItem(MarkupAction.QUOTE, R.string.fmt_quote, Icons.Rounded.FormatQuote),
    ToolbarItem(MarkupAction.CODE, R.string.fmt_code, Icons.Rounded.Code),
    ToolbarItem(MarkupAction.FORMULA, R.string.fmt_formula, Icons.Rounded.Functions),
    ToolbarItem(MarkupAction.TABLE, R.string.fmt_table, Icons.Rounded.TableChart),
)

@Composable
private fun FormattingBar(
    onAction: (MarkupAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
    ) {
        Column {
            HorizontalDivider(color = colors.border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                toolbarItems.forEach { item ->
                    FormattingButton(item = item, onClick = { onAction(item.action) })
                }
            }
        }
    }
}

@Composable
private fun FormattingButton(item: ToolbarItem, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(item.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurface,
        )
    }
}
