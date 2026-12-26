package ir.vandad.note.ui.scanner

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.vandad.note.R
import ir.vandad.note.ui.photo.PhotoProcessor
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREVIEW_MAX_DIMENSION = 1100

@Composable
fun ScannerDialog(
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
        ScannerContent(source = source, onDismiss = onDismiss, onApply = onApply, onOcr = onOcr)
    }
}

/**
 * Smart scanner screen: automatic corner detection on the original image, four
 * draggable corners, a live perspective-corrected preview, rotation, shadow
 * removal and readability enhancement. Everything runs on the phone offline.
 */
@Composable
fun ScannerContent(
    source: Bitmap,
    onDismiss: () -> Unit,
    onApply: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    onOcr: ((Bitmap) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val previewSource = remember(source) { PhotoProcessor.previewSource(source, PREVIEW_MAX_DIMENSION) }
    var quad by remember(source) { mutableStateOf(ScannerProcessor.defaultQuad()) }
    var detecting by remember(source) { mutableStateOf(true) }
    var autoFound by remember(source) { mutableStateOf<Boolean?>(null) }
    var detectTrigger by remember(source) { mutableIntStateOf(0) }
    var rotation by remember(source) { mutableIntStateOf(0) }
    var removeShadows by remember(source) { mutableStateOf(true) }
    var enhance by remember(source) { mutableStateOf(true) }
    var corrected by remember { mutableStateOf<Bitmap?>(null) }
    var processing by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(source, detectTrigger) {
        detecting = true
        autoFound = null
        val detection = withContext(Dispatchers.Default) { ScannerProcessor.detectDocument(source) }
        quad = detection.quad
        autoFound = detection.found
        detecting = false
    }

    LaunchedEffect(previewSource, quad, rotation, removeShadows, enhance) {
        processing = true
        val result = withContext(Dispatchers.Default) {
            ScannerProcessor.processScan(
                source = previewSource,
                quad = quad,
                rotationQuarterTurns = rotation,
                removeShadows = removeShadows,
                enhance = enhance,
                maxOutputDimension = PREVIEW_MAX_DIMENSION,
            )
        }
        corrected = result
        processing = false
    }

    val closeLabel = stringResource(R.string.action_close)
    val originalLabel = stringResource(R.string.scanner_original_desc)
    val previewLabel = stringResource(R.string.scanner_preview_desc)

    fun applyScan(onResult: (Bitmap) -> Unit) {
        if (applying) return
        applying = true
        val quadSnapshot = quad
        val rotationSnapshot = rotation
        val shadowsSnapshot = removeShadows
        val enhanceSnapshot = enhance
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                ScannerProcessor.processScan(
                    source = source,
                    quad = quadSnapshot,
                    rotationQuarterTurns = rotationSnapshot,
                    removeShadows = shadowsSnapshot,
                    enhance = enhanceSnapshot,
                    maxOutputDimension = ScannerProcessor.MAX_OUTPUT_DIMENSION,
                )
            }
            applying = false
            onResult(result)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("scanner-screen"),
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
                    text = stringResource(R.string.scanner_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onOcr != null) {
                    OutlinedButton(
                        onClick = { applyScan(onOcr) },
                        enabled = !applying,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("scanner-ocr"),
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
                    onClick = { applyScan(onApply) },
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
                        .testTag("scanner-apply"),
                ) {
                    if (applying) {
                        CircularProgressIndicator(
                            color = colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.scanner_apply),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            // Original image with the four corners.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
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
                    val displayWidth: Dp
                    val displayHeight: Dp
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
                            .testTag("scanner-corners-area"),
                    ) {
                        Image(
                            bitmap = previewSource.asImageBitmap(),
                            contentDescription = originalLabel,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Fit,
                        )
                        ScanQuadOverlay(
                            quad = quad,
                            onQuadChange = { quad = it },
                            handleFill = colorScheme.primary,
                            modifier = Modifier.matchParentSize(),
                        )
                        if (detecting) {
                            ScannerBadge(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .testTag("scanner-detecting"),
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 1.5.dp,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.scanner_detecting),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        } else {
                            ScannerBadge(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .testTag("scanner-status"),
                            ) {
                                Text(
                                    text = if (autoFound == true) {
                                        stringResource(R.string.scanner_detected)
                                    } else {
                                        stringResource(R.string.scanner_not_detected)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Corrected preview.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF070707))
                    .testTag("scanner-preview"),
                contentAlignment = Alignment.Center,
            ) {
                val previewBitmap = corrected
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = previewLabel,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .testTag("scanner-preview-image"),
                        contentScale = ContentScale.Fit,
                    )
                }
                if (processing && previewBitmap == null) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
                ScannerBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.scanner_preview_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScannerActionChip(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = stringResource(R.string.scanner_auto_detect),
                        tag = "scanner-auto-detect",
                        onClick = { if (!detecting) detectTrigger += 1 },
                        modifier = Modifier.weight(1f),
                    )
                    ScannerActionChip(
                        icon = Icons.Rounded.RotateRight,
                        label = stringResource(R.string.scanner_rotate),
                        tag = "scanner-rotate",
                        onClick = { rotation = (rotation + 1) % 4 },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScannerToggleChip(
                        label = stringResource(R.string.scanner_shadows),
                        selected = removeShadows,
                        tag = "scanner-shadows",
                        onClick = { removeShadows = !removeShadows },
                        modifier = Modifier.weight(1f),
                    )
                    ScannerToggleChip(
                        label = stringResource(R.string.scanner_enhance),
                        selected = enhance,
                        tag = "scanner-enhance",
                        onClick = { enhance = !enhance },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = stringResource(R.string.scanner_hint),
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 18.sp),
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ScannerBadge(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.62f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

@Composable
private fun ScannerActionChip(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 46.dp)
            .testTag(tag),
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ScannerToggleChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 44.dp)
            .testTag(tag),
        shape = RoundedCornerShape(50),
        color = if (selected) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) colorScheme.primary else colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) colorScheme.primary else colors.muted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) colorScheme.primary else colorScheme.onSurface,
            )
        }
    }
}

