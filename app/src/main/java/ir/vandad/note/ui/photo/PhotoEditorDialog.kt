package ir.vandad.note.ui.photo

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MIN_CROP_SIZE = 0.08f

/** Full-screen photo editor: manual corner crop, mode, brightness and contrast, then add. */
@Composable
fun PhotoEditorDialog(
    source: Bitmap,
    onDismiss: () -> Unit,
    onApply: (Bitmap) -> Unit,
    onOcr: ((Bitmap) -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        PhotoEditorContent(source = source, onDismiss = onDismiss, onApply = onApply, onOcr = onOcr)
    }
}

@Composable
fun PhotoEditorContent(
    source: Bitmap,
    onDismiss: () -> Unit,
    onApply: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    onOcr: ((Bitmap) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val previewSource = remember(source) { PhotoProcessor.previewSource(source) }
    var mode by remember(source) { mutableStateOf(PhotoFilterMode.DOCUMENT) }
    var brightness by remember(source) { mutableFloatStateOf(0f) }
    var contrast by remember(source) { mutableFloatStateOf(PhotoProcessor.DEFAULT_CONTRAST) }
    var crop by remember(source) { mutableStateOf(RectF(0f, 0f, 1f, 1f)) }
    var preview by remember(previewSource) { mutableStateOf(previewSource) }
    var computing by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(previewSource, mode, brightness, contrast) {
        computing = true
        preview = withContext(Dispatchers.Default) {
            PhotoProcessor.applyFilter(previewSource, mode, brightness, contrast)
        }
        computing = false
    }

    val closeLabel = stringResource(R.string.action_close)
    val previewLabel = stringResource(R.string.photo_editor_preview_desc)
    val cropHint = stringResource(R.string.photo_editor_crop_hint)

    fun applyEdited(onResult: (Bitmap) -> Unit) {
        if (applying) return
        applying = true
        val cropSnapshot = RectF(crop)
        scope.launch {
            val edited = withContext(Dispatchers.Default) {
                PhotoProcessor.applyEdits(source, cropSnapshot, mode, brightness, contrast)
            }
            applying = false
            onResult(edited)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("photo-editor"),
        color = colorScheme.background,
    ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss, enabled = !applying) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = closeLabel,
                            tint = colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = stringResource(R.string.photo_editor_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onOcr != null) {
                        OutlinedButton(
                            onClick = { applyEdited(onOcr) },
                            enabled = !applying,
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("photo-editor-ocr"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TextSnippet,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.ocr_button),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Button(
                        onClick = { applyEdited(onApply) },
                        enabled = !applying,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        ),
                        elevation = null,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("photo-editor-apply"),
                    ) {
                        if (applying) {
                            CircularProgressIndicator(
                                color = colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.photo_editor_apply),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF070707)),
                    contentAlignment = Alignment.Center,
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ratio = previewSource.width.toFloat() /
                            previewSource.height.toFloat().coerceAtLeast(1f)
                        val containerWidth = maxWidth
                        val containerHeight = maxHeight
                        val displayWidth: androidx.compose.ui.unit.Dp
                        val displayHeight: androidx.compose.ui.unit.Dp
                        if (containerWidth / containerHeight > ratio) {
                            displayHeight = containerHeight
                            displayWidth = containerHeight * ratio
                        } else {
                            displayWidth = containerWidth
                            displayHeight = containerWidth / ratio
                        }

                        Box(
                            modifier = Modifier
                                .size(displayWidth, displayHeight)
                                .testTag("photo-crop-area"),
                        ) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = previewLabel,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(6.dp)),
                                contentScale = ContentScale.Fit,
                            )
                            if (computing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(26.dp),
                                )
                            }
                            CropOverlay(
                                crop = crop,
                                onCropChange = { crop = it },
                                handleFill = colorScheme.primary,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PhotoFilterMode.entries.take(3).forEach { option ->
                                FilterModeChip(
                                    mode = option,
                                    selected = option == mode,
                                    onClick = { mode = option },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PhotoFilterMode.entries.drop(3).forEach { option ->
                                FilterModeChip(
                                    mode = option,
                                    selected = option == mode,
                                    onClick = { mode = option },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.photo_brightness),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                            modifier = Modifier.width(64.dp),
                        )
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            valueRange = PhotoProcessor.BRIGHTNESS_MIN..PhotoProcessor.BRIGHTNESS_MAX,
                            colors = noteSliderColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("photo-brightness"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.photo_contrast),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                            modifier = Modifier.width(64.dp),
                        )
                        Slider(
                            value = contrast,
                            onValueChange = { contrast = it },
                            valueRange = PhotoProcessor.CONTRAST_MIN..PhotoProcessor.CONTRAST_MAX,
                            colors = noteSliderColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("photo-contrast"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = cropHint,
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 18.sp),
                            color = colors.muted,
                            modifier = Modifier.weight(1f),
                        )
                        if (crop.left > 0f || crop.top > 0f || crop.right < 1f || crop.bottom < 1f) {
                            TextButton(
                                onClick = { crop = RectF(0f, 0f, 1f, 1f) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.photo_crop_reset),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun noteSliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary,
    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

@Composable
private fun FilterModeChip(
    mode: PhotoFilterMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val label = when (mode) {
        PhotoFilterMode.DOCUMENT -> stringResource(R.string.photo_mode_document)
        PhotoFilterMode.GRAYSCALE -> stringResource(R.string.photo_mode_grayscale)
        PhotoFilterMode.BLACK_WHITE -> stringResource(R.string.photo_mode_black_white)
        PhotoFilterMode.MAGIC_COLOR -> stringResource(R.string.photo_mode_magic_color)
        PhotoFilterMode.WHITEBOARD -> stringResource(R.string.photo_mode_whiteboard)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (selected) colorScheme.primary else colors.border,
        ),
        modifier = Modifier.testTag("photo-mode-${mode.name.lowercase()}"),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/** Draws the dimmed area outside the crop and four draggable corner handles. */
@Composable
private fun CropOverlay(
    crop: RectF,
    onCropChange: (RectF) -> Unit,
    handleFill: Color,
    modifier: Modifier = Modifier,
) {
    val latestCrop by rememberUpdatedState(crop)
    val latestOnChange by rememberUpdatedState(onCropChange)
    val scrim = Color.Black.copy(alpha = 0.55f)

    Box(
        modifier = modifier.pointerInput(Unit) {
            val threshold = 54.dp.toPx()
            var active = -1

            fun corner(index: Int, width: Float, height: Float): Offset {
                val rect = latestCrop
                return when (index) {
                    0 -> Offset(rect.left * width, rect.top * height)
                    1 -> Offset(rect.right * width, rect.top * height)
                    2 -> Offset(rect.left * width, rect.bottom * height)
                    else -> Offset(rect.right * width, rect.bottom * height)
                }
            }

            detectDragGestures(
                onDragStart = { position ->
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    val nearest = (0..3).minByOrNull { index ->
                        (corner(index, width, height) - position).getDistance()
                    }
                    val distance = nearest?.let { (corner(it, width, height) - position).getDistance() } ?: Float.MAX_VALUE
                    active = if (nearest != null && distance <= threshold) nearest else -1
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
                onDrag = { _, dragAmount ->
                    if (active < 0 || size.width == 0 || size.height == 0) return@detectDragGestures
                    val dx = dragAmount.x / size.width
                    val dy = dragAmount.y / size.height
                    val current = latestCrop
                    val next = when (active) {
                        0 -> RectF(
                            (current.left + dx).coerceIn(0f, current.right - MIN_CROP_SIZE),
                            (current.top + dy).coerceIn(0f, current.bottom - MIN_CROP_SIZE),
                            current.right,
                            current.bottom,
                        )
                        1 -> RectF(
                            current.left,
                            (current.top + dy).coerceIn(0f, current.bottom - MIN_CROP_SIZE),
                            (current.right + dx).coerceIn(current.left + MIN_CROP_SIZE, 1f),
                            current.bottom,
                        )
                        2 -> RectF(
                            (current.left + dx).coerceIn(0f, current.right - MIN_CROP_SIZE),
                            current.top,
                            current.right,
                            (current.bottom + dy).coerceIn(current.top + MIN_CROP_SIZE, 1f),
                        )
                        else -> RectF(
                            current.left,
                            current.top,
                            (current.right + dx).coerceIn(current.left + MIN_CROP_SIZE, 1f),
                            (current.bottom + dy).coerceIn(current.top + MIN_CROP_SIZE, 1f),
                        )
                    }
                    latestOnChange(next)
                },
            )
        },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val left = crop.left * size.width
            val top = crop.top * size.height
            val right = crop.right * size.width
            val bottom = crop.bottom * size.height

            drawRect(scrim, Offset(0f, 0f), Size(size.width, top))
            drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
            drawRect(scrim, Offset(0f, top), Size(left, bottom - top))
            drawRect(scrim, Offset(right, top), Size(size.width - right, bottom - top))

            val grid = Color.White.copy(alpha = 0.38f)
            val gridStroke = 1.dp.toPx()
            for (step in 1..2) {
                val x = left + (right - left) * step / 3f
                val y = top + (bottom - top) * step / 3f
                drawLine(grid, Offset(x, top), Offset(x, bottom), strokeWidth = gridStroke)
                drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = gridStroke)
            }

            drawRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 2.dp.toPx()),
            )

            val corners = listOf(
                Offset(left, top),
                Offset(right, top),
                Offset(left, bottom),
                Offset(right, bottom),
            )
            corners.forEach { point ->
                drawCircle(Color.White, radius = 10.dp.toPx(), center = point)
                drawCircle(handleFill, radius = 4.5.dp.toPx(), center = point)
            }
        }
    }
}

/** Small modal shown while a photo is decoded or written to the vault. */
@Composable
fun PhotoBusyDialog(label: String) {
    val colorScheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 190.dp)
                    .padding(horizontal = 26.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    color = colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
