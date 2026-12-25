package ir.vandad.note.dictation

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import kotlin.math.max

/** Microphone source for dictation. Frames are 16 kHz mono floats in [-1, 1]. */
interface AudioInput {
    fun start(onFrame: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit)
    fun stop()
    fun release()
}

/** AudioRecord implementation; callers must hold RECORD_AUDIO permission. */
class AndroidAudioInput : AudioInput {
    private var recorder: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile
    private var active = false

    @SuppressLint("MissingPermission")
    override fun start(onFrame: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit) {
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                SherpaStreamingSpeechEngine.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferBytes = max(minBuffer, FRAME_SAMPLES * 2 * 3)
            var record = createRecorder(MediaRecorder.AudioSource.VOICE_RECOGNITION, bufferBytes)
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record?.release() }
                record = createRecorder(MediaRecorder.AudioSource.MIC, bufferBytes)
            }
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record?.release() }
                onError(IllegalStateException("AudioRecord is not initialized"))
                return
            }
            recorder = record
            active = true
            record.startRecording()
            thread = Thread {
                val shorts = ShortArray(FRAME_SAMPLES)
                try {
                    while (active) {
                        val count = record.read(shorts, 0, shorts.size)
                        if (count > 0) {
                            val samples = FloatArray(count) { index -> shorts[index] / 32768f }
                            onFrame(samples, SherpaStreamingSpeechEngine.SAMPLE_RATE)
                        } else if (count < 0) {
                            if (active) onError(IOException("AudioRecord read failed: $count"))
                            break
                        }
                    }
                } catch (t: Throwable) {
                    if (active) onError(t)
                }
            }.apply {
                name = "note-dictation-audio"
                isDaemon = true
                start()
            }
        } catch (t: Throwable) {
            runCatching { recorder?.release() }
            recorder = null
            active = false
            onError(t)
        }
    }

    override fun stop() {
        active = false
        val record = recorder
        runCatching { record?.stop() }
        runCatching { thread?.join(250) }
    }

    override fun release() {
        active = false
        runCatching { thread?.join(250) }
        val record = recorder
        recorder = null
        thread = null
        if (record != null) runCatching { record.release() }
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(source: Int, bufferBytes: Int): AudioRecord? = runCatching {
        AudioRecord(
            source,
            SherpaStreamingSpeechEngine.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
    }.getOrNull()

    companion object {
        private const val FRAME_SAMPLES = 1_600 // 100 ms at 16 kHz
    }
}
