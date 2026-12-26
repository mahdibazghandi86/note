package ir.vandad.note.ui.editor

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.vandad.note.NoteApplication
import ir.vandad.note.R
import ir.vandad.note.dictation.AndroidAudioInput
import ir.vandad.note.dictation.AudioInput
import ir.vandad.note.dictation.DetectedLanguage
import ir.vandad.note.dictation.DictationLanguage
import ir.vandad.note.dictation.DictationPhase
import ir.vandad.note.dictation.DictationRunner
import ir.vandad.note.dictation.DictationSession
import ir.vandad.note.dictation.SherpaStreamingSpeechEngine
import ir.vandad.note.dictation.StreamingSpeechEngine
import ir.vandad.note.ocr.OcrJobManager
import ir.vandad.note.ocr.OcrJobState
import ir.vandad.note.ocr.OcrLanguage
import ir.vandad.note.ocr.insertOcrTextIntoNote
import ir.vandad.note.ui.ocr.OcrPreviewDialog
import ir.vandad.note.ui.photo.CameraCaptureDialog
import ir.vandad.note.ui.photo.PhotoBusyDialog
import ir.vandad.note.ui.photo.PhotoEditorDialog
import ir.vandad.note.ui.photo.PhotoProcessor
import ir.vandad.note.ui.photo.PhotoSourceDialog
import ir.vandad.note.ui.photo.ScanSourceDialog
import ir.vandad.note.ui.scanner.ScannerDialog
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.voice.MediaRecorderVoiceRecorder
import ir.vandad.note.ui.voice.VoicePlaybackFactory
import ir.vandad.note.ui.voice.VoiceRecordDialog
import ir.vandad.note.ui.voice.VoiceRecorderEngine
import ir.vandad.note.ui.whisper.WhisperConvertDialog
import ir.vandad.note.util.formatDateTime
import ir.vandad.note.whisper.WhisperJobManager
import ir.vandad.note.whisper.WhisperJobState
import ir.vandad.note.whisper.WhisperLanguage
import ir.vandad.note.whisper.WhisperModelInfo
import ir.vandad.note.whisper.WhisperModelState
import ir.vandad.note.whisper.insertWhisperText
import ir.vandad.note.util.persianCount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EditorRoute(
    courseId: String,
    noteId: String,
    onBack: () -> Unit,
) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor_${courseId}_$noteId",
        factory = EditorViewModel.factory(courseId, noteId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val app = LocalContext.current.applicationContext as NoteApplication
    val editorTextScale by app.settings.editorTextScale.collectAsStateWithLifecycle()
    val imageLoader = remember(courseId) { NoteImageLoader(app.vault, courseId) }
    val voiceLoader = remember(courseId) { NoteVoiceLoader(app.vault, courseId) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Save when the app goes to background and when the screen is closed.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.saveNow()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.saveOnExit()
        }
    }

    EditorScreen(
        state = state,
        onBack = onBack,
        onTextChange = viewModel::onTextChange,
        onSave = viewModel::saveNow,
        editorTextScale = editorTextScale,
        loadImage = imageLoader::load,
        onSaveImage = viewModel::saveImageJpeg,
        loadVoice = voiceLoader::load,
        onSaveVoice = viewModel::saveVoice,
        onDeleteVoiceAsset = viewModel::deleteVoiceAsset,
        dictationEngineFactory = { app.dictationEngine },
        whisperModelStore = app.whisperModelStore,
        whisperJobManager = app.whisperJobManager,
        ocrJobManager = app.ocrJobManager,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    initialMode: EditorMode = EditorMode.LIVE,
    editorTextScale: Float = 1f,
    loadImage: suspend (String) -> ImageBitmap? = { null },
    onSaveImage: suspend (ByteArray) -> String? = { null },
    loadVoice: suspend (String) -> NoteVoiceData? = { null },
    onSaveVoice: suspend (ByteArray, Long) -> String? = { _, _ -> null },
    onDeleteVoiceAsset: suspend (String) -> Unit = {},
    voiceRecorderFactory: (() -> VoiceRecorderEngine)? = null,
    voicePlaybackFactory: VoicePlaybackFactory? = null,
    dictationEngineFactory: (() -> StreamingSpeechEngine)? = null,
    dictationAudioFactory: (() -> AudioInput)? = null,
    initialDictationLanguage: DictationLanguage = DictationLanguage.AUTO,
    dictationWorkerDispatcher: CoroutineDispatcher = Dispatchers.Default,
    dictationCallbackDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    whisperModelStore: WhisperModelState? = null,
    whisperJobManager: WhisperJobManager? = null,
    whisperAudioPicker: ((onPicked: (Uri, String) -> Unit) -> Unit)? = null,
    ocrJobManager: OcrJobManager? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val density = LocalDensity.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val fallbackWhisperModel = remember { MutableStateFlow<WhisperModelInfo?>(null) }
    val fallbackWhisperJob = remember { MutableStateFlow<WhisperJobState>(WhisperJobState.Idle) }
    val whisperModel by (whisperModelStore?.model ?: fallbackWhisperModel).collectAsStateWithLifecycle()
    val whisperJobState by (whisperJobManager?.state ?: fallbackWhisperJob).collectAsStateWithLifecycle()
    val fallbackOcrJob = remember { MutableStateFlow<OcrJobState>(OcrJobState.Idle) }
    val ocrJobState by (ocrJobManager?.state ?: fallbackOcrJob).collectAsStateWithLifecycle()
    var showOcr by remember { mutableStateOf(false) }
    var ocrLanguage by remember { mutableStateOf(OcrLanguage.AUTO) }
    var ocrSource by remember { mutableStateOf<Bitmap?>(null) }
    var showWhisper by remember { mutableStateOf(false) }
    var selectedWhisperUri by remember { mutableStateOf<Uri?>(null) }
    var selectedWhisperName by remember { mutableStateOf<String?>(null) }
    var selectedWhisperSize by remember { mutableStateOf<Long?>(null) }
    var whisperLanguage by remember { mutableStateOf(WhisperLanguage.AUTO) }
    var showPhotoSource by remember { mutableStateOf(false) }
    var showScanSource by remember { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    var captureForScan by remember { mutableStateOf(false) }
    var photoToEdit by remember { mutableStateOf<Bitmap?>(null) }
    var scannerSource by remember { mutableStateOf<Bitmap?>(null) }
    var photoBusyLabel by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<NoteImageViewerState?>(null) }
    var voiceTarget by remember { mutableStateOf<VoiceRecordTarget?>(null) }
    var voiceBusyLabel by remember { mutableStateOf<String?>(null) }
    val imageAlt = stringResource(R.string.image_alt_default)
    val photoLoadingLabel = stringResource(R.string.photo_busy_loading)
    val photoSavingLabel = stringResource(R.string.photo_busy_saving)
    val photoGalleryError = stringResource(R.string.photo_gallery_error)
    val photoSaveError = stringResource(R.string.photo_save_error)
    val voiceSavingLabel = stringResource(R.string.voice_busy_saving)
    val voiceSaveError = stringResource(R.string.voice_save_error)

    val whisperAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val (name, size) = withContext(Dispatchers.IO) {
                    queryPickedAudio(context.contentResolver, uri)
                }
                selectedWhisperUri = uri
                selectedWhisperName = name
                selectedWhisperSize = size
                whisperJobManager?.clearFinished()
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val forScan = captureForScan
        captureForScan = false
        if (uri != null) {
            scope.launch {
                photoBusyLabel = photoLoadingLabel
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                }
                val bitmap = bytes?.let {
                    withContext(Dispatchers.Default) { PhotoProcessor.decodeBitmapBlocking(it) }
                }
                photoBusyLabel = null
                if (bitmap != null) {
                    if (forScan) scannerSource = bitmap else photoToEdit = bitmap
                } else {
                    snackbarHostState.showSnackbar(photoGalleryError)
                }
            }
        }
    }

    var editorValue by remember(state.title) { mutableStateOf<TextFieldValue?>(null) }
    var mode by remember(state.title) { mutableStateOf(initialMode) }
    var focusToken by remember { mutableIntStateOf(0) }
    var focusRequest by remember { mutableStateOf<EditorFocusRequest?>(null) }
    var searchOpen by remember(state.title) { mutableStateOf(false) }
    var query by remember(state.title) { mutableStateOf("") }
    var matchIndex by remember(state.title) { mutableIntStateOf(0) }
    var dictationSession by remember { mutableStateOf<DictationSession?>(null) }
    var dictationPhase by remember { mutableStateOf(DictationPhase.IDLE) }
    var dictationLanguage by remember { mutableStateOf(initialDictationLanguage) }
    var dictationPartial by remember { mutableStateOf("") }
    var dictationDetected by remember { mutableStateOf<DetectedLanguage?>(null) }
    var externalRevision by remember { mutableIntStateOf(0) }
    val placeholder = stringResource(R.string.editor_placeholder)
    val dictationPermissionDenied = stringResource(R.string.dictation_permission_denied)
    val value = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
    val matches = remember(value.text, query) { findNoteMatches(value.text, query) }
    val safeMatchIndex = if (matches.isEmpty()) -1 else matchIndex.coerceIn(0, matches.lastIndex)
    val dictationRunner = remember {
        DictationRunner(
            engineProvider = {
                dictationEngineFactory?.invoke()
                    ?: SherpaStreamingSpeechEngine(context.applicationContext)
            },
            audioProvider = { dictationAudioFactory?.invoke() ?: AndroidAudioInput() },
            workerDispatcher = dictationWorkerDispatcher,
            callbackDispatcher = dictationCallbackDispatcher,
        )
    }

    fun currentEditorValue(): TextFieldValue = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))

    fun syncDictationPreview(session: DictationSession?) {
        dictationPartial = session?.lastRawText.orEmpty()
        dictationDetected = session?.detectedLanguage
    }

    /** Applies text that did not come from dictation (toolbar, photos, voices, search). */
    fun applyExternalEditorChange(updated: TextFieldValue, requestFocus: Boolean = false) {
        val session = dictationSession
        if (session != null && !session.isFinished) {
            session.onManualEditorChange(updated.text, updated.selection)
            syncDictationPreview(session)
        }
        editorValue = updated
        onTextChange(updated.text)
        externalRevision += 1
        if (requestFocus) {
            focusToken += 1
            focusRequest = EditorFocusRequest(updated.selection.min, focusToken)
        }
    }

    // Local-dictation control functions are declared before the launcher below.
    fun stopDictation() {
        when (dictationPhase) {
            DictationPhase.LOADING, DictationPhase.LISTENING -> {
                dictationPhase = DictationPhase.STOPPING
                dictationRunner.stop()
            }

            DictationPhase.ERROR -> dictationPhase = DictationPhase.IDLE
            else -> Unit
        }
    }

    fun beginDictation() {
        if (dictationPhase == DictationPhase.LOADING ||
            dictationPhase == DictationPhase.LISTENING ||
            dictationPhase == DictationPhase.STOPPING
        ) {
            return
        }
        val current = currentEditorValue()
        val session = DictationSession(current.text, current.selection, dictationLanguage)
        dictationSession = session
        dictationPartial = ""
        dictationDetected = null
        dictationPhase = DictationPhase.LOADING
        // Make sure an editable block is active and the keyboard/caret is ready.
        focusToken += 1
        focusRequest = EditorFocusRequest(current.selection.min, focusToken)
        dictationRunner.start(
            scope = scope,
            onUpdate = { update ->
                val active = dictationSession
                if (active === session) {
                    val updated = active.onSpeechUpdate(update, currentEditorValue())
                    if (updated != null) {
                        editorValue = updated
                        onTextChange(updated.text)
                        externalRevision += 1
                    }
                    dictationPartial = active.lastRawText
                    dictationDetected = active.detectedLanguage
                }
            },
            onPhase = { phase ->
                when (phase) {
                    DictationPhase.LOADING -> dictationPhase = DictationPhase.LOADING
                    DictationPhase.LISTENING -> dictationPhase = DictationPhase.LISTENING
                    DictationPhase.ERROR -> if (dictationSession === session) {
                        session.finish()
                        dictationSession = null
                        syncDictationPreview(null)
                        dictationPhase = DictationPhase.ERROR
                    }

                    DictationPhase.IDLE -> if (dictationSession === session) {
                        session.finish()
                        dictationSession = null
                        syncDictationPreview(null)
                        dictationPhase = DictationPhase.IDLE
                        onSave()
                    }

                    DictationPhase.STOPPING -> dictationPhase = DictationPhase.STOPPING
                }
            },
        )
    }

    fun selectDictationLanguage(mode: DictationLanguage) {
        dictationLanguage = mode
        val session = dictationSession
        if (session != null && !session.isFinished) {
            session.setLanguage(mode)
            syncDictationPreview(session)
        }
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            beginDictation()
        } else {
            scope.launch { snackbarHostState.showSnackbar(dictationPermissionDenied) }
        }
    }

    fun onDictateClick() {
        if (dictationPhase == DictationPhase.LOADING || dictationPhase == DictationPhase.LISTENING) {
            stopDictation()
            return
        }
        if (dictationPhase == DictationPhase.STOPPING) return
        if (dictationPhase == DictationPhase.ERROR) dictationPhase = DictationPhase.IDLE
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginDictation()
        } else {
            runCatching { recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                .onFailure { scope.launch { snackbarHostState.showSnackbar(dictationPermissionDenied) } }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, dictationRunner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopDictation()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            dictationRunner.stop()
            dictationSession?.finish()
        }
    }

    fun beginOcr(bitmap: Bitmap) {
        val manager = ocrJobManager ?: return
        ocrSource = bitmap
        ocrLanguage = OcrLanguage.AUTO
        manager.clearFinished()
        showOcr = true
        manager.start(bitmap, ocrLanguage)
    }

    fun addEditedPhoto(edited: Bitmap) {
        photoBusyLabel = photoSavingLabel
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { PhotoProcessor.encodeJpeg(edited) }
            val savedPath = if (bytes.isNotEmpty()) onSaveImage(bytes) else null
            if (savedPath != null) {
                val current = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
                val updated = insertImageMarkdown(current.text, current.selection, savedPath, imageAlt)
                applyExternalEditorChange(updated)
            } else {
                snackbarHostState.showSnackbar(photoSaveError)
            }
            photoBusyLabel = null
        }
    }

    /** Saves the edited/scanned image as a block at the caret, then starts OCR on it. */
    fun addPhotoAndStartOcr(edited: Bitmap) {
        photoBusyLabel = photoSavingLabel
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { PhotoProcessor.encodeJpeg(edited) }
            val savedPath = if (bytes.isNotEmpty()) onSaveImage(bytes) else null
            if (savedPath != null) {
                val current = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
                val updated = insertImageMarkdown(current.text, current.selection, savedPath, imageAlt)
                applyExternalEditorChange(updated)
                photoBusyLabel = null
                beginOcr(edited)
            } else {
                photoBusyLabel = null
                snackbarHostState.showSnackbar(photoSaveError)
            }
        }
    }

    fun dismissOcrDialog() {
        if (ocrJobState is OcrJobState.Working) {
            ocrJobManager?.cancel()
        } else {
            ocrJobManager?.clearFinished()
        }
        showOcr = false
        ocrSource = null
    }

    fun addVoiceRecording(target: VoiceRecordTarget, bytes: ByteArray, durationMs: Long) {
        voiceBusyLabel = voiceSavingLabel
        scope.launch {
            val savedPath = if (bytes.isNotEmpty()) onSaveVoice(bytes, durationMs) else null
            if (savedPath == null) {
                snackbarHostState.showSnackbar(voiceSaveError)
            } else {
                val current = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
                when (target) {
                    VoiceRecordTarget.Insert -> {
                        val updated = insertVoiceMarkdown(current.text, current.selection, savedPath)
                        applyExternalEditorChange(updated)
                    }

                    is VoiceRecordTarget.Replace -> {
                        val oldPath = target.voice.path
                        val newText = replaceVoiceMarkdown(current.text, oldPath, savedPath)
                        if (newText != null) {
                            val caret = voiceLineEndOffset(newText, savedPath)
                            applyExternalEditorChange(TextFieldValue(newText, TextRange(caret)))
                            if (!containsVoiceReference(newText, oldPath)) onDeleteVoiceAsset(oldPath)
                        } else {
                            val updated = insertVoiceMarkdown(current.text, current.selection, savedPath)
                            applyExternalEditorChange(updated)
                            if (!containsVoiceReference(updated.text, oldPath)) onDeleteVoiceAsset(oldPath)
                        }
                    }
                }
            }
            voiceBusyLabel = null
        }
    }

    fun deleteVoice(voice: NoteVoiceBlock) {
        val current = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
        val updated = removeVoiceMarkdown(current.text, voice.path)
        if (updated == current.text) return
        val caret = current.selection.min.coerceIn(0, updated.length)
        applyExternalEditorChange(TextFieldValue(updated, TextRange(caret)))
        if (!containsVoiceReference(updated, voice.path)) {
            scope.launch { onDeleteVoiceAsset(voice.path) }
        }
    }

    fun renameVoice(voice: NoteVoiceBlock, label: String) {
        val current = editorValue ?: TextFieldValue(state.text, TextRange(state.text.length))
        val updated = setVoiceLabelMarkdown(current.text, voice.path, label) ?: return
        val caret = current.selection.min.coerceIn(0, updated.length)
        applyExternalEditorChange(TextFieldValue(updated, TextRange(caret)))
    }

    fun jumpToMatch(target: Int) {
        val match = matches.getOrNull(target) ?: return
        applyExternalEditorChange(
            TextFieldValue(value.text, TextRange(match.start, match.end)),
            requestFocus = true,
        )
    }

    fun dismissWhisperDialog() {
        showWhisper = false
        if (whisperJobState !is WhisperJobState.Working) {
            selectedWhisperUri = null
            selectedWhisperName = null
            selectedWhisperSize = null
            whisperJobManager?.clearFinished()
        }
    }

    fun moveMatch(delta: Int) {
        if (matches.isEmpty()) return
        val next = (safeMatchIndex + delta + matches.size) % matches.size
        matchIndex = next
        jumpToMatch(next)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (dictationPhase == DictationPhase.LOADING || dictationPhase == DictationPhase.LISTENING) {
                                dictationPhase = DictationPhase.STOPPING
                                dictationRunner.stop()
                            }
                            dictationSession?.finish()
                            onSave()
                            onBack()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colorScheme.onSurface,
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.title.ifEmpty { stringResource(R.string.note_new) },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!state.loading && !state.missing) {
                            SaveStatus(state.saveState)
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            stopDictation()
                            focusManager.clearFocus()
                            showWhisper = true
                        },
                        modifier = Modifier.testTag("editor-whisper-button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = stringResource(R.string.settings_whisper_section),
                            tint = if (whisperJobState is WhisperJobState.Working) colorScheme.primary else colors.muted,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (!searchOpen) stopDictation()
                            searchOpen = !searchOpen
                            if (!searchOpen) {
                                query = ""
                                matchIndex = 0
                                externalRevision += 1
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.editor_search),
                            tint = if (searchOpen) colorScheme.primary else colors.muted,
                        )
                    }
                    IconButton(
                        onClick = {
                            stopDictation()
                            mode = if (mode == EditorMode.LIVE) EditorMode.SOURCE else EditorMode.LIVE
                            focusRequest = null
                        },
                    ) {
                        Icon(
                            imageVector = if (mode == EditorMode.LIVE) Icons.Rounded.Code else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (mode == EditorMode.LIVE) R.string.editor_mode_source else R.string.editor_mode_live,
                            ),
                            tint = colors.muted,
                        )
                    }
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
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                state.loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                state.missing -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.note_missing),
                                style = MaterialTheme.typography.titleLarge,
                                color = colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = onBack,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                ),
                            ) {
                                Text(stringResource(R.string.note_missing_action))
                            }
                        }
                    }
                }

                else -> {
                    if (searchOpen) {
                        NoteSearchBar(
                            query = query,
                            onQueryChange = {
                                query = it
                                matchIndex = 0
                            },
                            currentIndex = safeMatchIndex,
                            total = matches.size,
                            onPrevious = { moveMatch(-1) },
                            onNext = { moveMatch(1) },
                            onClose = {
                                searchOpen = false
                                query = ""
                                matchIndex = 0
                            },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.note_meta, formatDateTime(state.updatedAt)),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                            color = colors.muted,
                        )
                        Spacer(Modifier.height(10.dp))
                        val onEditorChange: (TextFieldValue) -> Unit = { newValue ->
                            editorValue = newValue
                            val session = dictationSession
                            if (session != null && !session.isFinished) {
                                session.onManualEditorChange(newValue.text, newValue.selection)
                                syncDictationPreview(session)
                            }
                            onTextChange(newValue.text)
                        }
                        CompositionLocalProvider(
                            LocalDensity provides Density(
                                density = density.density,
                                fontScale = density.fontScale * editorTextScale,
                            ),
                        ) {
                            when (mode) {
                                EditorMode.LIVE -> ObsidianEditor(
                                    value = value,
                                    onValueChange = onEditorChange,
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = placeholder,
                                    focusRequest = focusRequest,
                                    externalRevision = externalRevision,
                                    loadImage = loadImage,
                                    onImageClick = { imageBlock, bitmap ->
                                        viewer = NoteImageViewerState(
                                            alt = imageBlock.alt,
                                            path = imageBlock.path,
                                            image = bitmap,
                                        )
                                    },
                                    loadVoice = loadVoice,
                                    voicePlaybackFactory = voicePlaybackFactory,
                                    onVoiceRename = { voice, label -> renameVoice(voice, label) },
                                    onVoiceReplace = { voice ->
                                        focusManager.clearFocus()
                                        voiceTarget = VoiceRecordTarget.Replace(voice)
                                    },
                                    onVoiceDelete = { voice -> deleteVoice(voice) },
                                )

                                EditorMode.SOURCE -> MarkdownSourceEditor(
                                    value = value,
                                    onValueChange = onEditorChange,
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = placeholder,
                                    focusRequest = focusRequest,
                                )
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                    }
                    if (dictationPhase != DictationPhase.IDLE) {
                        DictationPanel(
                            phase = dictationPhase,
                            language = dictationLanguage,
                            detected = dictationDetected,
                            partial = dictationPartial,
                            onSelectLanguage = { mode -> selectDictationLanguage(mode) },
                            onStop = { stopDictation() },
                        )
                    }
                    FormattingBar(
                        onAction = { action ->
                            val updated = applyMarkup(value, action)
                            applyExternalEditorChange(updated, requestFocus = true)
                        },
                        onAddPhoto = {
                            stopDictation()
                            focusManager.clearFocus()
                            showPhotoSource = true
                        },
                        onAddVoice = {
                            stopDictation()
                            focusManager.clearFocus()
                            voiceTarget = VoiceRecordTarget.Insert
                        },
                        dictationActive = dictationPhase == DictationPhase.LOADING ||
                            dictationPhase == DictationPhase.LISTENING ||
                            dictationPhase == DictationPhase.STOPPING,
                        dictationBusy = dictationPhase == DictationPhase.LOADING ||
                            dictationPhase == DictationPhase.STOPPING,
                        onDictate = { onDictateClick() },
                    )
                }
            }
        }
    }

    if (showPhotoSource) {
        PhotoSourceDialog(
            onDismiss = { showPhotoSource = false },
            onCamera = {
                showPhotoSource = false
                captureForScan = false
                showCamera = true
            },
            onGallery = {
                showPhotoSource = false
                captureForScan = false
                runCatching {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar(photoGalleryError) }
                }
            },
            onScan = {
                showPhotoSource = false
                showScanSource = true
            },
        )
    }

    if (showScanSource) {
        ScanSourceDialog(
            onDismiss = { showScanSource = false },
            onCamera = {
                showScanSource = false
                captureForScan = true
                showCamera = true
            },
            onGallery = {
                showScanSource = false
                captureForScan = true
                runCatching {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }.onFailure {
                    captureForScan = false
                    scope.launch { snackbarHostState.showSnackbar(photoGalleryError) }
                }
            },
        )
    }

    if (showCamera) {
        CameraCaptureDialog(
            onDismiss = {
                showCamera = false
                captureForScan = false
            },
            onCaptured = { bitmap ->
                showCamera = false
                val forScan = captureForScan
                captureForScan = false
                scope.launch {
                    photoBusyLabel = photoLoadingLabel
                    val limited = withContext(Dispatchers.Default) {
                        PhotoProcessor.scaleToMax(bitmap, PhotoProcessor.MAX_DECODE_DIMENSION)
                    }
                    photoBusyLabel = null
                    if (forScan) scannerSource = limited else photoToEdit = limited
                }
            },
        )
    }

    photoToEdit?.let { source ->
        PhotoEditorDialog(
            source = source,
            onDismiss = { photoToEdit = null },
            onApply = { edited ->
                photoToEdit = null
                addEditedPhoto(edited)
            },
            onOcr = if (ocrJobManager != null) {
                { edited ->
                    photoToEdit = null
                    addPhotoAndStartOcr(edited)
                }
            } else {
                null
            },
        )
    }

    scannerSource?.let { source ->
        ScannerDialog(
            source = source,
            onDismiss = { scannerSource = null },
            onApply = { edited ->
                scannerSource = null
                addEditedPhoto(edited)
            },
            onOcr = if (ocrJobManager != null) {
                { edited ->
                    scannerSource = null
                    addPhotoAndStartOcr(edited)
                }
            } else {
                null
            },
        )
    }

    viewer?.let { currentViewer ->
        NoteImageViewerDialog(
            state = currentViewer,
            onDismiss = { viewer = null },
            onOcr = if (ocrJobManager != null) {
                {
                    viewer = null
                    val bitmap = runCatching { currentViewer.image.asAndroidBitmap() }.getOrNull()
                    if (bitmap != null) beginOcr(bitmap)
                }
            } else {
                null
            },
        )
    }

    if (showOcr) {
        OcrPreviewDialog(
            state = ocrJobState,
            language = ocrLanguage,
            image = remember(ocrSource) { ocrSource?.asImageBitmap() },
            onLanguageChange = { ocrLanguage = it },
            onCancel = { ocrJobManager?.cancel() },
            onRetry = {
                val source = ocrSource
                val manager = ocrJobManager
                if (source != null && manager != null) {
                    manager.clearFinished()
                    manager.start(source, ocrLanguage)
                }
            },
            onInsert = { text ->
                val current = currentEditorValue()
                applyExternalEditorChange(insertOcrTextIntoNote(current, text), requestFocus = true)
                onSave()
                ocrJobManager?.clearFinished()
                showOcr = false
                ocrSource = null
            },
            onDismiss = { dismissOcrDialog() },
        )
    }

    voiceTarget?.let { target ->
        VoiceRecordDialog(
            replacing = target is VoiceRecordTarget.Replace,
            recorderFactory = voiceRecorderFactory ?: { MediaRecorderVoiceRecorder(context) },
            onDismiss = { voiceTarget = null },
            onRecorded = { bytes, durationMs ->
                val currentTarget = voiceTarget
                voiceTarget = null
                if (currentTarget != null) addVoiceRecording(currentTarget, bytes, durationMs)
            },
        )
    }

    photoBusyLabel?.let { label ->
        PhotoBusyDialog(label = label)
    }

    voiceBusyLabel?.let { label ->
        PhotoBusyDialog(label = label)
    }

    if (showWhisper) {
        WhisperConvertDialog(
            state = whisperJobState,
            model = whisperModel,
            selectedAudioName = selectedWhisperName,
            selectedAudioSize = selectedWhisperSize,
            language = whisperLanguage,
            onLanguageChange = { whisperLanguage = it },
            onPickAudio = {
                val picker = whisperAudioPicker
                if (picker != null) {
                    picker { uri, name ->
                        selectedWhisperUri = uri
                        selectedWhisperName = name
                        selectedWhisperSize = null
                        whisperJobManager?.clearFinished()
                    }
                } else {
                    val audioPickError = "انتخاب فایل صوتی ممکن نشد."
                    runCatching { whisperAudioLauncher.launch(arrayOf("audio/*")) }
                        .onFailure { scope.launch { snackbarHostState.showSnackbar(audioPickError) } }
                }
            },
            onStart = {
                val uri = selectedWhisperUri
                val name = selectedWhisperName
                if (uri != null && name != null) {
                    val manager = whisperJobManager
                    if (manager != null) {
                        manager.start(uri, name, whisperLanguage)
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar(WhisperJobManager.MISSING_MODEL_MESSAGE)
                        }
                    }
                }
            },
            onCancel = { whisperJobManager?.cancel() },
            onInsert = { text ->
                val current = currentEditorValue()
                applyExternalEditorChange(insertWhisperText(current, text), requestFocus = true)
                onSave()
                selectedWhisperUri = null
                selectedWhisperName = null
                selectedWhisperSize = null
                whisperJobManager?.clearFinished()
                showWhisper = false
            },
            onDismiss = { dismissWhisperDialog() },
        )
    }
}

