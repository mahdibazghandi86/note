package ir.vandad.note.ui.photo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme

/** Chooses between the in-app CameraX capture and the system photo picker (no storage permission). */
@Composable
fun PhotoSourceDialog(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onScan: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
                .testTag("photo-source-dialog"),
            shape = RoundedCornerShape(26.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.photo_source_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
                PhotoSourceRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = stringResource(R.string.photo_source_camera_title),
                    body = stringResource(R.string.photo_source_camera_body),
                    tag = "photo-source-camera",
                    onClick = onCamera,
                )
                PhotoSourceRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.photo_source_gallery_title),
                    body = stringResource(R.string.photo_source_gallery_body),
                    tag = "photo-source-gallery",
                    onClick = onGallery,
                )
                PhotoSourceRow(
                    icon = Icons.Rounded.DocumentScanner,
                    title = stringResource(R.string.photo_source_scan_title),
                    body = stringResource(R.string.photo_source_scan_body),
                    tag = "photo-source-scan",
                    onClick = onScan,
                )
                Spacer(Modifier.size(2.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

/** Chooses the camera or the gallery as the input for the smart scanner. */
@Composable
fun ScanSourceDialog(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
                .testTag("scan-source-dialog"),
            shape = RoundedCornerShape(26.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.scan_source_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
                PhotoSourceRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = stringResource(R.string.scan_source_camera_title),
                    body = stringResource(R.string.scan_source_camera_body),
                    tag = "scan-source-camera",
                    onClick = onCamera,
                )
                PhotoSourceRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.scan_source_gallery_title),
                    body = stringResource(R.string.scan_source_gallery_body),
                    tag = "scan-source-gallery",
                    onClick = onGallery,
                )
                Spacer(Modifier.size(2.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoSourceRow(
    icon: ImageVector,
    title: String,
    body: String,
    tag: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}
