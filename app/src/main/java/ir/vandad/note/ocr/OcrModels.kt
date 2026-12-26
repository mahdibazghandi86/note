package ir.vandad.note.ocr

/** User choice for the recognition language; AUTO detects Persian/English per line. */
enum class OcrLanguage {
    AUTO,
    PERSIAN,
    ENGLISH,
}

/** Script found in the final extracted text. */
enum class OcrScript {
    PERSIAN,
    ENGLISH,
    MIXED,
    UNKNOWN,
}

/** Steps reported while one OCR job runs. */
enum class OcrStage {
    PREPARING,
    LOADING_MODELS,
    DETECTING,
    RECOGNIZING,
}

/** Result of one OCR run: edited later in the preview, then inserted into the note. */
data class OcrResult(
    val text: String,
    val script: OcrScript,
    val boxCount: Int,
)

/** State of the single OCR job owned by the app. */
sealed interface OcrJobState {
    data object Idle : OcrJobState

    data class Working(
        val language: OcrLanguage,
        val stage: OcrStage,
        val progress: Float,
        val boxIndex: Int = 0,
        val boxCount: Int = 0,
        val cancelling: Boolean = false,
    ) : OcrJobState

    data class Done(
        val language: OcrLanguage,
        val script: OcrScript,
        val text: String,
    ) : OcrJobState

    data class Failed(val message: String) : OcrJobState

    data object Cancelled : OcrJobState
}

/**
 * Offline text recognizer. [recognize] runs the bundled PP-OCRv5 models on one image
 * and calls [onProgress] between stages and lines so the UI can show a progress bar.
 */
interface OcrEngine {
    suspend fun recognize(
        image: android.graphics.Bitmap,
        language: OcrLanguage,
        onProgress: (OcrStage, Float, Int, Int) -> Unit,
    ): OcrResult
}
