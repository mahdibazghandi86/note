package ir.vandad.note.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import io.ratex.RaTeXEngine
import io.ratex.RaTeXFontLoader
import io.ratex.RaTeXRenderer
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** A formula rendered to PNG with its natural size at [scale] pixels per point. */
data class FormulaBitmap(
    val png: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val scale: Float,
) {
    val naturalWidthDp: Float get() = widthPx / scale
    val naturalHeightDp: Float get() = heightPx / scale
}

/** Renders LaTeX to an image. Injected so tests can run without RaTeX native code. */
fun interface FormulaRenderer {
    fun render(latex: String, displayMode: Boolean): FormulaBitmap?
}

/**
 * Real offline renderer: RaTeX (KaTeX layout + native parser) draws the formula into a bitmap.
 * If a formula cannot be parsed, a readable plain-image fallback is drawn instead of raw markdown.
 */
class RaTeXFormulaRenderer(context: Context) : FormulaRenderer {
    private val appContext = context.applicationContext

    override fun render(latex: String, displayMode: Boolean): FormulaBitmap? {
        val source = latex.trim()
        if (source.isEmpty()) return null
        val basePt = if (displayMode) DISPLAY_BASE_PT else INLINE_BASE_PT
        return runCatching {
            RaTeXFontLoader.ensureLoaded(appContext, "fonts")
            val displayList = RaTeXEngine.parseBlocking(source, displayMode)
            val renderer = RaTeXRenderer(displayList, basePt * SCALE) { fontId ->
                RaTeXFontLoader.getTypeface(fontId)
            }
            val pad = 4
            val width = max(1, ceil(renderer.widthPx).toInt() + pad * 2)
            val height = max(1, ceil(renderer.totalHeightPx).toInt() + pad * 2)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.save()
            canvas.translate(pad.toFloat(), pad.toFloat())
            renderer.draw(canvas)
            canvas.restore()
            FormulaBitmap(png = bitmap.toPng(), widthPx = width, heightPx = height, scale = SCALE)
        }.getOrElse {
            fallbackBitmap(source, displayMode, basePt)
        }
    }

    private fun fallbackBitmap(latex: String, displayMode: Boolean, basePt: Float): FormulaBitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = basePt * SCALE
            color = 0xFF171717.toInt()
        }
        val horizontalPadding = 8
        val verticalPadding = 6
        val textWidth = paint.measureText(latex)
        val metrics = paint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        val width = max(1, ceil(textWidth + horizontalPadding * 2).toInt())
        val height = max(1, ceil(textHeight + verticalPadding * 2).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRoundRect(
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            4f * SCALE,
            4f * SCALE,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F5F9.toInt() },
        )
        canvas.drawText(latex, horizontalPadding.toFloat(), verticalPadding - metrics.ascent, paint)
        return FormulaBitmap(png = bitmap.toPng(), widthPx = width, heightPx = height, scale = SCALE)
    }

    private fun Bitmap.toPng(): ByteArray {
        val out = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    companion object {
        const val SCALE = 4f
        const val INLINE_BASE_PT = 12f
        const val DISPLAY_BASE_PT = 15f
    }
}

/** Small raster labels used for italic text and inline code in the PDF line layout. */
class RasterLabelFactory(
    private val fonts: ExportFonts,
    private val scale: Float = RaTeXFormulaRenderer.SCALE,
) {
    fun italic(
        text: String,
        sizeSp: Float,
        bold: Boolean,
        lineHeightSp: Float,
        colorArgb: Int,
    ): RasterLabel {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.typeface(if (bold) ExportFace.BOLD else ExportFace.REGULAR)
            textSize = sizeSp * scale
            this.color = colorArgb
            textSkewX = -0.24f
        }
        val metrics = paint.fontMetrics
        val advance = paint.measureText(text)
        val skewExtra = 0.26f * -metrics.ascent
        val width = max(1, ceil(advance + skewExtra + 2f).toInt())
        val height = max(1, ceil(lineHeightSp * scale).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawText(text, 0f, -metrics.ascent, paint)
        return RasterLabel(bitmap.toPng(), width / scale, height / scale)
    }

    fun inlineCode(
        text: String,
        sizeSp: Float,
        lineHeightSp: Float,
        backgroundArgb: Int = 0xFFEEF2F7.toInt(),
        colorArgb: Int = 0xFF0F172A.toInt(),
    ): RasterLabel {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.typeface(ExportFace.MONO)
            textSize = sizeSp * scale
            color = colorArgb
        }
        val metrics = paint.fontMetrics
        val padX = 3f * scale
        val advance = paint.measureText(text)
        val width = max(1, ceil(advance + padX * 2 + 2f).toInt())
        val height = max(1, ceil(lineHeightSp * scale).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val top = 1.5f * scale
        val bottom = height - 1.5f * scale
        canvas.drawRoundRect(
            RectF(0f, top, width.toFloat(), bottom),
            3f * scale,
            3f * scale,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = backgroundArgb },
        )
        canvas.drawText(text, padX, -metrics.ascent + 1f * scale, paint)
        return RasterLabel(bitmap.toPng(), width / scale, height / scale)
    }

    private fun Bitmap.toPng(): ByteArray {
        val out = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}

data class RasterLabel(
    val png: ByteArray,
    val widthDp: Float,
    val heightDp: Float,
)

/** Computes an on-page size that fits an image inside the given box while keeping its ratio. */
data class FittedSize(val width: Float, val height: Float)

fun fitImageSize(
    sourceWidth: Int,
    sourceHeight: Int,
    maxWidth: Float,
    maxHeight: Float,
): FittedSize? {
    if (sourceWidth <= 0 || sourceHeight <= 0 || maxWidth <= 0f || maxHeight <= 0f) return null
    val ratio = sourceWidth.toFloat() / sourceHeight.toFloat()
    var width = maxWidth.toFloat()
    var height = width / ratio
    if (height > maxHeight) {
        height = maxHeight
        width = height * ratio
    }
    return FittedSize(width.roundToInt().coerceAtLeast(1).toFloat(), height.roundToInt().coerceAtLeast(1).toFloat())
}
