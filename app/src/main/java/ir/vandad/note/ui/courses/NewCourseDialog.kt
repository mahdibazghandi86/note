package ir.vandad.note.ui.courses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.vandad.note.R
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultNames
import ir.vandad.note.ui.components.MonogramTile
import ir.vandad.note.ui.components.noteTextFieldColors
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.colorFor

@Composable
fun CourseColor.label(): String = when (this) {
    CourseColor.BLUE -> stringResource(R.string.color_blue)
    CourseColor.GREEN -> stringResource(R.string.color_green)
    CourseColor.AMBER -> stringResource(R.string.color_amber)
    CourseColor.VIOLET -> stringResource(R.string.color_violet)
    CourseColor.ROSE -> stringResource(R.string.color_rose)
    CourseColor.TEAL -> stringResource(R.string.color_teal)
}

/** True when the name matches an existing course directly or after file-name cleanup. */
fun isDuplicateCourseName(
    name: String,
    existingNames: List<String>,
    color: CourseColor = CourseColor.BLUE,
): Boolean {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return false
    val candidateFile = VaultNames.sanitize(trimmed, fallback = "درس")
    return existingNames.any { existing ->
        existing.trim().equals(trimmed, ignoreCase = true) ||
            VaultNames.sanitize(existing, fallback = "درس") == candidateFile
    }
}

@Composable
fun NewCourseDialog(
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onCreate: (String, CourseColor) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(CourseColor.BLUE) }
    var error by remember { mutableStateOf<String?>(null) }
    val emptyError = stringResource(R.string.course_empty_error)
    val duplicateError = stringResource(R.string.course_duplicate_error)

    fun submit() {
        val trimmed = name.trim()
        error = when {
            trimmed.isEmpty() -> emptyError
            isDuplicateCourseName(trimmed, existingNames, color) -> duplicateError
            else -> {
                onCreate(trimmed, color)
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
                        name = name.ifBlank { "درس" },
                        accent = colors.colorFor(color),
                        size = 44.dp,
                        shape = RoundedCornerShape(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.course_new),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.course_name_label)) },
                    placeholder = { Text(stringResource(R.string.course_name_placeholder)) },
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
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.course_color_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CourseColor.entries.forEach { entry ->
                        val accent = colors.colorFor(entry)
                        val selected = entry == color
                        val label = entry.label()
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        color = entry
                                        error = null
                                    },
                                )
                                .semantics { contentDescription = label }
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) colorScheme.onSurface else colorScheme.surfaceContainerHigh,
                                    shape = CircleShape,
                                )
                                .padding(7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colorScheme.background,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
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
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = { submit() },
                        enabled = name.isNotBlank(),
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
