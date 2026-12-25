package ir.vandad.note.dictation

class FakeAudioInput : AudioInput {
    var started = false
    var stopped = false
    var released = false
    private var frameCallback: ((FloatArray, Int) -> Unit)? = null
    private var errorCallback: ((Throwable) -> Unit)? = null

    override fun start(onFrame: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit) {
        started = true
        frameCallback = onFrame
        errorCallback = onError
    }

    override fun stop() {
        stopped = true
        frameCallback = null
        errorCallback = null
    }

    override fun release() {
        released = true
        frameCallback = null
        errorCallback = null
    }

    fun emit(samples: FloatArray = floatArrayOf(0.25f)) {
        frameCallback?.invoke(samples, 16_000)
    }

    fun fail(error: Throwable = IllegalStateException("mic failed")) {
        errorCallback?.invoke(error)
    }
}

class FakeSpeechSession : StreamingSpeechSession {
    val accepted = mutableListOf<FloatArray>()
    var finishUpdate: SpeechUpdate? = SpeechUpdate("پایان", isEndpoint = true)
    var closed = false
    var response: (FloatArray) -> SpeechUpdate = { SpeechUpdate("سلام", isEndpoint = false) }

    override fun acceptWaveform(samples: FloatArray, sampleRate: Int): SpeechUpdate {
        accepted += samples.copyOf()
        return response(samples)
    }

    override fun finish(): SpeechUpdate? = finishUpdate

    override fun close() {
        closed = true
    }
}

class FakeSpeechEngine : StreamingSpeechEngine {
    var openCount = 0
    var failOnOpen: Throwable? = null
    val session = FakeSpeechSession()

    override fun openSession(): StreamingSpeechSession {
        openCount += 1
        failOnOpen?.let { throw it }
        return session
    }
}
