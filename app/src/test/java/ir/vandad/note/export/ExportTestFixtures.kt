package ir.vandad.note.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import ir.vandad.note.ui.editor.hasPersianLetters
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Sample markdown exercising every block and inline type. */
val RICH_MARKDOWN = """
# جزوهٔ ریاضی — فصل مشتق

مفهوم مشتق با **حد** و *نرخ تغییر* توضیح داده می‌شود و فرمول ${'$'}f'(x)${'$'} در کنار کد `dy/dx` می‌آید.

> مشتق در یک نقطه، شیب خط مماس بر نمودار است.

## فرمول‌ها

${'$'}${'$'}f'(x) = \lim_{h \to 0} \frac{f(x+h) - f(x)}{h}${'$'}${'$'}

## فهرست‌ها

- تعریف مشتق
- قاعدهٔ توان
1. توان را پایین بیاور
2. یکی از توان کم کن
- [x] تمرین اول حل شد
- [ ] تمرین دوم مانده

## جدول

| عنوان | مقدار |
| --- | --- |
| حد | ${'$'}\lim_{x \to a} f(x)${'$'} |
| مشتق | ${'$'}f'(x)${'$'} |

## کد

```kotlin
fun derivative(x: Double): Double = 2 * x
```

## عکس و ویس

![نمودار تابع](assets/img-chart.png)

![[assets/voice-sample.m4a|برچسب ویس]]

---

متن پایانی جزوه.
""".trimIndent()

/** A decorative chart PNG for export tests. */
fun sampleChartPng(): ByteArray {
    val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(248, 250, 252))
    val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 232, 240); strokeWidth = 2f }
    for (i in 1..7) canvas.drawLine(40f + i * 70f, 30f, 40f + i * 70f, 330f, grid)
    for (i in 1..5) canvas.drawLine(40f, 30f + i * 50f, 600f, 30f + i * 50f, grid)
    val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(71, 85, 105); strokeWidth = 4f }
    canvas.drawLine(40f, 330f, 610f, 330f, axis)
    canvas.drawLine(40f, 30f, 40f, 330f, axis)
    val curve = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(9, 105, 218)
        strokeWidth = 7f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    val path = android.graphics.Path().apply {
        moveTo(50f, 300f)
        cubicTo(180f, 310f, 280f, 70f, 400f, 110f)
        cubicTo(500f, 145f, 540f, 60f, 600f, 50f)
    }
    canvas.drawPath(path, curve)
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(23, 23, 23)
        textSize = 26f
        typeface = Typeface.DEFAULT_BOLD
    }
    canvas.drawText("y = f(x)", 430f, 250f, label)
    return bitmap.toPng()
}

/**
 * Test formula renderer: draws a small readable formula card with a PNG, without RaTeX native code.
 * Formats the common sample formulas with recognisable labels so PDF previews are useful.
 */
fun fakeFormulaRenderer(): FormulaRenderer = FormulaRenderer { latex, displayMode ->
    val label = when {
        latex.contains("lim") && latex.contains("frac") -> "f'(x) = lim  Δf/Δx"
        latex.contains("lim") -> "lim f(x)"
        latex.contains("f'(x)") -> "f'(x)"
        latex.contains("frac") -> "a / b"
        else -> latex.take(18)
    }
    val scale = 4f
    val fontSize = (if (displayMode) 13f else 11f) * scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = fontSize
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        color = Color.rgb(23, 23, 23)
    }
    val metrics = paint.fontMetrics
    val padX = 14f
    val padY = 10f
    val width = max(1, ceil(paint.measureText(label) + padX * 2).toInt())
    val height = max(1, ceil(metrics.descent - metrics.ascent + padY * 2).toInt())
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRoundRect(
        RectF(0f, 0f, width.toFloat(), height.toFloat()),
        10f,
        10f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 246, 255) },
    )
    canvas.drawText(label, padX, padY - metrics.ascent, paint)
    FormulaBitmap(bitmap.toPng(), width, height, scale)
}

private fun Bitmap.toPng(): ByteArray {
    val out = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

/** Full rich document + matching asset bytes. */
fun richExportFixture(): Pair<ExportDocument, Map<String, ByteArray>> {
    val document = ExportDocument(
        courseName = "ریاضی ۱",
        notes = listOf(
            ExportNote(
                id = "جزوه ۱.md",
                title = "مشتق و کاربردها",
                blocks = parseExportBlocks(RICH_MARKDOWN),
            ),
        ),
    )
    val assets = mapOf("assets/img-chart.png" to sampleChartPng())
    return document to assets
}
