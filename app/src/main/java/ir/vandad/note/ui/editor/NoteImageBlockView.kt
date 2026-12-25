package ir.vandad.note.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme

/**
 * Rendered view of one unfocused image block. Tapping the picture opens the
 * full-screen zoom viewer; the small edit button returns to raw markdown.
 */
@Composable
internal fun NoteImageBlockView(
    image: NoteImageBlock,
    tag: String,
    loadImage: suspend (String) -> ImageBitmap?,
    onOpenImage: (NoteImageBlock, ImageBitmap) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val currentLoader by rememberUpdatedState(loadImage)
    var bitmap by remember(image.path) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(image.path) { mutableStateOf(true) }

    LaunchedEffect(image.path) {
        loading = true
        bitmap = runCatching { currentLoader(image.path) }.getOrNull()
        loading = false
    }

    val editLabel = stringResource(R.string.editor_edit_block)
    val missingLabel = stringResource(R.string.note_image_missing)
    val imageLabel = stringResource(R.string.note_image_desc, image.alt.ifBlank { image.path })

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val loaded = bitmap
            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .testTag("note-image-loading"),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = colorScheme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }

                loaded == null -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .padding(12.dp)
                        .testTag("note-image-missing"),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = missingLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        text = image.path,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                else -> BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note-image-${image.path}"),
                ) {
                    val ratio = loaded.width / loaded.height.toFloat().coerceAtLeast(0.05f)
                    val naturalHeight = maxWidth / ratio
                    val imageHeight = naturalHeight.coerceAtMost(440.dp).coerceAtLeast(96.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(imageHeight)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onOpenImage(image, loaded) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = loaded,
                            contentDescription = imageLabel,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }

            // Always available, even when the image file is missing, so raw markdown can be fixed.
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .testTag(tag),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = editLabel,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
