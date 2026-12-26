package ir.vandad.note.ocr

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CancellationException as JavaCancellationException

/**
 * Runs one offline OCR job at a time. The manager lives in the Application,
 * so leaving the editor while the job is running is safe; the preview dialog
 * only observes [state]. Cancellation is cooperative between stages and lines;
 * one ONNX inference in progress finishes before cancellation is observed.
 */
class OcrJobManager(
    private val engineProvider: () -> OcrEngine,
    jobDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + jobDispatcher)
    private val lock = Any()
    private var job: Job? = null
    private var generation = 0

    private val _state = MutableStateFlow<OcrJobState>(OcrJobState.Idle)
    val state: StateFlow<OcrJobState> = _state.asStateFlow()

    /** Starts OCR. Returns false when another job is still running. */
    fun start(image: Bitmap, language: OcrLanguage): Boolean {
        synchronized(lock) {
            if (_state.value is OcrJobState.Working || job?.isActive == true) return false
            generation += 1
            val myGeneration = generation
            _state.value = OcrJobState.Working(
                language = language,
                stage = OcrStage.PREPARING,
                progress = 0f,
            )
            job = scope.launch { runJob(myGeneration, image, language) }
        }
        return true
    }

    /** Requests cancellation; the current ONNX inference finishes first. */
    fun cancel() {
        synchronized(lock) {
            val current = _state.value as? OcrJobState.Working ?: return
            if (current.cancelling) return
            _state.value = current.copy(cancelling = true)
            job?.cancel()
        }
    }

    /** Clears Done/Failed/Cancelled after the result is inserted or dismissed. */
    fun clearFinished() {
        synchronized(lock) {
            if (_state.value !is OcrJobState.Working && job?.isActive != true) {
                _state.value = OcrJobState.Idle
            }
        }
    }

    private suspend fun runJob(myGeneration: Int, image: Bitmap, language: OcrLanguage) {
        try {
            currentCoroutineContext().ensureActive()
            val result = engineProvider().recognize(image, language) { stage, progress, index, count ->
                updateWorking(myGeneration, stage, progress, index, count)
            }
            currentCoroutineContext().ensureActive()
            if (result.text.isBlank()) throw OcrJobException(EMPTY_TEXT_MESSAGE)
            setState(
                myGeneration,
                OcrJobState.Done(
                    language = language,
                    script = result.script,
                    text = result.text,
                ),
            )
        } catch (cancelled: CancellationException) {
            setState(myGeneration, OcrJobState.Cancelled)
        } catch (javaCancelled: JavaCancellationException) {
            setState(myGeneration, OcrJobState.Cancelled)
        } catch (error: Throwable) {
            val message = when (error) {
                is OcrJobException -> error.message ?: RECOGNIZE_ERROR_MESSAGE
                is UnsatisfiedLinkError, is NoClassDefFoundError -> ENGINE_UNAVAILABLE_MESSAGE
                else -> RECOGNIZE_ERROR_MESSAGE
            }
            setState(myGeneration, OcrJobState.Failed(message))
        } finally {
            synchronized(lock) {
                if (myGeneration == generation) job = null
            }
        }
    }

    private fun updateWorking(
        generation: Int,
        stage: OcrStage,
        progress: Float,
        boxIndex: Int,
        boxCount: Int,
    ) {
        synchronized(lock) {
            if (generation != this.generation) return
            val current = _state.value as? OcrJobState.Working ?: return
            _state.value = current.copy(
                stage = stage,
                progress = progress.coerceIn(0f, 1f),
                boxIndex = boxIndex,
                boxCount = boxCount,
            )
        }
    }

    private fun setState(generation: Int, state: OcrJobState) {
        synchronized(lock) {
            if (generation == this.generation) _state.value = state
        }
    }

    private class OcrJobException(message: String) : Exception(message)

    companion object {
        const val EMPTY_TEXT_MESSAGE = "متنی در عکس پیدا نشد. عکس واضح‌تری را امتحان کن."
        const val ENGINE_UNAVAILABLE_MESSAGE = "موتور متن‌خوانی روی این دستگاه در دسترس نیست."
        const val RECOGNIZE_ERROR_MESSAGE = "متن‌خوانی این عکس ممکن نشد. دوباره تلاش کن."
    }
}
