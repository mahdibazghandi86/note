package ir.vandad.note.ui.ocr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.vandad.note.R
import ir.vandad.note.ocr.OcrJobState
import ir.vandad.note.ocr.OcrLanguage
import ir.vandad.note.ocr.OcrScript
import ir.vandad.note.ocr.OcrStage
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.util.persianCount
import kotlin.math.roundToInt

/**
 * Full-screen OCR page shown over the editor: progress and cancel while the
 * models run, then an editable preview of the extracted text and an insert
 * button that puts the edited text at the note caret.
 */
@Composable
fun OcrPreviewDialog(
    state: OcrJobState,
    language: OcrLanguage,
    onLanguageChange: (OcrLanguage) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit,
    image: ImageBitmap? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        OcrPreviewContent(
            state = state,
            language = language,
            image = image,
            onLanguageChange = onLanguageChange,
            onCancel = onCancel,
            onRetry = onRetry,
            onInsert = onInsert,
            onDismiss = onDismiss,
        )
    }
}

/** The OCR page without its Dialog window, so tests/screenshots can render it directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrPreviewContent(
    state: OcrJobState,
    language: OcrLanguage,
    onLanguageChange: (OcrLanguage) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    image: ImageBitmap? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val working = state as? OcrJobState.Working
    val done = state as? OcrJobState.Done
    val failed = state as? OcrJobState.Failed
    val cancelled = state is OcrJobState.Cancelled
    val languageLocked = working != null
    var editedText by remember(done?.text) { mutableStateOf(done?.text.orEmpty()) }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("ocr-dialog"),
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
                            modifier = Modifier.testTag("ocr-close"),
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
                            text = stringResource(R.string.ocr_dialog_title),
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
                    text = stringResource(R.string.ocr_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )

                if (image != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .testTag("ocr-image-preview"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF070707),
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Image(
                            bitmap = image,
                            contentDescription = stringResource(R.string.ocr_image_preview_desc),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ocr_language),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    OcrLanguageChip(
                        label = stringResource(R.string.dictation_lang_auto),
                        selected = language == OcrLanguage.AUTO,
                        enabled = !languageLocked,
                        tag = "ocr-lang-auto",
                        onClick = { onLanguageChange(OcrLanguage.AUTO) },
                    )
                    OcrLanguageChip(
                        label = stringResource(R.string.dictation_lang_fa),
                        selected = language == OcrLanguage.PERSIAN,
                        enabled = !languageLocked,
                        tag = "ocr-lang-fa",
                        onClick = { onLanguageChange(OcrLanguage.PERSIAN) },
                    )
                    OcrLanguageChip(
                        label = stringResource(R.string.dictation_lang_en),
                        selected = language == OcrLanguage.ENGLISH,
                        enabled = !languageLocked,
                        tag = "ocr-lang-en",
                        onClick = { onLanguageChange(OcrLanguage.ENGLISH) },
                    )
                }

                if (working != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr-progress-card"),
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
                                    text = ocrStatusText(working),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ocr-status"),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.ocr_percent,
                                        persianCount((working.progress * 100f).roundToInt().coerceIn(0, 100)),
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.primary,
                                    modifier = Modifier.testTag("ocr-percent"),
                                )
                            }
                            LinearProgressIndicator(
                                progress = { working.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .testTag("ocr-progress"),
                                color = colorScheme.primary,
                                trackColor = colors.border,
                            )
                            OutlinedButton(
                                onClick = onCancel,
                                enabled = !working.cancelling,
                                modifier = Modifier.testTag("ocr-cancel"),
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
                                        stringResource(R.string.ocr_status_cancelling)
                                    } else {
                                        stringResource(R.string.ocr_cancel)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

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
                                modifier = Modifier.testTag("ocr-error"),
                            )
                        }
                    }
                }

                if (cancelled) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surface,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_cancelled),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            modifier = Modifier
                                .padding(14.dp)
                                .testTag("ocr-cancelled"),
                        )
                    }
                }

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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.ocr_result_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = scriptLabel(done.script),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("ocr-detected"),
                                )
                            }
                            BasicTextField(
                                value = editedText,
                                onValueChange = { editedText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp)
                                    .testTag("ocr-result-field"),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = colorScheme.onSurface,
                                    lineHeight = 28.sp,
                                ),
                                cursorBrush = SolidColor(colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colorScheme.surfaceContainerLow)
                                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                    ) {
                                        if (editedText.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.ocr_result_empty),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.muted,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            Text(
                                text = stringResource(R.string.ocr_result_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    }
                    Button(
                        onClick = { onInsert(editedText) },
                        enabled = editedText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr-insert"),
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
                            text = stringResource(R.string.ocr_insert),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr-retry"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ocr_retry),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr-discard"),
                    ) {
                        Text(text = stringResource(R.string.ocr_close), color = colors.muted)
                    }
                } else if (working == null) {
                    if (failed != null || cancelled) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ocr-retry"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = stringResource(R.string.ocr_retry),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ocr-dismiss"),
                        ) {
                            Text(text = stringResource(R.string.ocr_close), color = colors.muted)
                        }
                    }
                }

                HorizontalDivider(color = colors.border, thickness = 1.dp)
                Text(
                    text = stringResource(R.string.ocr_offline_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun ocrStatusText(state: OcrJobState.Working): String = when {
    state.cancelling -> stringResource(R.string.ocr_status_cancelling)
    state.stage == OcrStage.PREPARING -> stringResource(R.string.ocr_status_preparing)
    state.stage == OcrStage.LOADING_MODELS -> stringResource(R.string.ocr_status_loading)
    state.stage == OcrStage.DETECTING -> stringResource(R.string.ocr_status_detecting)
    state.boxCount > 0 -> stringResource(
        R.string.ocr_status_recognizing_count,
        persianCount(state.boxIndex),
        persianCount(state.boxCount),
    )
    else -> stringResource(R.string.ocr_status_recognizing)
}

@Composable
private fun scriptLabel(script: OcrScript): String = when (script) {
    OcrScript.PERSIAN -> stringResource(R.string.ocr_detected_fa)
    OcrScript.ENGLISH -> stringResource(R.string.ocr_detected_en)
    OcrScript.MIXED -> stringResource(R.string.ocr_detected_mixed)
    OcrScript.UNKNOWN -> stringResource(R.string.ocr_detected_unknown)
}

@Composable
private fun OcrLanguageChip(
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
