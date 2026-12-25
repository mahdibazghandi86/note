package ir.vandad.note.ui.voice

import java.io.File

/** Deterministic playback fake used by the JVM UI tests. */
class FakeVoicePlayback(override val durationMs: Long) : VoicePlayback {
    var sourceFile: File? = null
    var playing: Boolean = false
    var position: Long = 0L
    var ended: Boolean = false
    var released: Boolean = false
    var seekCount: Int = 0

    override val isPlaying: Boolean
        get() = playing

    override val positionMs: Long
        get() = position

    override val isEnded: Boolean
        get() = ended

    override fun setSource(file: File) {
        sourceFile = file
        position = 0L
        ended = false
        playing = false
    }

    override fun play() {
        if (ended || position >= durationMs) {
            position = 0L
            ended = false
        }
        playing = true
    }

    override fun pause() {
        playing = false
    }

    override fun seekTo(positionMs: Long) {
        seekCount += 1
        position = positionMs.coerceIn(0L, durationMs)
        ended = position >= durationMs && durationMs > 0L
    }

    override fun release() {
        released = true
        playing = false
    }

    /** Simulates playback progress up to [ms]; reaching the end stops playback. */
    fun advanceTo(ms: Long) {
        position = ms.coerceIn(0L, durationMs)
        if (position >= durationMs) {
            ended = true
            playing = false
        }
    }
}

/** Recording fake that writes fixed bytes into a temp file on stop. */
class FakeVoiceRecorderEngine(
    private val bytes: ByteArray = byteArrayOf(1, 2, 3, 4),
    private val startResult: Boolean = true,
    private val stopResult: Boolean = true,
) : VoiceRecorderEngine {
    var startCount: Int = 0
    var stopCount: Int = 0
    var cancelCount: Int = 0
    var amplitude: Int = 14_000
    var lastOutput: File? = null

    override fun start(): Boolean {
        startCount += 1
        return startResult
    }

    override fun maxAmplitude(): Int = amplitude

    override fun stop(): File? {
        stopCount += 1
        if (!stopResult) return null
        val file = File.createTempFile("voice-fake-", ".m4a")
        file.writeBytes(bytes)
        lastOutput = file
        return file
    }

    override fun cancel() {
        cancelCount += 1
    }
}