private fun queryPickedAudio(resolver: ContentResolver, uri: Uri): Pair<String, Long?> {
    var name: String? = null
    var size: Long? = null
    runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    name = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
    }
    val fallback = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "audio"
    return (name?.takeIf { it.isNotBlank() } ?: fallback) to size?.takeIf { it > 0L }
}

private sealed interface VoiceRecordTarget {
    data object Insert : VoiceRecordTarget
    data class Replace(val voice: NoteVoiceBlock) : VoiceRecordTarget
}

@Composable
private fun NoteSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    currentIndex: Int,
    total: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val searchPlaceholder = stringResource(R.string.editor_search_placeholder)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colorScheme.surface,
    ) {
        Column {
            HorizontalDivider(color = colors.border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("note-search-field"),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
                    cursorBrush = SolidColor(colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = searchPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.muted,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                Text(
                    text = if (total == 0) {
                        stringResource(R.string.editor_search_none)
                    } else {
                        stringResource(
                            R.string.editor_search_count,
                            persianCount(currentIndex + 1),
                            persianCount(total),
                        )
                    },
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = colors.muted,
                    modifier = Modifier.testTag("note-search-count"),
                )
                IconButton(onClick = onPrevious, enabled = total > 0) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_search_prev),
                        tint = if (total > 0) colorScheme.onSurface else colors.muted.copy(alpha = 0.4f),
                    )
                }
                IconButton(onClick = onNext, enabled = total > 0) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_search_next),
                        tint = if (total > 0) colorScheme.onSurface else colors.muted.copy(alpha = 0.4f),
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.editor_search_close),
                        tint = colors.muted,
                    )
                }
            }
            HorizontalDivider(color = colors.border, thickness = 1.dp)
        }
    }
}

