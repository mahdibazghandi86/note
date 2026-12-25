package ir.vandad.note.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.vandad.note.R
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.util.monogramOf

/** Text field colors shared by all dialogs. */
@Composable
fun noteTextFieldColors(): TextFieldColors {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        focusedContainerColor = colorScheme.surfaceContainerLow,
        unfocusedContainerColor = colorScheme.surfaceContainerLow,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colors.border,
        cursorColor = colorScheme.primary,
        focusedLabelColor = colorScheme.primary,
        unfocusedLabelColor = colors.muted,
        errorBorderColor = colorScheme.error,
        errorLabelColor = colorScheme.error,
        errorCursorColor = colorScheme.error,
        focusedPlaceholderColor = colors.muted,
        unfocusedPlaceholderColor = colors.muted,
    )
}

/** Square tile with the first letter of a course name, tinted with the course color. */
@Composable
fun MonogramTile(
    name: String,
    accent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.34f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = monogramOf(name),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (size >= 48.dp) 21.sp else 18.sp,
            ),
            color = accent,
        )
    }
}

/** The app mark: a small notebook with a blue cover and a green spine. */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colorScheme.primary.copy(alpha = 0.13f))
                .border(1.dp, colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
            ),
            color = colorScheme.onSurface,
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(colors.success),
        )
    }
}

/** Top bar with the app name and the theme menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteTopBar(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSearch: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val currentIconImage = when (themeMode) {
        ThemeMode.DARK -> Icons.Rounded.DarkMode
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
    }

    TopAppBar(
        modifier = modifier,
        title = { BrandMark() },
        actions = {
            if (onOpenSearch != null) {
                IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("open-search")) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_title),
                        tint = colors.muted,
                    )
                }
            }
            if (onOpenSettings != null) {
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("open-settings")) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = colors.muted,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = currentIconImage,
                        contentDescription = stringResource(R.string.theme_change),
                        tint = colors.muted,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        val label = when (mode) {
                            ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                            ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        }
                        val icon = when (mode) {
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) colorScheme.primary else colorScheme.onSurface,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) colorScheme.primary else colors.muted,
                                )
                            },
                            trailingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colorScheme.primary) }
                            } else {
                                null
                            },
                            onClick = {
                                menuExpanded = false
                                onThemeChange(mode)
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
}

/**
 * Hand-built notebook illustration for empty states: two stacked pages, a colored
 * spine, a bookmark ribbon and a few text lines. No bitmap asset needed.
 */
@Composable
fun NotebookArt(
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    spine: Color = NoteTheme.colors.success,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Box(modifier = modifier.size(width = 190.dp, height = 196.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.07f)),
        )
        // Back page, tilted to the right.
        Surface(
            modifier = Modifier
                .width(106.dp)
                .height(140.dp)
                .graphicsLayer {
                    rotationZ = 8f
                    translationX = 26f
                    translationY = 2f
                },
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.border),
        ) {}
        // Front page with the spine on the start side (right in RTL).
        Surface(
            modifier = Modifier
                .width(112.dp)
                .height(148.dp)
                .graphicsLayer {
                    rotationZ = -3f
                    translationX = -10f
                },
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 8.dp,
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(spine.copy(alpha = 0.9f)),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.border),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.border),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.border),
                    )
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent.copy(alpha = 0.45f)),
                    )
                }
            }
        }
        // Bookmark ribbon at the top of the front page.
        Box(
            modifier = Modifier
                .offset(x = 24.dp, y = (-72).dp)
                .width(14.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                .background(accent),
        )
    }
}

/** Empty state with an illustration, a title, a short body and one primary action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        art()
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = NoteTheme.colors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onAction,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
            elevation = null,
            modifier = Modifier.heightIn(min = 52.dp),
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

/** Error state with a clear retry button. Used when local files or the index cannot be read. */
@Composable
fun ErrorState(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 26.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(colorScheme.error.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colorScheme.error,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onAction,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ),
            elevation = null,
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
            modifier = Modifier.heightIn(min = 52.dp),
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

/** Confirmation dialog for deleting a course or a note. */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colorScheme.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = colorScheme.error,
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = NoteTheme.colors.muted,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.error,
                    contentColor = colorScheme.onError,
                ),
                elevation = null,
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = NoteTheme.colors.muted,
                )
            }
        },
    )
}
