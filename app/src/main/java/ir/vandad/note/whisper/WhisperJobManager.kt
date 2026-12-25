package ir.vandad.note.whisper

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.CancellationException as JavaCancellationException

/**
 * Runs one high-quality file transcription at a time.
 *
 * The manager lives in the Application, so the job survives leaving the
 * editor screen. A foreground service keeps the process alive while it runs;
 * the conversion screen only observes [state].
 */
class WhisperJobManager(
    private val modelInfoProvider: () -> WhisperModelInfo?,
    private val engineProvider: () -> WhisperEngine,
    private val decoder: AudioDecoder,
    private val audioCopier: suspend (Uri, File) -> Unit,
    private val workDirProvider: () -> File,
    private val notifier: WhisperJobNotifier,
    jobDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + jobDispatcher)
    private val lock = Any()
    private var job: Job? = null
    private var generation = 0

    private val _state = MutableStateFlow<WhisperJobState>(WhisperJobState.Idle)
    val state: StateFlow<WhisperJobState> = _state.asStateFlow()

    /**
     * Starts transcription. Returns false when another job is running or when
     * no model is installed; in the missing-model case [state] becomes Failed.
     */
    fun start(audioUri: Uri, audioName: String, language: WhisperLanguage): Boolean {
        val model = modelInfoProvider()
        val cleanName = audioName.trim().ifEmpty { "audio" }
        synchronized(lock) {
            if (_state.value is WhisperJobState.Working) return false
            if (model == null) {
                _state.value = WhisperJobState.Failed(cleanName, language, MISSING_MODEL_MESSAGE)
                return false
            }
            generation += 1
            val myGeneration = generation
            _state.value = WhisperJobState.Working(
                audioName = cleanName,
                language = language,
                stage = WhisperStage.COPYING,
                progress = 0f,
            )
            val serviceStarted = runCatching { notifier.start() }
            if (serviceStarted.isFailure) {
                _state.value = WhisperJobState.Failed(cleanName, language, SERVICE_ERROR_MESSAGE)
                return false
            }
            job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                runJob(myGeneration, model, audioUri, cleanName, language)
            }
        }
        return true
    }

    /** Requests cancellation. A native chunk in progress finishes first. */
    fun cancel() {
        synchronized(lock) {
            val current = _state.value as? WhisperJobState.Working ?: return
            if (current.cancelling) return
            _state.value = current.copy(cancelling = true)
            job?.cancel()
        }
    }

    /** Clears Done/Failed/Cancelled after the result is inserted or dismissed. */
    fun clearFinished() {
        synchronized(lock) {
            if (_state.value !is WhisperJobState.Working) {
                _state.value = WhisperJobState.Idle
            }
        }
    }

    private suspend fun runJob(
        myGeneration: Int,
        model: WhisperModelInfo,
        audioUri: Uri,
        audioName: String,
        language: WhisperLanguage,
    ) {
        val workDir = File(workDirProvider(), "job-${myGeneration}-${System.currentTimeMillis()}")
        var session: WhisperTranscriptionSession? = null
        var stage = WhisperStage.COPYING
        try {
            workDir.mkdirs()
            val input = File(workDir, "input.audio")
            updateWorking(myGeneration, stage, 0f)
            audioCopier(audioUri, input)
            currentCoroutineContext().ensureActive()
            if (input.length() <= 0L) {
                throw WhisperJobException("فایل صوتی خالی یا خواندنی نیست.")
            }
            updateWorking(myGeneration, WhisperStage.COPYING, 0.04f)

            stage = WhisperStage.DECODING
            val chunks = decoder.decode(input, workDir) { fraction ->
                val progress = 0.04f + 0.08f * fraction.coerceIn(0f, 1f)
                updateWorking(myGeneration, WhisperStage.DECODING, progress)
            }
            currentCoroutineContext().ensureActive()
            if (chunks.isEmpty()) throw WhisperJobException(AUDIO_ERROR_MESSAGE)
            runCatching { input.delete() }

            stage = WhisperStage.LOADING_MODEL
            updateWorking(myGeneration, WhisperStage.LOADING_MODEL, 0.12f)
            session = engineProvider().open(model.path)
            currentCoroutineContext().ensureActive()

            stage = WhisperStage.TRANSCRIBING
            val totalSamples = chunks.sumOf { it.sampleCount.toLong() }.coerceAtLeast(1L)
            var doneSamples = 0L
            val transcripts = mutableListOf<String>()
            chunks.forEachIndexed { index, chunk ->
                currentCoroutineContext().ensureActive()
                val before = 0.15f + 0.85f * (doneSamples.toFloat() / totalSamples.toFloat())
                updateWorking(
                    generation = myGeneration,
                    stage = WhisperStage.TRANSCRIBING,
                    progress = before,
                    chunkIndex = index + 1,
                    chunkCount = chunks.size,
                )
                val text = session.transcribe(chunk.file, language.code).trim()
                currentCoroutineContext().ensureActive()
                if (text.isNotEmpty()) transcripts += text
                doneSamples += chunk.sampleCount
                val after = 0.15f + 0.85f * (doneSamples.toFloat() / totalSamples.toFloat())
                updateWorking(
                    generation = myGeneration,
                    stage = WhisperStage.TRANSCRIBING,
                    progress = after.coerceAtMost(1f),
                    chunkIndex = index + 1,
                    chunkCount = chunks.size,
                )
            }
            val finalText = joinWhisperTranscripts(transcripts)
            if (finalText.isEmpty()) throw WhisperJobException(EMPTY_TEXT_MESSAGE)
            setState(myGeneration, WhisperJobState.Done(audioName, language, finalText))
        } catch (cancelled: CancellationException) {
            setState(myGeneration, WhisperJobState.Cancelled(audioName))
        } catch (javaCancelled: JavaCancellationException) {
            setState(myGeneration, WhisperJobState.Cancelled(audioName))
        } catch (t: Throwable) {
            val message = when (t) {
                is WhisperJobException -> t.message ?: TRANSCRIBE_ERROR_MESSAGE
                is UnsatisfiedLinkError, is NoClassDefFoundError -> ENGINE_UNAVAILABLE_MESSAGE
                else -> when (stage) {
                    WhisperStage.COPYING, WhisperStage.DECODING -> AUDIO_ERROR_MESSAGE
                    WhisperStage.LOADING_MODEL -> MODEL_LOAD_ERROR_MESSAGE
                    WhisperStage.TRANSCRIBING -> TRANSCRIBE_ERROR_MESSAGE
                }
            }
            setState(myGeneration, WhisperJobState.Failed(audioName, language, message))
        } finally {
            runCatching { session?.close() }
            runCatching { workDir.deleteRecursively() }
            var shouldStopService = false
            synchronized(lock) {
                if (myGeneration == generation) {
                    job = null
                    shouldStopService = true
                }
            }
            if (shouldStopService) runCatching { notifier.stop() }
        }
    }

    private fun updateWorking(
        generation: Int,
        stage: WhisperStage,
        progress: Float,
        chunkIndex: Int = 0,
        chunkCount: Int = 0,
    ) {
        synchronized(lock) {
            if (generation != this.generation) return
            val current = _state.value as? WhisperJobState.Working ?: return
            _state.value = current.copy(
                stage = stage,
                progress = progress.coerceIn(0f, 1f),
                chunkIndex = chunkIndex,
                chunkCount = chunkCount,
            )
        }
    }

    private fun setState(generation: Int, state: WhisperJobState) {
        synchronized(lock) {
            if (generation == this.generation) {
                _state.value = state
            }
        }
    }

    private class WhisperJobException(message: String) : Exception(message)

    companion object {
        const val MISSING_MODEL_MESSAGE = "مدل ویس با کیفیت بالا نصب نشده است."
        const val SERVICE_ERROR_MESSAGE = "اجرای تبدیل در پس‌زمینه ممکن نشد. دوباره تلاش کن."
        const val AUDIO_ERROR_MESSAGE = "خواندن فایل صوتی ممکن نشد. فایل WAV، MP3، M4A یا FLAC را امتحان کن."
        const val MODEL_LOAD_ERROR_MESSAGE = "بارگذاری مدل whisper ممکن نشد. فایل مدل GGML معتبر را انتخاب کن."
        const val ENGINE_UNAVAILABLE_MESSAGE = "موتور whisper.cpp روی این دستگاه در دسترس نیست."
        const val TRANSCRIBE_ERROR_MESSAGE = "تبدیل فایل صوتی ممکن نشد. دوباره تلاش کن."
        const val EMPTY_TEXT_MESSAGE = "متنی در فایل صوتی پیدا نشد."
    }
}
