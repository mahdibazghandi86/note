package ir.vandad.note.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/** Decoded image data sized for embedding into a DOCX package. */
data class DocxImage(
    val bytes: ByteArray,
    val extension: String,
    val widthPx: Int,
    val heightPx: Int,
)

/** Reads only the pixel dimensions of PNG/JPEG/WebP bytes. */
fun readImageBounds(bytes: ByteArray): Pair<Int, Int>? {
    if (bytes.isEmpty()) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
    val width = options.outWidth
    val height = options.outHeight
    return if (width > 0 && height > 0) width to height else null
}

/**
 * Prepares an image for a DOCX package. PNG and JPEG bytes are kept as they are;
 * WebP (not supported by all Word versions) is converted to PNG.
 */
fun prepareDocxImage(bytes: ByteArray, path: String): DocxImage? {
    val bounds = readImageBounds(bytes) ?: return null
    val extension = path.substringAfterLast('.', "").lowercase()
    if (extension == "png" || extension == "jpg" || extension == "jpeg") {
        return DocxImage(
            bytes = bytes,
            extension = if (extension == "jpeg") "jpg" else extension,
            widthPx = bounds.first,
            heightPx = bounds.second,
        )
    }
    val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: return null
    val out = ByteArrayOutputStream()
    val ok = runCatching { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }.getOrDefault(false)
    if (!ok || out.size() == 0) return null
    return DocxImage(bytes = out.toByteArray(), extension = "png", widthPx = bounds.first, heightPx = bounds.second)
}
