package ir.vandad.note.ui.whisper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.util.persianCount
import ir.vandad.note.whisper.WhisperJobState
import ir.vandad.note.whisper.WhisperLanguage
import ir.vandad.note.whisper.WhisperModelInfo
import ir.vandad.note.whisper.WhisperStage
import ir.vandad.note.whisper.formatFileSizePersian
import kotlin.math.roundToInt

/**
 * Full-screen conversion page shown over the editor. It picks an audio file with
 * SAF, starts whisper.cpp in the background service, shows progress/cancel and
 * previews the transcript before the user inserts it at the caret.
 */
@Composable
fun WhisperConvertDialog(
    state: WhisperJobState,
    model: WhisperModelInfo?,
    selectedAudioName: String?,
    selectedAudioSize: Long?,
    language: WhisperLanguage,
    onLanguageChange: (WhisperLanguage) -> Unit,
    onPickAudio: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        WhisperConvertContent(
            state = state,
            model = model,
            selectedAudioName = selectedAudioName,
            selectedAudioSize = selectedAudioSize,
            language = language,
            onLanguageChange = onLanguageChange,
            onPickAudio = onPickAudio,
            onStart = onStart,
            onCancel = onCancel,
            onInsert = onInsert,
            onDismiss = onDismiss,
        )
    }
}