/** Draws the dimmed area outside the quad and four draggable corner handles. */
@Composable
private fun ScanQuadOverlay(
    quad: ScanQuad,
    onQuadChange: (ScanQuad) -> Unit,
    handleFill: Color,
    modifier: Modifier = Modifier,
) {
    val latestQuad by rememberUpdatedState(quad)
    val latestOnChange by rememberUpdatedState(onQuadChange)
    val scrim = Color.Black.copy(alpha = 0.52f)

    Box(
        modifier = modifier.pointerInput(Unit) {
            val threshold = 54.dp.toPx()
            var active = -1

            fun point(index: Int, width: Float, height: Float): Offset {
                val corner = latestQuad.corner(index)
                return Offset(corner.x * width, corner.y * height)
            }

            detectDragGestures(
                onDragStart = { position ->
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    val nearest = (0..3).minByOrNull { index ->
                        (point(index, width, height) - position).getDistance()
                    }
                    val distance = nearest?.let { (point(it, width, height) - position).getDistance() } ?: Float.MAX_VALUE
                    active = if (nearest != null && distance <= threshold) nearest else -1
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
                onDrag = { _, dragAmount ->
                    if (active < 0 || size.width == 0 || size.height == 0) return@detectDragGestures
                    val current = latestQuad
                    val corner = current.corner(active)
                    val nx = (corner.x + dragAmount.x / size.width).coerceIn(0f, 1f)
                    val ny = (corner.y + dragAmount.y / size.height).coerceIn(0f, 1f)
                    latestOnChange(current.replaceCorner(active, ScanPoint(nx, ny)))
                },
            )
        },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val points = quad.corners().map { Offset(it.x * size.width, it.y * size.height) }
            val path = Path().apply {
                moveTo(points[0].x, points[0].y)
                lineTo(points[1].x, points[1].y)
                lineTo(points[2].x, points[2].y)
                lineTo(points[3].x, points[3].y)
                close()
            }
            clipPath(path, clipOp = ClipOp.Difference) {
                drawRect(scrim)
            }
            drawPath(
                path = path,
                color = Color.White,
                style = Stroke(width = 2.5.dp.toPx()),
            )
            points.forEach { point ->
                drawCircle(Color.White, radius = 11.dp.toPx(), center = point)
                drawCircle(handleFill, radius = 5.dp.toPx(), center = point)
            }
        }
    }
}
