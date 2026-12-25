package ir.vandad.note.ui.course

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.vandad.note.R
import ir.vandad.note.data.vault.VaultNames
import ir.vandad.note.ui.components.MonogramTile
import ir.vandad.note.ui.components.noteTextFieldColors
import ir.vandad.note.ui.theme.NoteTheme

/** True when a note with the same title or the same file name already exists in the course. */
fun isDuplicateNoteTitle(title: String, existingTitles: List<String>): Boolean {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return false
    val candidateFile = VaultNames.sanitize(trimmed, fallback = "جزوه")
    return existingTitles.any { existing ->
        existing.trim().equals(trimmed, ignoreCase = true) ||
            VaultNames.sanitize(existing, fallback = "جزوه") == candidateFile
    }
}

@Composable
fun NewNoteDialog(
    courseName: String,
    accent: Color,
    existingTitles: List<String>,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    var title by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val emptyError = stringResource(R.string.course_empty_error)
    val duplicateError = stringResource(R.string.note_duplicate_error)

    fun submit() {
        val trimmed = title.trim()
        error = when {
            trimmed.isEmpty() -> emptyError
            isDuplicateNoteTitle(trimmed, existingTitles) -> duplicateError
            else -> {
                onCreate(trimmed)
                null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MonogramTile(
                        name = courseName,
                        accent = accent,
                        size = 44.dp,
                        shape = RoundedCornerShape(13.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.note_new),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = courseName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.note_title_label)) },
                    placeholder = { Text(stringResource(R.string.note_title_placeholder)) },
                    singleLine = true,
                    isError = error != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = noteTextFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.error,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = colors.muted,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { submit() },
                        enabled = title.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        ),
                        elevation = null,
                    ) {
                        Text(
                            text = stringResource(R.string.action_create),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
