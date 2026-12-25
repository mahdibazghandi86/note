package ir.vandad.note.ui.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Recording contract used by the record dialog, so tests can use a fake. */
interface VoiceRecorderEngine {
    fun start(): Boolean
    fun maxAmplitude(): Int
    fun stop(): File?
    fun cancel()
}

/**
 * Records voice to a temporary AAC `.m4a` file in the app cache folder.
 * 44.1 kHz mono at ~64 kbps (about 0.5 MB per minute). Fully local.
 */
class MediaRecorderVoiceRecorder(private val context: Context) : VoiceRecorderEngine {
    private var recorder: MediaRecorder? = null
    private var output: File? = null

    override fun start(): Boolean = runCatching {
        val file = File(context.cacheDir, "voice-rec-${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.setAudioSource(MediaRecorder.AudioSource.MIC)
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        rec.setAudioSamplingRate(44_100)
        rec.setAudioEncodingBitRate(64_000)
        rec.setAudioChannels(1)
        rec.setOutputFile(file.absolutePath)
        rec.prepare()
        rec.start()
        recorder = rec
        output = file
    }.isSuccess

    override fun maxAmplitude(): Int =
        runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    override fun stop(): File? {
        val rec = recorder ?: return null
        val file = output
        recorder = null
        output = null
        return runCatching {
            rec.stop()
            rec.release()
            file?.takeIf { it.isFile && it.length() > 0L }
        }.getOrElse {
            runCatching { rec.release() }
            file?.delete()
            null
        }
    }

    override fun cancel() {
        val rec = recorder
        val file = output
        recorder = null
        output = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        file?.delete()
    }
}
