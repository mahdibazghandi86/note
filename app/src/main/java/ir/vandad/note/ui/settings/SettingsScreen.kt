package ir.vandad.note.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.vandad.note.NoteApplication
import ir.vandad.note.R
import ir.vandad.note.data.backup.BackupDraft
import ir.vandad.note.data.backup.BackupException
import ir.vandad.note.data.backup.BackupSummary
import ir.vandad.note.data.settings.SettingsStore
import ir.vandad.note.data.settings.ThemeMode
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.whisper.WhisperModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsRoute(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as NoteApplication
    val context = LocalContext.current
    val themeMode by app.settings.themeMode.collectAsStateWithLifecycle()
    val editorTextScale by app.settings.editorTextScale.collectAsStateWithLifecycle()
    val whisperModel by app.whisperModelStore.model.collectAsStateWithLifecycle()
    val whisperInstalling by app.whisperModelStore.installing.collectAsStateWithLifecycle()
    var whisperError by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf<BackupBusy?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var backupError by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<BackupDraft?>(null) }
    var pendingRestore by remember { mutableStateOf<PendingRestore?>(null) }
    val installFailedMessage = stringResource(R.string.whisper_model_install_failed)
    val backupSavedMessage = stringResource(R.string.backup_saved)
    val backupCreateFailedMessage = stringResource(R.string.backup_failed)
    val backupSaveFailedMessage = stringResource(R.string.backup_save_failed)
    val restoreFailedMessage = stringResource(R.string.restore_failed)
    val restoreSuccessMessage = stringResource(R.string.restore_success)
    val scope = rememberCoroutineScope()
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            whisperError = null
            app.whisperJobManager.cancel()
            scope.launch {
                app.whisperModelStore.installFromUri(uri).onFailure {
                    whisperError = installFailedMessage
                }
            }
        }
    }
    val backupSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val draft = pendingBackup
        pendingBackup = null
        if (uri == null || draft == null) {
            draft?.file?.delete()
            backupBusy = null
        } else {
            backupBusy = BackupBusy.CREATING
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = draft.file.inputStream()
                        input.use { source ->
                            val output = context.contentResolver.openOutputStream(uri)
                                ?: error("Cannot open output")
                            output.use { target -> source.copyTo(target, 1024 * 1024) }
                        }
                    }.isSuccess
                }
                draft.file.delete()
                backupBusy = null
                if (saved) {
                    backupError = null
                    backupMessage = backupSavedMessage
                } else {
                    backupError = backupSaveFailedMessage
                }
            }
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            backupMessage = null
            backupError = null
            backupBusy = BackupBusy.RESTORING
            scope.launch {
                val inspected = withContext(Dispatchers.IO) {
                    val cacheFile = app.vaultBackup.newRestoreCacheFile()
                    runCatching {
                        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open input")
                        input.use { source ->
                            cacheFile.outputStream().use { target -> source.copyTo(target, 1024 * 1024) }
                        }
                        val summary = app.vaultBackup.inspect(cacheFile)
                        cacheFile to summary
                    }.onFailure { cacheFile.delete() }
                }
                backupBusy = null
                inspected.fold(
                    onSuccess = { pair -> pendingRestore = PendingRestore(pair.first, pair.second) },
                    onFailure = { error ->
                        backupError = (error as? BackupException)?.message ?: restoreFailedMessage
                    },
                )
            }
        }
    }
    val versionName = remember {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    SettingsScreen(
        themeMode = themeMode,
        onThemeChange = app.settings::setThemeMode,
        editorTextScale = editorTextScale,
        onEditorTextScaleChange = app.settings::setEditorTextScale,
        versionName = versionName,
        onBack = onBack,
        whisperModel = whisperModel,
        whisperInstalling = whisperInstalling,
        whisperError = whisperError,
        onPickWhisperModel = {
            whisperError = null
            runCatching { modelPicker.launch(arrayOf("*/*")) }
                .onFailure { whisperError = installFailedMessage }
        },
        onDeleteWhisperModel = {
            whisperError = null
            app.whisperJobManager.cancel()
            app.whisperModelStore.delete()
        },
        backupBusy = backupBusy,
        backupMessage = backupMessage,
        backupError = backupError,
        onBackup = {
            backupMessage = null
            backupError = null
            backupBusy = BackupBusy.CREATING
            scope.launch {
                val draftResult = withContext(Dispatchers.IO) {
                    runCatching { app.vaultBackup.createBackupZip() }
                }
                draftResult.fold(
                    onSuccess = { draft ->
                        pendingBackup = draft
                        backupBusy = BackupBusy.CREATING
                        runCatching { backupSaver.launch(draft.fileName) }.onFailure {
                            draft.file.delete()
                            pendingBackup = null
                            backupBusy = null
                            backupError = backupCreateFailedMessage
                        }
                    },
                    onFailure = { error ->
                        backupBusy = null
                        backupError = (error as? BackupException)?.message ?: backupCreateFailedMessage
                    },
                )
            }
        },
        onRestore = {
            backupMessage = null
            backupError = null
            runCatching { restorePicker.launch(arrayOf("*/*")) }
                .onFailure { backupError = restoreFailedMessage }
        },
    )

    pendingRestore?.let { pending ->
        RestoreBackupConfirmDialog(
            summary = pending.summary,
            onConfirm = {
                pendingRestore = null
                backupBusy = BackupBusy.RESTORING
                backupMessage = null
                backupError = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { app.vaultBackup.restore(pending.file) }
                    }
                    pending.file.delete()
                    result.fold(
                        onSuccess = {
                            app.vault.notifyVaultRestored()
                            runCatching { app.searchIndex.rebuild(app.vault.allNotes()) }
                            backupBusy = null
                            backupMessage = restoreSuccessMessage
                        },
                        onFailure = { error ->
                            backupBusy = null
                            backupError = (error as? BackupException)?.message ?: restoreFailedMessage
                        },
                    )
                }
            },
            onDismiss = {
                pendingRestore = null
                pending.file.delete()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    editorTextScale: Float,
    onEditorTextScaleChange: (Float) -> Unit,
    versionName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    whisperModel: WhisperModelInfo? = null,
    whisperInstalling: Boolean = false,
    whisperError: String? = null,
    onPickWhisperModel: () -> Unit = {},
    onDeleteWhisperModel: () -> Unit = {},
    backupBusy: BackupBusy? = null,
    backupMessage: String? = null,
    backupError: String? = null,
    onBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings-screen"),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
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
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SettingsSection(title = stringResource(R.string.settings_theme_section)) {
                Column {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        ThemeOptionRow(
                            mode = mode,
                            selected = mode == themeMode,
                            onClick = { onThemeChange(mode) },
                        )
                        if (index != ThemeMode.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 1.dp,
                                color = colors.border,
                            )
                        }
                    }
                }
            }

            SettingsSection(title = stringResource(R.string.settings_editor_section)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = density.density,
                            fontScale = density.fontScale * editorTextScale,
                        ),
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor-text-preview"),
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_editor_preview_sample),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 28.sp,
                                ),
                                color = colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ScaleOption(
                            label = stringResource(R.string.settings_text_small),
                            value = SettingsStore.SMALL_EDITOR_TEXT_SCALE,
                            selected = kotlin.math.abs(editorTextScale - SettingsStore.SMALL_EDITOR_TEXT_SCALE) < 0.01f,
                            onSelect = onEditorTextScaleChange,
                            modifier = Modifier.weight(1f),
                        )
                        ScaleOption(
                            label = stringResource(R.string.settings_text_medium),
                            value = SettingsStore.DEFAULT_EDITOR_TEXT_SCALE,
                            selected = kotlin.math.abs(editorTextScale - SettingsStore.DEFAULT_EDITOR_TEXT_SCALE) < 0.01f,
                            onSelect = onEditorTextScaleChange,
                            modifier = Modifier.weight(1f),
                        )
                        ScaleOption(
                            label = stringResource(R.string.settings_text_large),
                            value = SettingsStore.LARGE_EDITOR_TEXT_SCALE,
                            selected = kotlin.math.abs(editorTextScale - SettingsStore.LARGE_EDITOR_TEXT_SCALE) < 0.01f,
                            onSelect = onEditorTextScaleChange,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            WhisperModelSection(
                model = whisperModel,
                installing = whisperInstalling,
                error = whisperError,
                onPickModel = onPickWhisperModel,
                onDeleteModel = onDeleteWhisperModel,
            )

            BackupSection(
                busy = backupBusy,
                message = backupMessage,
                error = backupError,
                onCreate = onBackup,
                onRestore = onRestore,
            )

            SettingsSection(title = stringResource(R.string.settings_about_title)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colorScheme.onSurface,
                            )
                            if (versionName.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_version, versionName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.success.copy(alpha = 0.14f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.success),
                                )
                                Text(
                                    text = stringResource(R.string.settings_offline_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 0.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.success,
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_about_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Text(
                        text = stringResource(R.string.settings_licenses),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, lineHeight = 20.sp),
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.5.sp),
            color = colors.muted,
            modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colors.border),
        ) {
            content()
        }
    }
}

@Composable
private fun ThemeOptionRow(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val label = when (mode) {
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    }
    val hint = when (mode) {
        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark_hint)
        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light_hint)
        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system_hint)
    }
    val icon: ImageVector = when (mode) {
        ThemeMode.DARK -> Icons.Rounded.DarkMode
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag("theme-${mode.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (selected) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colorScheme.primary else colors.muted,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) colorScheme.primary else colorScheme.onSurface,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) colorScheme.primary else colors.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ScaleOption(
    label: String,
    value: Float,
    selected: Boolean,
    onSelect: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        onClick = { onSelect(value) },
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("text-scale-$value"),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) colorScheme.primary else colors.border),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
            )
        }
    }
}

/** A picked backup zip waiting in the cache for the restore confirmation dialog. */
private data class PendingRestore(
    val file: File,
    val summary: BackupSummary,
)
