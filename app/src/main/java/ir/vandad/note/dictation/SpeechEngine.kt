package ir.vandad.note.dictation

/** One streaming recognition stream; audio is 16 kHz mono float samples in [-1, 1]. */
interface StreamingSpeechSession : AutoCloseable {
    fun acceptWaveform(samples: FloatArray, sampleRate: Int): SpeechUpdate
    fun finish(): SpeechUpdate?
    override fun close() {}
}

/** Local, offline streaming speech recognizer. */
interface StreamingSpeechEngine : AutoCloseable {
    fun openSession(): StreamingSpeechSession
    override fun close() {}
}
