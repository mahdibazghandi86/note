package ir.vandad.note.whisper

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the user-selected GGML Whisper model in the app's private storage.
 *
 * The model file comes from the system file picker (SAF). Nothing is downloaded
 * and the model is never stored in the APK or in git.
 */
class WhisperModelStore(context: Context) : WhisperModelState {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val modelDir = File(appContext.filesDir, MODEL_DIR_NAME)
    private val modelFile = File(modelDir, MODEL_FILE_NAME)
    private val installLock = AtomicBoolean(false)

    private val _model = MutableStateFlow(readModel())
    override val model: StateFlow<WhisperModelInfo?> = _model.asStateFlow()

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing.asStateFlow()

    /**
     * Copies the picked model into app storage atomically and activates it.
     * Fails when the picked file is empty, too small to be a model, or cannot be read.
     */
    suspend fun installFromUri(uri: Uri): Result<WhisperModelInfo> {
        if (!installLock.compareAndSet(false, true)) {
            return Result.failure(IOException("Model install is already running"))
        }
        _installing.value = true
        return try {
            val info = withContext(Dispatchers.IO) {
                val displayName = queryDisplayName(appContext.contentResolver, uri) ?: MODEL_FILE_NAME
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: throw IOException("Cannot open picked model")
                val temp = File(modelDir, "$MODEL_FILE_NAME.tmp")
                try {
                    modelDir.mkdirs()
                    if (temp.exists()) temp.delete()
                    input.use { source ->
                        FileOutputStream(temp).use { target ->
                            source.copyTo(target, COPY_BUFFER_BYTES)
                        }
                    }
                    if (temp.length() < MIN_MODEL_BYTES) {
                        throw IOException("Picked file is too small to be a Whisper model")
                    }
                    if (modelFile.exists()) modelFile.delete()
                    if (!temp.renameTo(modelFile)) {
                        throw IOException("Cannot activate picked model")
                    }
                    val now = System.currentTimeMillis()
                    val size = modelFile.length()
                    prefs.edit()
                        .putString(KEY_NAME, displayName)
                        .putLong(KEY_SIZE, size)
                        .putLong(KEY_INSTALLED_AT, now)
                        .apply()
                    WhisperModelInfo(
                        name = displayName,
                        sizeBytes = size,
                        path = modelFile.absolutePath,
                        installedAt = now,
                    )
                } catch (t: Throwable) {
                    runCatching { temp.delete() }
                    throw t
                }
            }
            _model.value = info
            Result.success(info)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _installing.value = false
            installLock.set(false)
        }
    }

    /** Removes the installed model and its metadata. */
    fun delete() {
        runCatching { modelFile.delete() }
        runCatching { File(modelDir, "$MODEL_FILE_NAME.tmp").delete() }
        prefs.edit().clear().apply()
        _model.value = null
    }

    private fun readModel(): WhisperModelInfo? {
        if (!modelFile.exists() || modelFile.length() <= 0L) return null
        val name = prefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() } ?: MODEL_FILE_NAME
        return WhisperModelInfo(
            name = name,
            sizeBytes = modelFile.length(),
            path = modelFile.absolutePath,
            installedAt = prefs.getLong(KEY_INSTALLED_AT, 0L),
        )
    }

    companion object {
        const val MODEL_FILE_NAME = "ggml-model.bin"
        private const val MODEL_DIR_NAME = "whisper"
        private const val PREFS_NAME = "note_whisper_model"
        private const val KEY_NAME = "name"
        private const val KEY_SIZE = "size"
        private const val KEY_INSTALLED_AT = "installed_at"
        private const val COPY_BUFFER_BYTES = 1024 * 1024

        // Real Whisper GGML models are at least tens of megabytes. This only
        // catches accidental tiny files early; the native loader validates the model.
        private const val MIN_MODEL_BYTES = 1_000_000L

        fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
            val fromProvider = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
            return fromProvider?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        }
    }
}
