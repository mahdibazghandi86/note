package ir.vandad.note.whisper

import kotlinx.coroutines.flow.StateFlow
import ir.vandad.note.util.toPersianDigits
import kotlin.math.roundToInt

/** Language choice for high-quality file transcription. */
enum class WhisperLanguage(val code: String) {
    AUTO("auto"),
    PERSIAN("fa"),
    ENGLISH("en"),
}

/** An installed GGML Whisper model stored in the app's private files. */
data class WhisperModelInfo(
    val name: String,
    val sizeBytes: Long,
    val path: String,
    val installedAt: Long = 0L,
)

/** Read-only model state exposed to Settings and the editor. */
interface WhisperModelState {
    val model: StateFlow<WhisperModelInfo?>
}

/** Stage of a background transcription job. */
enum class WhisperStage {
    COPYING,
    DECODING,
    LOADING_MODEL,
    TRANSCRIBING,
}

/** State of the single high-quality transcription job owned by the app. */
sealed interface WhisperJobState {
    data object Idle : WhisperJobState

    data class Working(
        val audioName: String,
        val language: WhisperLanguage,
        val stage: WhisperStage,
        val progress: Float,
        val chunkIndex: Int = 0,
        val chunkCount: Int = 0,
        val cancelling: Boolean = false,
    ) : WhisperJobState

    data class Done(
        val audioName: String,
        val language: WhisperLanguage,
        val text: String,
    ) : WhisperJobState

    data class Failed(
        val audioName: String?,
        val language: WhisperLanguage,
        val message: String,
    ) : WhisperJobState

    data class Cancelled(val audioName: String) : WhisperJobState
}

/** Foreground-service hook used by [WhisperJobManager]. */
interface WhisperJobNotifier {
    fun start()
    fun stop()
}

/** "۵۱۲ مگابایت" style size for model cards and file rows. */
fun formatFileSizePersian(bytes: Long): String {
    if (bytes < 1024L) return toPersianDigits(bytes.toString()) + " بایت"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return toPersianDigits(kb.roundToInt().toString()) + " کیلوبایت"
    val mb = kb / 1024.0
    if (mb < 1024.0) return toPersianDigits(mb.roundToInt().toString()) + " مگابایت"
    val gb = mb / 1024.0
    val text = String.format(java.util.Locale.US, "%.1f", gb).trimEnd('0').trimEnd('.')
    return toPersianDigits(text) + " گیگابایت"
}
