package ir.vandad.note.dictation

import android.content.Context
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * sherpa-onnx streaming transducer using the bundled Shenava Rizeh v1.6 int8
 * model. Everything runs from APK assets; there is no network code here.
 *
 * The recognizer is loaded once and reused for later dictation sessions.
 */
class SherpaStreamingSpeechEngine(context: Context) : StreamingSpeechEngine {
    private val appContext = context.applicationContext
    private val recognizerLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { createRecognizer() }

    override fun openSession(): StreamingSpeechSession {
        val recognizer = recognizerLazy.value
        return SherpaStreamingSession(recognizer, recognizer.createStream())
    }

    override fun close() {
        if (recognizerLazy.isInitialized()) {
            runCatching { recognizerLazy.value.release() }
        }
    }

    private fun createRecognizer(): OnlineRecognizer {
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = FEATURE_DIM,
                dither = 0f,
            ),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$MODEL_DIR/encoder.int8.onnx",
                    decoder = "$MODEL_DIR/decoder.int8.onnx",
                    joiner = "$MODEL_DIR/joiner.int8.onnx",
                ),
                tokens = "$MODEL_DIR/tokens.txt",
                numThreads = 2,
                debug = false,
                provider = "cpu",
                modelType = "zipformer2",
            ),
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(mustContainNonSilence = false, minTrailingSilence = 2.4f, minUtteranceLength = 0f),
                rule2 = EndpointRule(mustContainNonSilence = true, minTrailingSilence = 1.4f, minUtteranceLength = 0f),
                rule3 = EndpointRule(mustContainNonSilence = false, minTrailingSilence = 0f, minUtteranceLength = 20f),
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search",
            maxActivePaths = 4,
        )
        return OnlineRecognizer(assetManager = appContext.assets, config = config)
    }

    private class SherpaStreamingSession(
        private val recognizer: OnlineRecognizer,
        private var stream: OnlineStream?,
    ) : StreamingSpeechSession {
        private var released = false

        override fun acceptWaveform(samples: FloatArray, sampleRate: Int): SpeechUpdate {
            val current = stream ?: return SpeechUpdate("", isEndpoint = true)
            current.acceptWaveform(samples, sampleRate)
            while (recognizer.isReady(current)) recognizer.decode(current)
            val endpoint = recognizer.isEndpoint(current)
            val text = recognizer.getResult(current).text
            if (endpoint) recognizer.reset(current)
            return SpeechUpdate(text = text, isEndpoint = endpoint)
        }

        override fun finish(): SpeechUpdate? {
            val current = stream ?: return null
            current.inputFinished()
            while (recognizer.isReady(current)) recognizer.decode(current)
            val text = recognizer.getResult(current).text
            return if (text.isNotBlank()) SpeechUpdate(text = text, isEndpoint = true) else null
        }

        override fun close() {
            if (released) return
            released = true
            val current = stream
            stream = null
            if (current != null) runCatching { current.release() }
        }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FEATURE_DIM = 80
        const val MODEL_DIR = "models/shenava-rizeh-v1.6"
    }
}
