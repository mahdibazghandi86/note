package ir.vandad.note.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import ir.vandad.note.R
import ir.vandad.note.dictation.DetectedLanguage
import ir.vandad.note.dictation.DictationLanguage
import ir.vandad.note.dictation.DictationPhase
import ir.vandad.note.ui.theme.NoteTheme

/**
 * Compact live-dictation bar shown above the editor toolbar (and keyboard).
 * It shows engine state, the live text, language controls and a stop button.
 */
@Composable
fun DictationPanel(
    phase: DictationPhase,
    language: DictationLanguage,
    detected: DetectedLanguage?,
    partial: String,
    onSelectLanguage: (DictationLanguage) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val isError = phase == DictationPhase.ERROR
    val statusText = when (phase) {
        DictationPhase.LOADING -> stringResource(R.string.dictation_preparing)
        DictationPhase.LISTENING -> stringResource(R.string.dictation_listening)
        DictationPhase.STOPPING -> stringResource(R.string.dictation_stopping)
        DictationPhase.ERROR -> stringResource(R.string.dictation_error_title)
        DictationPhase.IDLE -> stringResource(R.string.fmt_dictate)
    }
    val hintText = when {
        isError -> stringResource(R.string.dictation_error)
        partial.isNotBlank() -> partial
        else -> stringResource(R.string.dictation_hint)
    }
    val accent = if (isError) colorScheme.error else colorScheme.primary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dictation-panel"),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    when (phase) {
                        DictationPhase.LOADING, DictationPhase.STOPPING -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = accent,
                            strokeWidth = 2.dp,
                        )

                        DictationPhase.ERROR -> Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(19.dp),
                        )

                        else -> Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (phase == DictationPhase.LISTENING) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.success),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dictation-status"),
                        )
                    }
                    val detectedText = if (phase == DictationPhase.LISTENING && detected == null) {
                        stringResource(R.string.dictation_local_only)
                    } else {
                        ""
                    }
                    if (detectedText.isNotBlank()) {
                        Text(
                            text = detectedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dictation-detected"),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onStop,
                    enabled = phase != DictationPhase.STOPPING && phase != DictationPhase.IDLE,
                    modifier = Modifier.testTag("dictation-stop"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isError) colorScheme.error else colorScheme.primary,
                        contentColor = if (isError) colorScheme.onError else colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Rounded.Close else Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(if (isError) R.string.dictation_close else R.string.dictation_stop),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            Text(
                text = hintText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) colorScheme.error else if (partial.isNotBlank()) colorScheme.onSurface else colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dictation-partial"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.dictation_language),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                LanguageChip(
                    label = stringResource(R.string.dictation_lang_auto),
                    selected = language == DictationLanguage.AUTO,
                    tag = "dictation-lang-auto",
                    onClick = { onSelectLanguage(DictationLanguage.AUTO) },
                )
                LanguageChip(
                    label = stringResource(R.string.dictation_lang_fa),
                    selected = language == DictationLanguage.PERSIAN,
                    tag = "dictation-lang-fa",
                    onClick = { onSelectLanguage(DictationLanguage.PERSIAN) },
                )
                LanguageChip(
                    label = stringResource(R.string.dictation_lang_en),
                    selected = language == DictationLanguage.ENGLISH,
                    tag = "dictation-lang-en",
                    onClick = { onSelectLanguage(DictationLanguage.ENGLISH) },
                )
                Spacer(Modifier.weight(1f))
                if (partial.isNotBlank() && detected != null) {
                    Text(
                        text = stringResource(
                            if (detected == DetectedLanguage.PERSIAN) R.string.dictation_detected_fa else R.string.dictation_detected_en,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1,
                        modifier = Modifier.testTag("dictation-detected-row"),
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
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
            color = if (selected) colorScheme.primary else colors.muted,
            maxLines = 1,
        )
    }
}
