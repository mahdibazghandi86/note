package ir.vandad.note.dictation

/** User choice for dictation language; AUTO lets the local detector decide. */
enum class DictationLanguage {
    AUTO,
    PERSIAN,
    ENGLISH,
}

/** Language detected from the recognized words (or chosen manually). */
enum class DetectedLanguage {
    PERSIAN,
    ENGLISH,
}

/** Lifecycle of one dictation run. */
enum class DictationPhase {
    IDLE,
    LOADING,
    LISTENING,
    STOPPING,
    ERROR,
}

/** One streaming result from the local speech engine. */
data class SpeechUpdate(
    val text: String,
    val isEndpoint: Boolean = false,
)
