package ir.vandad.note.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.voice.Media3VoicePlayback
import ir.vandad.note.ui.voice.VoicePlaybackFactory
import kotlinx.coroutines.delay

/**
 * Rendered view of one unfocused voice block: a local player with play/pause,
 * progress bar, current and total time, rename, replace, delete with a
 * confirmation dialog, and raw markdown editing. The audio is read only from
 * the course assets folder; nothing is streamed.
 */
@Composable
internal fun NoteVoiceBlockView(
    voice: NoteVoiceBlock,
    tag: String,
    loadVoice: suspend (String) -> NoteVoiceData?,
    playbackFactory: VoicePlaybackFactory?,
    onEdit: () -> Unit,
    onRename: (String) -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val context = LocalContext.current
    val currentLoader by rememberUpdatedState(loadVoice)
    var data by remember(voice.path) { mutableStateOf<NoteVoiceData?>(null) }
    var loading by remember(voice.path) { mutableStateOf(true) }
    var showRename by remember(voice.path) { mutableStateOf(false) }
    var renameText by remember(voice.path) { mutableStateOf(voice.label) }
    var showDeleteConfirm by remember(voice.path) { mutableStateOf(false) }

    LaunchedEffect(voice.path) {
        loading = true
        data = runCatching { currentLoader(voice.path) }.getOrNull()
        loading = false
    }

    val playback = remember(voice.path) {
        playbackFactory?.create() ?: Media3VoicePlayback(context)
    }
    DisposableEffect(playback) {
        onDispose { playback.release() }
    }
    LaunchedEffect(data?.file?.absolutePath) {
        val file = data?.file
        if (file != null) {
            runCatching { playback.setSource(file) }
        }
    }

    var isPlaying by remember(voice.path) { mutableStateOf(false) }
    var positionMs by remember(voice.path) { mutableLongStateOf(0L) }
    var ended by remember(voice.path) { mutableStateOf(false) }

    LaunchedEffect(isPlaying, playback) {
        while (isPlaying) {
            positionMs = playback.positionMs
            if (playback.isEnded) {
                val total = maxOf(data?.durationMs ?: 0L, playback.durationMs)
                positionMs = total
                ended = true
                isPlaying = false
                break
            }
            delay(80L)
        }
    }

    val editLabel = stringResource(R.string.editor_edit_block)
    val playLabel = stringResource(R.string.voice_play)
    val pauseLabel = stringResource(R.string.voice_pause)
    val missingLabel = stringResource(R.string.note_voice_missing)
    val replaceLabel = stringResource(R.string.voice_replace)
    val deleteLabel = stringResource(R.string.voice_delete)
    val renameLabel = stringResource(R.string.voice_rename)
    val rawEditLabel = stringResource(R.string.voice_edit_raw)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("note-voice-${voice.path}"),
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.border),
    ) {
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .testTag("$tag-loading"),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp),
                )
            }

            data == null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .testTag("$tag-missing"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = missingLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                Text(
                    text = voice.path,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag(tag),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = editLabel,
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = rawEditLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("$tag-delete"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = deleteLabel,
                            tint = colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            else -> {
                val loaded = data
                val totalMs = maxOf(loaded?.durationMs ?: 0L, playback.durationMs)
                val progress = if (totalMs > 0L) {
                    (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val title = voice.label.ifBlank { stringResource(R.string.voice_block_title) }
                val togglePlay = {
                    if (isPlaying) {
                        playback.pause()
                        positionMs = playback.positionMs
                        isPlaying = false
                    } else {
                        if (ended || (totalMs > 0L && positionMs >= totalMs)) {
                            playback.seekTo(0L)
                            positionMs = 0L
                            ended = false
                        }
                        playback.play()
                        isPlaying = true
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = togglePlay,
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.16f),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("$tag-play"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) pauseLabel else playLabel,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = onEdit)
                                        .testTag("$tag-title"),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = formatVoiceTime(positionMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 0.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.testTag("$tag-position"),
                                )
                                Text(
                                    text = " / ",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                                    color = colors.muted,
                                )
                                Text(
                                    text = formatVoiceTime(totalMs),
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                                    color = colors.muted,
                                    modifier = Modifier.testTag("$tag-duration"),
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .testTag("$tag-progress"),
                                color = colorScheme.primary,
                                trackColor = colors.border,
                            )
                        }
                    }
                    if (showRename) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                ) {
                                    if (renameText.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.voice_rename_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted,
                                        )
                                    }
                                    BasicTextField(
                                        value = renameText,
                                        onValueChange = { input ->
                                            if (input.length <= 40 && !input.contains('\n')) renameText = input
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("$tag-rename-field"),
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = colorScheme.onSurface,
                                            textDirection = TextDirection.Rtl,
                                            textAlign = TextAlign.Start,
                                        ),
                                        cursorBrush = SolidColor(colorScheme.primary),
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    showRename = false
                                    onRename(sanitizeVoiceLabel(renameText))
                                },
                                modifier = Modifier.testTag("$tag-rename-save"),
                            ) {
                                Text(
                                    text = stringResource(R.string.voice_rename_save),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colorScheme.primary,
                                )
                            }
                            TextButton(
                                onClick = { showRename = false },
                                modifier = Modifier.testTag("$tag-rename-cancel"),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_cancel),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.muted,
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.voice_rename_note),
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                            color = colors.muted,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    renameText = voice.label
                                    showRename = true
                                },
                                modifier = Modifier.testTag("$tag-rename"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = colors.muted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = renameLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.muted,
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    if (isPlaying) {
                                        playback.pause()
                                        positionMs = playback.positionMs
                                        isPlaying = false
                                    }
                                    onReplace()
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("$tag-replace"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = replaceLabel,
                                    tint = colors.muted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("$tag-delete"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = deleteLabel,
                                    tint = colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        VoiceDeleteDialog(
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                if (isPlaying) {
                    playback.pause()
                    isPlaying = false
                }
                onDelete()
            },
        )
    }
}

/** Confirmation before deleting a voice block from the note. */
@Composable
private fun VoiceDeleteDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
                .testTag("voice-delete-dialog"),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.voice_delete_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.voice_delete_body),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
                    color = colors.muted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("voice-delete-cancel"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.muted,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError,
                        ),
                        modifier = Modifier.testTag("voice-delete-confirm"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}