@Composable
private fun SaveStatus(saveState: SaveState) {
    val colors = NoteTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val text: String
    val tint = when (saveState) {
        SaveState.SAVED -> {
            text = stringResource(R.string.save_saved)
            colors.success
        }

        SaveState.SAVING -> {
            text = stringResource(R.string.save_saving)
            colors.muted
        }

        SaveState.ERROR -> {
            text = stringResource(R.string.save_error)
            colorScheme.error
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Medium),
            color = tint,
        )
    }
}

private data class ToolbarItem(
    val action: MarkupAction,
    val labelRes: Int,
    val icon: ImageVector,
)

private val toolbarItems = listOf(
    ToolbarItem(MarkupAction.HEADING, R.string.fmt_heading, Icons.Rounded.Title),
    ToolbarItem(MarkupAction.BOLD, R.string.fmt_bold, Icons.Rounded.FormatBold),
    ToolbarItem(MarkupAction.ITALIC, R.string.fmt_italic, Icons.Rounded.FormatItalic),
    ToolbarItem(MarkupAction.LIST, R.string.fmt_list, Icons.AutoMirrored.Rounded.FormatListBulleted),
    ToolbarItem(MarkupAction.CHECKBOX, R.string.fmt_checklist, Icons.Rounded.Checklist),
    ToolbarItem(MarkupAction.QUOTE, R.string.fmt_quote, Icons.Rounded.FormatQuote),
    ToolbarItem(MarkupAction.CODE, R.string.fmt_code, Icons.Rounded.Code),
    ToolbarItem(MarkupAction.FORMULA, R.string.fmt_formula, Icons.Rounded.Functions),
    ToolbarItem(MarkupAction.TABLE, R.string.fmt_table, Icons.Rounded.TableChart),
)

@Composable
private fun FormattingBar(
    onAction: (MarkupAction) -> Unit,
    onAddPhoto: () -> Unit,
    onAddVoice: () -> Unit,
    dictationActive: Boolean,
    dictationBusy: Boolean,
    onDictate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
    ) {
        Column {
            HorizontalDivider(color = colors.border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pinned next to the keyboard so live dictation is always one tap away.
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (dictationActive) colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                        )
                        .clickable(onClick = onDictate)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("fmt-dictate"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (dictationBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colorScheme.primary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardVoice,
                            contentDescription = null,
                            tint = if (dictationActive) colorScheme.primary else colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.fmt_dictate),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (dictationActive) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (dictationActive) colorScheme.primary else colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                toolbarItems.forEach { item ->
                    FormattingButton(item = item, onClick = { onAction(item.action) })
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onAddPhoto)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("fmt-image"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.fmt_image),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onAddVoice)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("fmt-voice"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.fmt_voice),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurface,
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun FormattingButton(item: ToolbarItem, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(item.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurface,
        )
    }
}