/** The conversion page without its Dialog window, so tests/screenshots can render it directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhisperConvertContent(
    state: WhisperJobState,
    model: WhisperModelInfo?,
    selectedAudioName: String?,
    selectedAudioSize: Long?,
    language: WhisperLanguage,
    onLanguageChange: (WhisperLanguage) -> Unit,
    onPickAudio: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val working = state as? WhisperJobState.Working
    val done = state as? WhisperJobState.Done
    val failed = state as? WhisperJobState.Failed
    val cancelling = state is WhisperJobState.Cancelled
    val displayLanguage = when (state) {
        is WhisperJobState.Working -> state.language
        is WhisperJobState.Done -> state.language
        else -> language
    }
    val languageLocked = working != null || done != null

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("whisper-dialog"),
            color = colorScheme.background,
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("whisper-close"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = colorScheme.onSurface,
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(R.string.whisper_convert_title),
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
                        .consumeWindowInsets(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp)
                        .padding(top = 6.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.whisper_convert_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )

                    // Model status card.
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("whisper-model-card"),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surface,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (model != null) colorScheme.primary.copy(alpha = 0.14f)
                                        else colors.muted.copy(alpha = 0.14f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = if (model != null) colorScheme.primary else colors.muted,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (model != null) {
                                        stringResource(R.string.whisper_model_installed)
                                    } else {
                                        stringResource(R.string.whisper_model_not_installed)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (model != null) colors.success else colorScheme.onSurface,
                                    modifier = Modifier.testTag("whisper-dialog-model-status"),
                                )
                                if (model != null) {
                                    Text(
                                        text = "${model.name} · ${formatFileSizePersian(model.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.whisper_model_missing_in_convert),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted,
                                        modifier = Modifier.testTag("whisper-model-missing"),
                                    )
                                }
                            }
                        }
                    }

                    // Audio file picker card.
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surface,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.whisper_audio_selected),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colorScheme.onSurface,
                            )
                            val shownAudioName = when (state) {
                                is WhisperJobState.Working -> state.audioName
                                is WhisperJobState.Done -> state.audioName
                                is WhisperJobState.Failed -> state.audioName
                                is WhisperJobState.Cancelled -> state.audioName
                                WhisperJobState.Idle -> selectedAudioName
                            }
                            if (shownAudioName != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    val shownSize = if (working != null || done != null || failed != null || cancelling) {
                                        null
                                    } else {
                                        selectedAudioSize
                                    }
                                    Text(
                                        text = if (shownSize != null && shownSize > 0L) {
                                            "$shownAudioName · ${formatFileSizePersian(shownSize)}"
                                        } else {
                                            shownAudioName
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("whisper-audio-name"),
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.whisper_no_audio),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                    modifier = Modifier.testTag("whisper-audio-empty"),
                                )
                            }
                            OutlinedButton(
                                onClick = onPickAudio,
                                enabled = !languageLocked,
                                modifier = Modifier.testTag("whisper-pick-audio"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.whisper_pick_audio),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }

                    // Language chips.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.whisper_language),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                        WhisperLanguageChip(
                            label = stringResource(R.string.dictation_lang_auto),
                            selected = displayLanguage == WhisperLanguage.AUTO,
                            enabled = !languageLocked,
                            tag = "whisper-lang-auto",
                            onClick = { onLanguageChange(WhisperLanguage.AUTO) },
                        )
                        WhisperLanguageChip(
                            label = stringResource(R.string.dictation_lang_fa),
                            selected = displayLanguage == WhisperLanguage.PERSIAN,
                            enabled = !languageLocked,
                            tag = "whisper-lang-fa",
                            onClick = { onLanguageChange(WhisperLanguage.PERSIAN) },
                        )
                        WhisperLanguageChip(
                            label = stringResource(R.string.dictation_lang_en),
                            selected = displayLanguage == WhisperLanguage.ENGLISH,
                            enabled = !languageLocked,
                            tag = "whisper-lang-en",
                            onClick = { onLanguageChange(WhisperLanguage.ENGLISH) },
                        )
                    }

                    // Live progress.
                    if (working != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = workingStatusText(working),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("whisper-status"),
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.whisper_percent,
                                            persianCount((working.progress * 100f).roundToInt().coerceIn(0, 100)),
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colorScheme.primary,
                                        modifier = Modifier.testTag("whisper-percent"),
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { working.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .testTag("whisper-progress"),
                                    color = colorScheme.primary,
                                    trackColor = colors.border,
                                )
                                Text(
                                    text = stringResource(R.string.whisper_background_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                                OutlinedButton(
                                    onClick = onCancel,
                                    enabled = !working.cancelling,
                                    modifier = Modifier.testTag("whisper-cancel"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (working.cancelling) {
                                            stringResource(R.string.whisper_status_cancelling)
                                        } else {
                                            stringResource(R.string.whisper_cancel)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }

                    // Error card.
                    if (failed != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.error.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = colorScheme.error,
                                    modifier = Modifier.size(21.dp),
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    text = failed.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.error,
                                    modifier = Modifier.testTag("whisper-error"),
                                )
                            }
                        }
                    }

                    if (cancelling) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = stringResource(R.string.whisper_cancelled),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .testTag("whisper-cancelled"),
                            )
                        }
                    }

                    // Preview and confirmation.
                    if (done != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.whisper_result_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                )
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, colors.border),
                                ) {
                                    Text(
                                        text = done.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurface,
                                        modifier = Modifier
                                            .heightIn(max = 260.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp)
                                            .testTag("whisper-result-text"),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.whisper_result_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                        }
                        Button(
                            onClick = { onInsert(done.text) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whisper-insert"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = stringResource(R.string.whisper_insert),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whisper-discard"),
                        ) {
                            Text(
                                text = stringResource(R.string.whisper_close),
                                color = colors.muted,
                            )
                        }
                    } else if (working == null) {
                        // Start / retry action.
                        if (model == null) {
                            Text(
                                text = stringResource(R.string.whisper_model_missing_in_convert),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                modifier = Modifier.testTag("whisper-start-model-missing"),
                            )
                        }
                        Button(
                            onClick = onStart,
                            enabled = model != null && selectedAudioName != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whisper-start"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (failed != null || cancelling) R.string.whisper_retry else R.string.whisper_start,
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                        if (failed != null || cancelling) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("whisper-dismiss"),
                            ) {
                                Text(
                                    text = stringResource(R.string.whisper_close),
                                    color = colors.muted,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                    Text(
                        text = stringResource(R.string.settings_whisper_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
}

@Composable
private fun workingStatusText(state: WhisperJobState.Working): String = when {
    state.cancelling -> stringResource(R.string.whisper_status_cancelling)
    state.stage == WhisperStage.COPYING -> stringResource(R.string.whisper_status_copying)
    state.stage == WhisperStage.DECODING -> stringResource(R.string.whisper_status_decoding)
    state.stage == WhisperStage.LOADING_MODEL -> stringResource(R.string.whisper_status_loading_model)
    else -> stringResource(
        R.string.whisper_status_transcribing,
        persianCount(state.chunkIndex),
        persianCount(state.chunkCount),
    )
}

@Composable
private fun WhisperLanguageChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(50),
        color = if (selected) colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) colorScheme.primary else colors.border),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = when {
                !enabled -> colors.muted.copy(alpha = 0.6f)
                selected -> colorScheme.primary
                else -> colors.muted
            },
            maxLines = 1,
        )
    }
}
