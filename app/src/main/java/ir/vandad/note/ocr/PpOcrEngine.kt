package ir.vandad.note.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Offline PaddleOCR PP-OCRv5 engine.
 *
 * All three ONNX models (mobile DB detector, Arabic/Persian recognizer, English
 * recognizer) and their dictionaries are bundled in assets/ocr and run through
 * ONNX Runtime on the phone. No network permission, API key or online service
 * is used. The model files are Apache-2.0 PaddleOCR exports.
 */
class PpOcrEngine(context: Context) : OcrEngine {
    private val appContext = context.applicationContext
    private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

    private val detSession: OrtSession by lazy { loadSession(DET_ASSET) }
    private val arabicSession: OrtSession by lazy { loadSession(ARABIC_REC_ASSET) }
    private val englishSession: OrtSession by lazy { loadSession(ENGLISH_REC_ASSET) }
    private val arabicDict: List<String> by lazy { loadDict(ARABIC_DICT_ASSET) }
    private val englishDict: List<String> by lazy { loadDict(ENGLISH_DICT_ASSET) }

    override suspend fun recognize(
        image: Bitmap,
        language: OcrLanguage,
        onProgress: (OcrStage, Float, Int, Int) -> Unit,
    ): OcrResult {
        if (image.isRecycled || image.width <= 0 || image.height <= 0) {
            throw IOException("Image is not readable")
        }
        val workImage = if (image.config == Bitmap.Config.HARDWARE) {
            image.copy(Bitmap.Config.ARGB_8888, false) ?: throw IOException("Cannot copy image")
        } else {
            image
        }
        try {
            onProgress(OcrStage.PREPARING, 0.02f, 0, 0)
            currentCoroutineContext().ensureActive()

            onProgress(OcrStage.LOADING_MODELS, 0.05f, 0, 0)
            val det = detSession
            val arabic = if (language != OcrLanguage.ENGLISH) arabicSession else null
            val english = if (language != OcrLanguage.PERSIAN) englishSession else null
            val arDict = if (arabic != null) arabicDict else emptyList()
            val enDict = if (english != null) englishDict else emptyList()
            currentCoroutineContext().ensureActive()

            onProgress(OcrStage.DETECTING, 0.08f, 0, 0)
            val quads = detectInImage(workImage, det)
            currentCoroutineContext().ensureActive()
            if (quads.isEmpty()) {
                return OcrResult(text = "", script = OcrScript.UNKNOWN, boxCount = 0)
            }

            onProgress(OcrStage.DETECTING, 0.22f, 0, quads.size)
            val total = quads.size
            val recognized = ArrayList<OcrRecognizedLine>(total)
            for ((index, quad) in quads.withIndex()) {
                currentCoroutineContext().ensureActive()
                val crop = cropQuad(workImage, quad)
                if (crop == null) {
                    onProgress(
                        OcrStage.RECOGNIZING,
                        0.22f + 0.74f * (index + 1).toFloat() / total.toFloat(),
                        index + 1,
                        total,
                    )
                    continue
                }
                val chosen: DecodedCtc
                try {
                    chosen = when {
                        arabic != null -> {
                            val arabicDecoded = recognizeWith(crop, arabic, arDict, reverseRtl = true)
                            currentCoroutineContext().ensureActive()
                            val arabicHasLetters = containsArabicLetter(arabicDecoded.text)
                            if (language == OcrLanguage.PERSIAN || arabicHasLetters) {
                                arabicDecoded
                            } else if (english != null) {
                                val englishDecoded = recognizeWith(crop, english, enDict, reverseRtl = false)
                                currentCoroutineContext().ensureActive()
                                if (englishDecoded.text.isNotBlank()) englishDecoded else arabicDecoded
                            } else {
                                arabicDecoded
                            }
                        }
                        english != null -> recognizeWith(crop, english, enDict, reverseRtl = false)
                        else -> DecodedCtc("", 0f)
                    }
                } finally {
                    crop.recycle()
                }
                if (chosen.text.isNotBlank() && chosen.confidence >= MIN_LINE_SCORE) {
                    recognized.add(OcrRecognizedLine(quad, chosen.text, chosen.confidence))
                }
                onProgress(
                    OcrStage.RECOGNIZING,
                    0.22f + 0.74f * (index + 1).toFloat() / total.toFloat(),
                    index + 1,
                    total,
                )
            }
            currentCoroutineContext().ensureActive()
            if (recognized.isEmpty()) {
                return OcrResult(text = "", script = OcrScript.UNKNOWN, boxCount = 0)
            }
            val joined = recognized.joinToString("\n") { it.text }
            val script = detectOcrScript(joined)
            val rtl = isRtlText(joined, language)
            val ordered = orderOcrLines(recognized, rtl)
            val text = assembleOcrText(ordered)
            onProgress(OcrStage.RECOGNIZING, 0.99f, total, total)
            return OcrResult(text = text, script = script, boxCount = recognized.size)
        } finally {
            if (workImage !== image) {
                runCatching { workImage.recycle() }
            }
        }
    }

