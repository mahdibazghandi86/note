package ir.vandad.note.whisper

import android.content.Context
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import java.io.File

/** A loaded Whisper model that can transcribe prepared WAV chunks sequentially. */
interface WhisperTranscriptionSession : AutoCloseable {
    suspend fun transcribe(chunkFile: File, language: String): String
    override fun close() {}
}

/** Local high-quality transcription engine (whisper.cpp). */
interface WhisperEngine {
    suspend fun open(modelPath: String): WhisperTranscriptionSession
}

/**
 * whisper.cpp through the prebuilt `whisper-android` library. The model path is
 * the user-installed GGML file in app storage; audio chunks are local WAV files.
 */
class WhisperCppEngine(
    context: Context,
    private val threads: Int = defaultThreads(),
) : WhisperEngine {
    private val appContext = context.applicationContext

    override suspend fun open(modelPath: String): WhisperTranscriptionSession {
        val model = Whisper.loadModel(appContext, modelPath)
        return object : WhisperTranscriptionSession {
            override suspend fun transcribe(chunkFile: File, language: String): String {
                val result = Whisper.transcribe(
                    model = model,
                    audioPath = chunkFile.absolutePath,
                    config = WhisperConfig(
                        language = language,
                        translate = false,
                        threads = threads,
                        maxSegmentLength = 0,
                        printTimestamps = false,
                    ),
                )
                return result.text
            }

            override fun close() {
                runCatching { Whisper.releaseModel(model) }
            }
        }
    }

    companion object {
        fun defaultThreads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    }
}
