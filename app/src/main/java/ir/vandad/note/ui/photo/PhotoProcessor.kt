package ir.vandad.note.ui.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Photo styles offered by the simple editor (step 4). */
enum class PhotoFilterMode {
    DOCUMENT, GRAYSCALE, BLACK_WHITE, MAGIC_COLOR, WHITEBOARD
}

/**
 * Pure bitmap work for photos: decode with a size limit, rotate by EXIF, manual
 * crop, brightness/contrast/filter modes, and JPEG encoding. No network is used.
 */
object PhotoProcessor {
    const val MAX_DECODE_DIMENSION = 2000
    const val MAX_PREVIEW_DIMENSION = 960
    const val JPEG_QUALITY = 88

    const val BRIGHTNESS_MIN = -0.35f
    const val BRIGHTNESS_MAX = 0.35f
    const val CONTRAST_MIN = 0.6f
    const val CONTRAST_MAX = 1.8f
    const val DEFAULT_CONTRAST = 1.0f
    const val BLACK_WHITE_THRESHOLD = 0.55f

    private data class Preset(
        val saturation: Float,
        val contrastMultiplier: Float = 1f,
        val brightnessAdd: Float = 0f,
        val threshold: Float? = null,
    )

    private fun presetOf(mode: PhotoFilterMode): Preset = when (mode) {
        PhotoFilterMode.DOCUMENT -> Preset(saturation = 0.45f, contrastMultiplier = 1.12f, brightnessAdd = 0.07f)
        PhotoFilterMode.GRAYSCALE -> Preset(saturation = 0f)
        PhotoFilterMode.BLACK_WHITE -> Preset(saturation = 0f, contrastMultiplier = 1.05f, threshold = BLACK_WHITE_THRESHOLD)
        PhotoFilterMode.MAGIC_COLOR -> Preset(saturation = 1.55f, contrastMultiplier = 1.12f, brightnessAdd = 0.03f)
        PhotoFilterMode.WHITEBOARD -> Preset(saturation = 0.60f, contrastMultiplier = 1.90f, brightnessAdd = 0.03f)
    }

    /** Decodes JPEG/PNG/WebP bytes on a background thread, rotates by EXIF and limits size. */
    suspend fun decodeBitmap(bytes: ByteArray, maxDimension: Int = MAX_DECODE_DIMENSION): Bitmap? =
        withContext(Dispatchers.Default) { decodeBitmapBlocking(bytes, maxDimension) }

    fun decodeBitmapBlocking(bytes: ByteArray, maxDimension: Int = MAX_DECODE_DIMENSION): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull() ?: return null
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val oriented = applyExifOrientation(decoded, orientation)
        return scaleToMax(oriented, maxDimension, recycleInput = true)
    }

    /** Rotation for a camera capture given its clockwise rotation in degrees. */
    fun rotateBitmap(bitmap: Bitmap, degrees: Int, recycleInput: Boolean = true): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (recycleInput && rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: bitmap
    }

    /** Scales down so the long side is at most [maxDimension]. Returns the input when already small. */
    fun scaleToMax(bitmap: Bitmap, maxDimension: Int, recycleInput: Boolean = false): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension || maxSide <= 0) return bitmap
        val scale = maxDimension.toFloat() / maxSide
        val width = max(1, (bitmap.width * scale).roundToInt())
        val height = max(1, (bitmap.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (recycleInput && scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    fun previewSource(source: Bitmap, maxDimension: Int = MAX_PREVIEW_DIMENSION): Bitmap =
        scaleToMax(source, maxDimension, recycleInput = false)

    /** Crops [source] using normalized coordinates from 0 to 1. Always returns at least 1x1. */
    fun cropNormalized(source: Bitmap, crop: RectF): Bitmap {
        val width = source.width
        val height = source.height
        val left = (minOf(crop.left, crop.right).coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, width - 1)
        val top = (minOf(crop.top, crop.bottom).coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, height - 1)
        val right = (maxOf(crop.left, crop.right).coerceIn(0f, 1f) * width).roundToInt().coerceIn(left + 1, width)
        val bottom = (maxOf(crop.top, crop.bottom).coerceIn(0f, 1f) * height).roundToInt().coerceIn(top + 1, height)
        if (left == 0 && top == 0 && right == width && bottom == height) return source
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }

    /**
     * Applies the selected mode plus the user's brightness (-0.35..0.35) and
     * contrast (0.6..1.8) on a copy of the pixels.
     */
    fun applyFilter(
        source: Bitmap,
        mode: PhotoFilterMode,
        brightness: Float,
        contrast: Float,
    ): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val preset = presetOf(mode)
        val effectiveContrast = (contrast * preset.contrastMultiplier).coerceIn(0.1f, 4f)
        val effectiveBrightness = (brightness + preset.brightnessAdd).coerceIn(-1f, 1f)
        val saturation = preset.saturation

        for (index in pixels.indices) {
            val color = pixels[index]
            val alpha = (color ushr 24) and 0xFF
            var r = ((color shr 16) and 0xFF) / 255f
            var g = ((color shr 8) and 0xFF) / 255f
            var b = (color and 0xFF) / 255f

            if (saturation != 1f) {
                val luminance = 0.299f * r + 0.587f * g + 0.114f * b
                r = luminance + (r - luminance) * saturation
                g = luminance + (g - luminance) * saturation
                b = luminance + (b - luminance) * saturation
            }

            r = (r - 0.5f) * effectiveContrast + 0.5f + effectiveBrightness
            g = (g - 0.5f) * effectiveContrast + 0.5f + effectiveBrightness
            b = (b - 0.5f) * effectiveContrast + 0.5f + effectiveBrightness

            if (preset.threshold != null) {
                val luminance = 0.299f * r + 0.587f * g + 0.114f * b
                val value = if (luminance >= preset.threshold) 1f else 0f
                r = value
                g = value
                b = value
            }

            val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            pixels[index] = (alpha shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /** Full-quality edit used when the user taps "Add": crop first, then apply the filter. */
    fun applyEdits(
        source: Bitmap,
        crop: RectF,
        mode: PhotoFilterMode,
        brightness: Float,
        contrast: Float,
    ): Bitmap {
        val cropped = cropNormalized(source, crop)
        val filtered = applyFilter(cropped, mode, brightness, contrast)
        if (cropped !== source) cropped.recycle()
        return filtered
    }

    fun encodeJpeg(bitmap: Bitmap, quality: Int = JPEG_QUALITY): ByteArray {
        val output = ByteArrayOutputStream()
        val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
        return if (ok) output.toByteArray() else ByteArray(0)
    }
}
