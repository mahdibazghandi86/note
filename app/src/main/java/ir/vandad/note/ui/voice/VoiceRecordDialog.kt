package ir.vandad.note.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import ir.vandad.note.R
import ir.vandad.note.ui.editor.formatVoiceTime
import ir.vandad.note.ui.theme.NoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

private enum class RecordStage { PERMISSION, RECORDING, ERROR }

@Composable
fun VoiceRecordDialog(
    replacing: Boolean,
    recorderFactory: () -> VoiceRecorderEngine,
    onDismiss: () -> Unit,
    onRecorded: (ByteArray, Long) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VoiceRecordContent(
            replacing = replacing,
            recorderFactory = recorderFactory,
            onDismiss = onDismiss,
            onRecorded = onRecorded,
        )
    }
}

/** Recording card with permission gate, live timer, waveform and stop/save button. */
@Composable
fun VoiceRecordContent(
    replacing: Boolean,
    recorderFactory: () -> VoiceRecorderEngine,
    onDismiss: () -> Unit,
    onRecorded: (ByteArray, Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val scope = rememberCoroutineScope()
    val engine = remember { recorderFactory() }
    val permissionGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    var hasPermission by remember { mutableStateOf(permissionGranted) }
    var stage by remember { mutableStateOf(if (permissionGranted) RecordStage.RECORDING else RecordStage.PERMISSION) }
    var attempt by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var levels by remember { mutableStateOf(List(WAVE_BARS) { 0.08f }) }
    var startAt by remember { mutableLongStateOf(0L) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) stage = RecordStage.PERMISSION
    }

    DisposableEffect(engine) {
        onDispose { engine.cancel() }
    }

    LaunchedEffect(hasPermission, attempt) {
        if (!hasPermission) {
            stage = RecordStage.PERMISSION
            return@LaunchedEffect
        }
        errorMessage = null
        if (engine.start()) {
            elapsedMs = 0L
            levels = List(WAVE_BARS) { 0.08f }
            startAt = SystemClock.elapsedRealtime()
            stage = RecordStage.RECORDING
        } else {
            errorMessage = context.getString(R.string.voice_record_error)
            stage = RecordStage.ERROR
        }
    }

    LaunchedEffect(stage) {
        if (stage != RecordStage.RECORDING) return@LaunchedEffect
        while (true) {
            elapsedMs = (SystemClock.elapsedRealtime() - startAt).coerceAtLeast(0L)
            val amplitude = engine.maxAmplitude().coerceIn(0, 32_767)
            val level = sqrt(amplitude / 32_767f)
            levels = levels.drop(1) + level
            delay(80L)
        }
    }

    fun cancel() {
        engine.cancel()
        onDismiss()
    }

    fun finishRecording() {
        if (busy || stage != RecordStage.RECORDING) return
        busy = true
        val duration = elapsedMs.coerceAtLeast(0L)
        val file = engine.stop()
        if (file == null) {
            busy = false
            errorMessage = context.getString(R.string.voice_too_short)
            stage = RecordStage.ERROR
            return
        }
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { file.readBytes() }.getOrNull()
            }
            withContext(Dispatchers.IO) { runCatching { file.delete() } }
            busy = false
            if (bytes == null || bytes.isEmpty()) {
                errorMessage = context.getString(R.string.voice_too_short)
                stage = RecordStage.ERROR
            } else {
                onRecorded(bytes, maxOf(duration, 1_000L))
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .testTag("voice-record-dialog"),
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (replacing) R.string.voice_replace_title else R.string.voice_record_title,
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { if (!busy) cancel() }, enabled = !busy) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.muted,
                    )
                }
            }

            when (stage) {
                RecordStage.PERMISSION -> {
                    Text(
                        text = stringResource(R.string.voice_permission_body),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
                        color = colors.muted,
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice-permission-grant"),
                    ) {
                        Text(
                            text = stringResource(R.string.voice_permission_grant),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    OutlinedButton(
                        onClick = { if (!busy) cancel() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.muted,
                        )
                    }
                }

                RecordStage.RECORDING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(colorScheme.error, CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.voice_recording_active),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.error,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = formatVoiceTime(elapsedMs),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp,
                            ),
                            color = colorScheme.onSurface,
                            modifier = Modifier.testTag("voice-timer"),
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("voice-waveform"),
                    ) {
                        val count = levels.size
                        val gap = 4.dp.toPx()
                        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                        levels.forEachIndexed { index, level ->
                            val height = size.height * (0.10f + 0.90f * level.coerceIn(0f, 1f))
                            val left = index * (barWidth + gap)
                            drawRoundRect(
                                color = colorScheme.primary.copy(alpha = 0.55f + 0.45f * level.coerceIn(0f, 1f)),
                                topLeft = Offset(left, (size.height - height) / 2f),
                                size = Size(barWidth, height),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.voice_record_hint),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 18.sp),
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { if (!busy) cancel() },
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice-record-cancel"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.muted,
                            )
                        }
                        Button(
                            onClick = { finishRecording() },
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice-stop"),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    color = colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.voice_stop_save),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }

                RecordStage.ERROR -> {
                    Text(
                        text = errorMessage ?: stringResource(R.string.voice_too_short),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
                        color = colors.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { if (!busy) cancel() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice-record-cancel"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.muted,
                            )
                        }
                        Button(
                            onClick = {
                                if (!busy) {
                                    errorMessage = null
                                    attempt += 1
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice-retry"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.voice_retry),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val WAVE_BARS = 30
