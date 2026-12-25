package ir.vandad.note.dictation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connects the microphone to the speech engine on a worker thread and posts
 * streaming updates and phase changes back on the callback dispatcher.
 */
class DictationRunner(
    private val engineProvider: () -> StreamingSpeechEngine,
    private val audioProvider: () -> AudioInput,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val callbackDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val lock = Any()
    private var running = false
    private var audio: AudioInput? = null
    private var frames: Channel<FloatArray>? = null
    private var job: Job? = null

    fun start(
        scope: CoroutineScope,
        onUpdate: (SpeechUpdate) -> Unit,
        onPhase: (DictationPhase) -> Unit,
    ) {
        synchronized(lock) {
            if (running) return
            running = true
        }
        val channel = Channel<FloatArray>(Channel.UNLIMITED)
        val audioInput = audioProvider()
        synchronized(lock) {
            frames = channel
            audio = audioInput
        }
        onPhase(DictationPhase.LOADING)
        job = scope.launch(workerDispatcher) {
            var session: StreamingSpeechSession? = null
            var failed = false
            try {
                val engine = engineProvider()
                session = engine.openSession()
                if (!isRunning()) return@launch
                audioInput.start(
                    onFrame = { samples, _ ->
                        if (isRunning()) channel.trySend(samples)
                    },
                    onError = { error ->
                        channel.close(error)
                    },
                )
                withContext(callbackDispatcher) {
                    if (isRunning()) onPhase(DictationPhase.LISTENING)
                }
                for (frame in channel) {
                    val update = session.acceptWaveform(frame, SherpaStreamingSpeechEngine.SAMPLE_RATE)
                    withContext(callbackDispatcher) { onUpdate(update) }
                }
                val finalUpdate = session.finish()
                if (finalUpdate != null) {
                    withContext(callbackDispatcher) { onUpdate(finalUpdate) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (isRunning()) {
                    failed = true
                    runCatching { withContext(callbackDispatcher) { onPhase(DictationPhase.ERROR) } }
                }
            } finally {
                synchronized(lock) {
                    running = false
                    frames = null
                    audio = null
                    job = null
                }
                runCatching { audioInput.stop() }
                runCatching { audioInput.release() }
                runCatching { session?.close() }
                channel.close()
                if (!failed) {
                    runCatching { withContext(callbackDispatcher) { onPhase(DictationPhase.IDLE) } }
                }
            }
        }
    }

    /** Stops capture and lets the worker drain the last audio and send the final words. */
    fun stop() {
        val currentAudio: AudioInput?
        val currentChannel: Channel<FloatArray>?
        synchronized(lock) {
            if (!running) return
            currentAudio = audio
            currentChannel = frames
        }
        runCatching { currentAudio?.stop() }
        runCatching { currentChannel?.close() }
    }

    private fun isRunning(): Boolean = synchronized(lock) { running }
}
