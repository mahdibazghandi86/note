package ir.vandad.note.whisper

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class FakeWhisperModelState(initial: WhisperModelInfo? = null) : WhisperModelState {
    override val model: StateFlow<WhisperModelInfo?> = MutableStateFlow(initial)
}

class FakeNotifier(
    var startFailure: Throwable? = null,
) : WhisperJobNotifier {
    var starts = 0
    var stops = 0

    override fun start() {
        starts += 1
        startFailure?.let { throw it }
    }

    override fun stop() {
        stops += 1
    }
}

class FakeWhisperEngine : WhisperEngine {
    var openError: Throwable? = null
    var openCount = 0
    var closedCount = 0
    val openedModels = mutableListOf<String>()
    val transcribeCalls = mutableListOf<Pair<String, String>>()

    /** Suspends before transcribing the chunk at [index]; tests use it to pause/cancel. */
    var beforeTranscribe: (suspend (Int) -> Unit)? = null

    var transcript: (File, String) -> String = { file, _ -> "${file.nameWithoutExtension} متن" }

    override suspend fun open(modelPath: String): WhisperTranscriptionSession {
        openCount += 1
        openedModels += modelPath
        openError?.let { throw it }
        return object : WhisperTranscriptionSession {
            override suspend fun transcribe(chunkFile: File, language: String): String {
                val index = transcribeCalls.size
                transcribeCalls += chunkFile.name to language
                beforeTranscribe?.invoke(index)
                return transcript(chunkFile, language)
            }

            override fun close() {
                closedCount += 1
            }
        }
    }
}

class FakeAudioDecoder(
    var chunkSamples: List<Int> = listOf(16_000, 16_000),
    var failure: Throwable? = null,
) : AudioDecoder {
    var decodeCalls = 0
    var lastInputLength = -1L
    var lastWorkDir: File? = null

    override suspend fun decode(
        input: File,
        outputDir: File,
        onProgress: (Float) -> Unit,
    ): List<AudioChunk> {
        decodeCalls += 1
        lastInputLength = input.length()
        lastWorkDir = outputDir
        failure?.let { throw it }
        outputDir.mkdirs()
        return chunkSamples.mapIndexed { index, samples ->
            val file = File(outputDir, "chunk-${index + 1}.wav")
            file.writeBytes(ByteArray(44) { 0 })
            onProgress((index + 1).toFloat() / chunkSamples.size.toFloat())
            AudioChunk(file = file, sampleCount = samples, durationMs = samples / 16L)
        }
    }
}