    private fun loadSession(asset: String): OrtSession {
        val bytes = appContext.assets.open(asset).use { it.readBytes() }
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            return env.createSession(bytes, options)
        }
    }

    private fun loadDict(asset: String): List<String> {
        val raw = appContext.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val lines = raw.split('\n').map { it.trimEnd('\r') }
        return if (lines.isNotEmpty() && lines.last().isEmpty()) lines.dropLast(1) else lines
    }

    /**
     * Runs DBNet. The image is resized by its long side to 960 and padded up to
     * a 128 multiple, normalized with the ImageNet mean/std in BGR order, then
     * the probability map is decoded to oriented text boxes in source pixels.
     */
    private fun detectInImage(image: Bitmap, session: OrtSession): List<OcrQuad> {
        val srcW = image.width
        val srcH = image.height
        val longSide = max(srcW, srcH).coerceAtLeast(1)
        val ratio = DET_LONG_SIDE / longSide.toFloat()
        var detW = ceil(srcW * ratio).toInt().coerceAtLeast(32)
        var detH = ceil(srcH * ratio).toInt().coerceAtLeast(32)
        detW = ((detW + DET_STRIDE - 1) / DET_STRIDE) * DET_STRIDE
        detH = ((detH + DET_STRIDE - 1) / DET_STRIDE) * DET_STRIDE
        detW = detW.coerceIn(32, DET_MAX_SIDE)
        detH = detH.coerceIn(32, DET_MAX_SIDE)

        val scaled = Bitmap.createScaledBitmap(image, detW, detH, true)
        val pixels = IntArray(detW * detH)
        try {
            scaled.getPixels(pixels, 0, detW, 0, 0, detW, detH)
        } finally {
            if (scaled !== image) scaled.recycle()
        }
        val plane = detW * detH
        val direct = ByteBuffer.allocateDirect(plane * 3 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (i in 0 until plane) {
            val color = pixels[i]
            val alpha = (color ushr 24) and 0xFF
            val r0 = (color shr 16) and 0xFF
            val g0 = (color shr 8) and 0xFF
            val b0 = color and 0xFF
            val r: Int
            val g: Int
            val b: Int
            if (alpha == 255) {
                r = r0; g = g0; b = b0
            } else {
                val inv = 255 - alpha
                r = (r0 * alpha + 255 * inv + 127) / 255
                g = (g0 * alpha + 255 * inv + 127) / 255
                b = (b0 * alpha + 255 * inv + 127) / 255
            }
            direct.put(i, (b / 255f - DET_MEAN_B) / DET_STD_B)
            direct.put(plane + i, (g / 255f - DET_MEAN_G) / DET_STD_G)
            direct.put(plane * 2 + i, (r / 255f - DET_MEAN_R) / DET_STD_R)
        }
        direct.position(0)

        val boxes = ArrayList<OcrQuad>()
        OnnxTensor.createTensor(
            env,
            direct,
            longArrayOf(1, 3, detH.toLong(), detW.toLong()),
        ).use { input ->
            session.run(mapOf(DET_INPUT to input)).use { result ->
                val output = result.get(0) as OnnxTensor
                val shape = output.info.shape
                if (shape.size < 4) throw IOException("Unexpected detector output")
                val outH = shape[2].toInt()
                val outW = shape[3].toInt()
                val count = outW * outH
                val probabilities = FloatArray(count)
                val buffer = output.floatBuffer
                buffer.rewind()
                if (buffer.remaining() < count) throw IOException("Detector output is too small")
                buffer.get(probabilities, 0, count)
                val mapBoxes = detectTextBoxes(
                    probabilities = probabilities,
                    width = outW,
                    height = outH,
                    thresh = DET_THRESH,
                    boxThresh = DET_BOX_THRESH,
                    unclipRatio = DET_UNCLIP_RATIO,
                    maxCandidates = DET_MAX_CANDIDATES,
                )
                val scaleX = srcW.toFloat() / outW.toFloat()
                val scaleY = srcH.toFloat() / outH.toFloat()
                for (box in mapBoxes) {
                    val scaledQuad = OcrQuad(
                        topLeft = OcrPoint(box.topLeft.x * scaleX, box.topLeft.y * scaleY),
                        topRight = OcrPoint(box.topRight.x * scaleX, box.topRight.y * scaleY),
                        bottomRight = OcrPoint(box.bottomRight.x * scaleX, box.bottomRight.y * scaleY),
                        bottomLeft = OcrPoint(box.bottomLeft.x * scaleX, box.bottomLeft.y * scaleY),
                    )
                    val edges = scaledQuad.edgeLengths()
                    val boxW = max(edges[0], edges[2])
                    val boxH = max(edges[1], edges[3])
                    if (boxW < MIN_BOX_SIDE || boxH < MIN_BOX_SIDE) continue
                    if (scaledQuad.right <= 0f || scaledQuad.bottom <= 0f ||
                        scaledQuad.left >= srcW.toFloat() || scaledQuad.top >= srcH.toFloat()
                    ) {
                        continue
                    }
                    boxes.add(scaledQuad)
                }
            }
        }
        boxes.sortWith(compareBy({ it.top }, { it.left }))
        return boxes
    }

    /** Cuts one oriented box out of the image onto a white background. */
    private fun cropQuad(image: Bitmap, quad: OcrQuad): Bitmap? {
        val corners = quad.corners()
        val edges = quad.edgeLengths()
        var outW = ceil(max(edges[0], edges[2])).toInt().coerceAtLeast(1)
        var outH = ceil(max(edges[1], edges[3])).toInt().coerceAtLeast(1)
        if (outW < 4 || outH < 4) return null
        if (outW > MAX_CROP_WIDTH || outH > MAX_CROP_HEIGHT) {
            val scale = min(
                MAX_CROP_WIDTH.toFloat() / outW.toFloat(),
                MAX_CROP_HEIGHT.toFloat() / outH.toFloat(),
            )
            outW = (outW * scale).toInt().coerceAtLeast(1)
            outH = (outH * scale).toInt().coerceAtLeast(1)
        }
        val crop = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(crop)
            canvas.drawColor(Color.WHITE)
            val source = floatArrayOf(
                corners[0].x, corners[0].y,
                corners[1].x, corners[1].y,
                corners[2].x, corners[2].y,
                corners[3].x, corners[3].y,
            )
            val destination = floatArrayOf(
                0f, 0f,
                outW.toFloat(), 0f,
                outW.toFloat(), outH.toFloat(),
                0f, outH.toFloat(),
            )
            val matrix = Matrix()
            if (!matrix.setPolyToPoly(source, 0, destination, 0, 4)) {
                crop.recycle()
                return null
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(image, matrix, paint)
        } catch (error: Throwable) {
            crop.recycle()
            throw error
        }
        return crop
    }

    /**
     * Runs one PP-OCRv5 recognizer on a cropped line. The crop is resized to
     * height 48 keeping its aspect ratio, padded on the right with zeros to a
     * width that fits the whole line, and normalized as (pixel-127.5)/127.5 in
     * BGR order. CTC output is decoded with the bundled dictionary.
     */
    private suspend fun recognizeWith(
        crop: Bitmap,
        session: OrtSession,
        dict: List<String>,
        reverseRtl: Boolean,
    ): DecodedCtc {
        val naturalWidth = naturalRecognitionWidth(crop.width, crop.height)
        val inputWidth = recognitionInputWidth(naturalWidth)
        val resizedWidth = naturalWidth.coerceIn(1, inputWidth)
        val scaled = Bitmap.createScaledBitmap(crop, resizedWidth, REC_HEIGHT, true)
        val actualWidth = scaled.width
        val pixels = IntArray(actualWidth * REC_HEIGHT)
        try {
            scaled.getPixels(pixels, 0, actualWidth, 0, 0, actualWidth, REC_HEIGHT)
        } finally {
            if (scaled !== crop) scaled.recycle()
        }
        currentCoroutineContext().ensureActive()

        val plane = REC_HEIGHT * inputWidth
        val direct = ByteBuffer.allocateDirect(plane * 3 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (y in 0 until REC_HEIGHT) {
            val row = y * actualWidth
            val outRow = y * inputWidth
            for (x in 0 until actualWidth) {
                val color = pixels[row + x]
                val alpha = (color ushr 24) and 0xFF
                val r0 = (color shr 16) and 0xFF
                val g0 = (color shr 8) and 0xFF
                val b0 = color and 0xFF
                val r: Int
                val g: Int
                val b: Int
                if (alpha == 255) {
                    r = r0; g = g0; b = b0
                } else {
                    val inv = 255 - alpha
                    r = (r0 * alpha + 255 * inv + 127) / 255
                    g = (g0 * alpha + 255 * inv + 127) / 255
                    b = (b0 * alpha + 255 * inv + 127) / 255
                }
                direct.put(outRow + x, (b - 127.5f) / 127.5f)
                direct.put(plane + outRow + x, (g - 127.5f) / 127.5f)
                direct.put(plane * 2 + outRow + x, (r - 127.5f) / 127.5f)
            }
        }
        direct.position(0)

        OnnxTensor.createTensor(
            env,
            direct,
            longArrayOf(1, 3, REC_HEIGHT.toLong(), inputWidth.toLong()),
        ).use { input ->
            session.run(mapOf(REC_INPUT to input)).use { result ->
                currentCoroutineContext().ensureActive()
                val output = result.get(0) as OnnxTensor
                val shape = output.info.shape
                if (shape.size < 3) throw IOException("Unexpected recognizer output")
                val timesteps = shape[1].toInt()
                val classes = shape[2].toInt()
                val count = timesteps * classes
                val probabilities = FloatArray(count)
                val buffer = output.floatBuffer
                buffer.rewind()
                if (buffer.remaining() < count) throw IOException("Recognizer output is too small")
                buffer.get(probabilities, 0, count)
                val decoded = ctcGreedyDecode(probabilities, timesteps, classes, dict)
                val text = if (reverseRtl) reverseArabicVisualOrder(decoded.text).trim() else decoded.text
                return decoded.copy(text = text)
            }
        }
    }

    companion object {
        private const val DET_ASSET = "ocr/ppocrv5_det.onnx"
        private const val ARABIC_REC_ASSET = "ocr/arabic_rec.onnx"
        private const val ENGLISH_REC_ASSET = "ocr/en_rec.onnx"
        private const val ARABIC_DICT_ASSET = "ocr/arabic_dict.txt"
        private const val ENGLISH_DICT_ASSET = "ocr/en_dict.txt"

        private const val DET_INPUT = "x"
        private const val REC_INPUT = "x"
        private const val DET_LONG_SIDE = 960f
        private const val DET_STRIDE = 128
        private const val DET_MAX_SIDE = 4000

        // PP-OCRv5_mobile_det inference.yml: ImageNet mean/std, BGR channel order.
        private const val DET_MEAN_B = 0.485f
        private const val DET_MEAN_G = 0.456f
        private const val DET_MEAN_R = 0.406f
        private const val DET_STD_B = 0.229f
        private const val DET_STD_G = 0.224f
        private const val DET_STD_R = 0.225f
        private const val DET_THRESH = 0.3f
        private const val DET_BOX_THRESH = 0.6f
        private const val DET_UNCLIP_RATIO = 1.5f
        private const val DET_MAX_CANDIDATES = 1000

        private const val REC_HEIGHT = 48
        private const val MIN_BOX_SIDE = 6f
        private const val MIN_LINE_SCORE = 0.3f
        private const val MAX_CROP_WIDTH = 4096
        private const val MAX_CROP_HEIGHT = 1024
    }
}
