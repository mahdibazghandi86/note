package ir.vandad.note.ui.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One corner of a scanned page, normalized to the image size (0..1). */
data class ScanPoint(val x: Float, val y: Float)

/** Four corners in clockwise order starting at the top-left corner. */
data class ScanQuad(
    val topLeft: ScanPoint,
    val topRight: ScanPoint,
    val bottomRight: ScanPoint,
    val bottomLeft: ScanPoint,
) {
    fun corners(): List<ScanPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun corner(index: Int): ScanPoint = when (index) {
        0 -> topLeft
        1 -> topRight
        2 -> bottomRight
        else -> bottomLeft
    }

    fun replaceCorner(index: Int, point: ScanPoint): ScanQuad = when (index) {
        0 -> copy(topLeft = point)
        1 -> copy(topRight = point)
        2 -> copy(bottomRight = point)
        else -> copy(bottomLeft = point)
    }
}

data class ScanDetection(val quad: ScanQuad, val found: Boolean)

/**
 * Fully offline smart scanner (step 5): finds the largest page/board quadrilateral,
 * corrects perspective with Android's native matrix transform, rotates, removes
 * shadows and improves readability of text. No OpenCV, no network, pure Kotlin.
 */
object ScannerProcessor {
    const val DETECT_MAX_DIMENSION = 320
    const val MAX_OUTPUT_DIMENSION = 1600
    const val DEFAULT_INSET = 0.03f

    private const val SHADOW_TARGET = 235f

    fun defaultQuad(inset: Float = DEFAULT_INSET): ScanQuad = ScanQuad(
        topLeft = ScanPoint(inset, inset),
        topRight = ScanPoint(1f - inset, inset),
        bottomRight = ScanPoint(1f - inset, 1f - inset),
        bottomLeft = ScanPoint(inset, 1f - inset),
    )

    /** Returns the detected page quad or the inset full-image quad when nothing is found. */
    fun detectDocumentQuad(source: Bitmap): ScanQuad = detectDocument(source).quad

    /**
     * Finds candidate quadrilaterals from edge components and bright/dark regions,
     * scores them by how well their sides lie on strong gradients, and keeps the best.
     */
    fun detectDocument(source: Bitmap): ScanDetection {
        if (source.width < 8 || source.height < 8) return ScanDetection(defaultQuad(), false)
        val longSide = max(source.width, source.height)
        val scale = if (longSide > DETECT_MAX_DIMENSION) {
            DETECT_MAX_DIMENSION.toFloat() / longSide
        } else {
            1f
        }
        val w = max(8, (source.width * scale).roundToInt())
        val h = max(8, (source.height * scale).roundToInt())
        val small = if (w == source.width && h == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, w, h, true)
        }
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== source) small.recycle()

        val gray = IntArray(w * h) { index ->
            val c = pixels[index]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            (299 * r + 587 * g + 114 * b) / 1000
        }
        val blurred = boxBlur(gray, w, h, radius = 1)
        val gradient = sobel(blurred, w, h)
        val edgeThreshold = max(24, min(160, otsuThreshold(gradient, 1020)))
        val supportThreshold = max(16, edgeThreshold / 2)
        val edges = BooleanArray(w * h) { gradient[it] >= edgeThreshold }
        val dilated = dilate(edges, w, h, radius = 1)
        val dilatedTwice = dilate(dilated, w, h, radius = 1)

        val candidates = mutableListOf<ScanQuad>()
        val minEdgePoints = max(18, (w * h * 0.002f).roundToInt())
        extractComponents(dilatedTwice, w, h, minEdgePoints) { points ->
            quadFromPoints(points, w, h)?.let { candidates.add(it) }
        }

        val grayThreshold = otsuThreshold(blurred, 255).coerceIn(24, 231)
        val brightMask = BooleanArray(w * h) { blurred[it] >= grayThreshold }
        val darkMask = BooleanArray(w * h) { blurred[it] < grayThreshold }
        val minRegionPoints = max(40, (w * h * 0.015f).roundToInt())
        extractComponents(brightMask, w, h, minRegionPoints) { points ->
            quadFromPoints(points, w, h)?.let { candidates.add(it) }
        }
        extractComponents(darkMask, w, h, minRegionPoints) { points ->
            quadFromPoints(points, w, h)?.let { candidates.add(it) }
        }

        val imageArea = (w * h).toFloat()
        val minArea = imageArea * 0.08f
        val maxArea = imageArea * 0.95f
        var bestQuad: ScanQuad? = null
        var bestScore = -1f
        for (candidate in candidates) {
            val quad = normalizeIfValid(candidate, w, h) ?: continue
            val area = polygonArea(quad, w, h)
            if (area !in minArea..maxArea) continue
            if (!isConvex(quad, w, h)) continue
            val support = edgeSupport(quad, gradient, w, h, supportThreshold)
            if (support < 0.38f) continue
            val areaFactor = area / imageArea
            val score = support * 0.72f + areaFactor * 0.28f
            if (score > bestScore) {
                bestScore = score
                bestQuad = normalizeQuad(quad, w, h)
            }
        }
        val found = bestQuad
        if (found != null) {
            return ScanDetection(orderQuad(found.corners()) ?: found, true)
        }
        return ScanDetection(defaultQuad(), false)
    }

    private fun normalizeIfValid(quad: ScanQuad, w: Int, h: Int): ScanQuad? {
        val ordered = orderQuad(quad.corners()) ?: return null
        val corners = ordered.corners()
        if (corners.any { it.x !in 0f..w.toFloat() || it.y !in 0f..h.toFloat() }) return null
        return ordered
    }

    private fun normalizeQuad(quad: ScanQuad, w: Int, h: Int): ScanQuad {
        fun n(p: ScanPoint) = ScanPoint((p.x / w).coerceIn(0f, 1f), (p.y / h).coerceIn(0f, 1f))
        return ScanQuad(n(quad.topLeft), n(quad.topRight), n(quad.bottomRight), n(quad.bottomLeft))
    }

    private fun quadFromPoints(points: List<ScanPoint>, w: Int, h: Int): ScanQuad? {
        val hull = convexHull(points)
        if (hull.size < 4) return null
        var ai = 0
        var ci = 1
        var maxDist = -1f
        for (i in hull.indices) {
            for (j in i + 1 until hull.size) {
                val dx = hull[i].x - hull[j].x
                val dy = hull[i].y - hull[j].y
                val d = dx * dx + dy * dy
                if (d > maxDist) {
                    maxDist = d
                    ai = i
                    ci = j
                }
            }
        }
        val a = hull[ai]
        val c = hull[ci]
        val diagLength = sqrt(maxDist).coerceAtLeast(0.001f)
        var b: ScanPoint? = null
        var d: ScanPoint? = null
        var maxPos = 0f
        var maxNeg = 0f
        for (p in hull) {
            if (p == a || p == c) continue
            val side = cross(a, c, p)
            val dist = abs(side) / diagLength
            if (side > 0f && dist > maxPos) {
                maxPos = dist
                b = p
            } else if (side < 0f && dist > maxNeg) {
                maxNeg = dist
                d = p
            }
        }
        val p1 = b ?: return null
        val p2 = d ?: return null
        val ordered = orderQuad(listOf(a, p1, c, p2)) ?: return null
        if (polygonArea(ordered, w, h) < 4f) return null
        return ordered
    }

    /** Orders four corners clockwise on screen, starting with the top-left corner. */
    fun orderQuad(points: List<ScanPoint>): ScanQuad? {
        val unique = points.distinct()
        if (unique.size != 4) return null
        val cx = unique.sumOf { it.x.toDouble() }.toFloat() / 4f
        val cy = unique.sumOf { it.y.toDouble() }.toFloat() / 4f
        val sorted = unique.sortedBy { atan2((it.y - cy).toDouble(), (it.x - cx).toDouble()) }
        val start = sorted.indices.minByOrNull { sorted[it].x + sorted[it].y } ?: 0
        val ordered = List(4) { sorted[(start + it) % 4] }
        return ScanQuad(ordered[0], ordered[1], ordered[2], ordered[3])
    }

    private fun convexHull(points: List<ScanPoint>): List<ScanPoint> {
        val sorted = points.distinct().sortedWith(compareBy({ it.x }, { it.y }))
        if (sorted.size <= 2) return sorted
        val lower = mutableListOf<ScanPoint>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.lastIndex - 1], lower.last(), p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = mutableListOf<ScanPoint>()
        for (i in sorted.indices.reversed()) {
            val p = sorted[i]
            while (upper.size >= 2 && cross(upper[upper.lastIndex - 1], upper.last(), p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        return lower + upper
    }

    private fun cross(o: ScanPoint, a: ScanPoint, b: ScanPoint): Float =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    private fun polygonArea(quad: ScanQuad, w: Int, h: Int): Float {
        val c = quad.corners()
        var sum = 0f
        for (i in 0 until 4) {
            val p = c[i]
            val q = c[(i + 1) % 4]
            sum += p.x * q.y - q.x * p.y
        }
        return abs(sum) * 0.5f
    }

    private fun isConvex(quad: ScanQuad, w: Int, h: Int): Boolean {
        val c = quad.corners()
        var sign = 0
        for (i in 0 until 4) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            val d = c[(i + 2) % 4]
            val z = (b.x - a.x) * (d.y - b.y) - (b.y - a.y) * (d.x - b.x)
            if (abs(z) < 0.01f) continue
            val s = if (z > 0f) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return sign != 0
    }

    private fun edgeSupport(quad: ScanQuad, gradient: IntArray, w: Int, h: Int, threshold: Int): Float {
        val c = quad.corners()
        var hits = 0
        var total = 0
        val samples = 24
        for (side in 0 until 4) {
            val p0 = c[side]
            val p1 = c[(side + 1) % 4]
            for (s in 1 until samples) {
                val t = s.toFloat() / samples
                val x = (p0.x + (p1.x - p0.x) * t).roundToInt()
                val y = (p0.y + (p1.y - p0.y) * t).roundToInt()
                var strongest = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy !in 0 until h) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx !in 0 until w) continue
                        val value = gradient[yy * w + xx]
                        if (value > strongest) strongest = value
                    }
                }
                if (strongest >= threshold) hits++
                total++
            }
        }
        return if (total == 0) 0f else hits.toFloat() / total
    }

    private fun boxBlur(source: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val horizontal = IntArray(source.size)
        val output = IntArray(source.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                var count = 0
                for (dx in -radius..radius) {
                    val xx = x + dx
                    if (xx !in 0 until w) continue
                    sum += source[y * w + xx]
                    count++
                }
                horizontal[y * w + x] = sum / count
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                var count = 0
                for (dy in -radius..radius) {
                    val yy = y + dy
                    if (yy !in 0 until h) continue
                    sum += horizontal[yy * w + x]
                    count++
                }
                output[y * w + x] = sum / count
            }
        }
        return output
    }

    private fun sobel(gray: IntArray, w: Int, h: Int): IntArray {
        val output = IntArray(gray.size)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val tl = gray[i - w - 1]
                val tc = gray[i - w]
                val tr = gray[i - w + 1]
                val ml = gray[i - 1]
                val mr = gray[i + 1]
                val bl = gray[i + w - 1]
                val bc = gray[i + w]
                val br = gray[i + w + 1]
                val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                output[i] = abs(gx) + abs(gy)
            }
        }
        return output
    }

    private fun dilate(mask: BooleanArray, w: Int, h: Int, radius: Int): BooleanArray {
        val output = BooleanArray(mask.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var set = false
                for (dy in -radius..radius) {
                    val yy = y + dy
                    if (yy !in 0 until h) continue
                    for (dx in -radius..radius) {
                        val xx = x + dx
                        if (xx !in 0 until w) continue
                        if (mask[yy * w + xx]) {
                            set = true
                            break
                        }
                    }
                    if (set) break
                }
                output[y * w + x] = set
            }
        }
        return output
    }

    private inline fun extractComponents(
        mask: BooleanArray,
        w: Int,
        h: Int,
        minPixels: Int,
        onComponent: (List<ScanPoint>) -> Unit,
    ) {
        val visited = BooleanArray(mask.size)
        val queue = IntArray(mask.size)
        for (start in mask.indices) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            val points = mutableListOf<ScanPoint>()
            while (head < tail) {
                val index = queue[head++]
                val x = index % w
                val y = index / w
                points.add(ScanPoint(x.toFloat(), y.toFloat()))
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy !in 0 until h) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val xx = x + dx
                        if (xx !in 0 until w) continue
                        val next = yy * w + xx
                        if (mask[next] && !visited[next]) {
                            visited[next] = true
                            queue[tail++] = next
                        }
                    }
                }
            }
            if (points.size >= minPixels) onComponent(points)
        }
    }

    /** Otsu threshold for values in 0..[maxValue]. Returns 0 when there is no contrast. */
    private fun otsuThreshold(values: IntArray, maxValue: Int): Int {
        if (values.isEmpty()) return 0
        val histogram = IntArray(maxValue + 1)
        var sum = 0L
        for (value in values) {
            val v = value.coerceIn(0, maxValue)
            histogram[v]++
            sum += v
        }
        val total = values.size.toLong()
        var sumBackground = 0L
        var weightBackground = 0L
        var maxVariance = -1.0
        var threshold = 0
        for (t in 0..maxValue) {
            weightBackground += histogram[t]
            if (weightBackground == 0L) continue
            val weightForeground = total - weightBackground
            if (weightForeground == 0L) break
            sumBackground += t.toLong() * histogram[t]
            val meanBackground = sumBackground.toDouble() / weightBackground
            val meanForeground = (sum - sumBackground).toDouble() / weightForeground
            val diff = meanBackground - meanForeground
            val variance = weightBackground.toDouble() * weightForeground.toDouble() * diff * diff
            if (variance > maxVariance) {
                maxVariance = variance
                threshold = t
            }
        }
        return threshold
    }

    /**
     * Warps the quadrilateral to a straight rectangle using a native perspective
     * matrix. Output keeps a good aspect ratio and is limited to [maxOutputDimension].
     */
    fun warpPerspective(
        source: Bitmap,
        quad: ScanQuad,
        rotationQuarterTurns: Int = 0,
        maxOutputDimension: Int = MAX_OUTPUT_DIMENSION,
    ): Bitmap {
        val width = source.width.toFloat()
        val height = source.height.toFloat()
        val corners = quad.corners().map { ScanPoint(it.x.coerceIn(0f, 1f) * width, it.y.coerceIn(0f, 1f) * height) }
        val top = distance(corners[0], corners[1])
        val right = distance(corners[1], corners[2])
        val bottom = distance(corners[3], corners[2])
        val left = distance(corners[0], corners[3])
        var outWidth = max(top, bottom).roundToInt().coerceAtLeast(1)
        var outHeight = max(left, right).roundToInt().coerceAtLeast(1)
        val longest = max(outWidth, outHeight)
        if (longest > maxOutputDimension && longest > 0) {
            val scale = maxOutputDimension.toFloat() / longest
            outWidth = max(1, (outWidth * scale).roundToInt())
            outHeight = max(1, (outHeight * scale).roundToInt())
        }
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        val sourcePoints = floatArrayOf(
            corners[0].x, corners[0].y,
            corners[1].x, corners[1].y,
            corners[2].x, corners[2].y,
            corners[3].x, corners[3].y,
        )
        val destinationPoints = floatArrayOf(
            0f, 0f,
            outWidth.toFloat(), 0f,
            outWidth.toFloat(), outHeight.toFloat(),
            0f, outHeight.toFloat(),
        )
        val matrix = Matrix()
        val mapped = runCatching { matrix.setPolyToPoly(sourcePoints, 0, destinationPoints, 0, 4) }.getOrDefault(false)
        if (mapped) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            canvas.drawBitmap(
                source,
                Rect(
                    corners[0].x.roundToInt(),
                    corners[0].y.roundToInt(),
                    corners[2].x.roundToInt(),
                    corners[2].y.roundToInt(),
                ),
                RectF(0f, 0f, outWidth.toFloat(), outHeight.toFloat()),
                paint,
            )
        }
        val rotated = rotateQuarterTurns(output, rotationQuarterTurns)
        if (rotated !== output) output.recycle()
        return rotated
    }

    private fun distance(a: ScanPoint, b: ScanPoint): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    /** Rotates clockwise by 90 degree steps; returns a new bitmap when turns != 0. */
    fun rotateQuarterTurns(source: Bitmap, turns: Int): Bitmap {
        val normalized = ((turns % 4) + 4) % 4
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(90f * normalized) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        return rotated
    }

    /**
     * Removes slowly changing shadows and vignetting: estimates the paper brightness
     * in a grid of cells (82nd percentile, so dark ink is ignored), smooths the grid
     * and divides every pixel by the local brightness to reach a white target.
     */
    fun removeShadows(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val cell = max(24, min(width, height) / 8)
        val cols = max(1, ceil(width.toFloat() / cell).toInt())
        val rows = max(1, ceil(height.toFloat() / cell).toInt())
        val globalHistogram = IntArray(256)
        for (color in pixels) globalHistogram[luminance(color)]++
        val globalPaper = percentile(globalHistogram, pixels.size, 0.82f).coerceAtLeast(30)
        val floor = globalPaper * 0.58f

        val grid = FloatArray(cols * rows)
        for (row in 0 until rows) {
            val y0 = row * cell
            val y1 = min(height, y0 + cell)
            for (col in 0 until cols) {
                val x0 = col * cell
                val x1 = min(width, x0 + cell)
                val histogram = IntArray(256)
                var count = 0
                for (y in y0 until y1) {
                    val base = y * width
                    for (x in x0 until x1) {
                        histogram[luminance(pixels[base + x])]++
                        count++
                    }
                }
                val paper = if (count == 0) globalPaper.toFloat() else percentile(histogram, count, 0.90f).toFloat()
                grid[row * cols + col] = max(paper, floor)
            }
        }
        // Bilinear interpolation between cell centers keeps slow shadow gradients smooth.
        val current = grid

        for (y in 0 until height) {
            val fy = (y + 0.5f) / cell - 0.5f
            val y0 = fy.toInt().coerceIn(0, rows - 1)
            val y1 = (y0 + 1).coerceAtMost(rows - 1)
            val ty = (fy - y0).coerceIn(0f, 1f)
            for (x in 0 until width) {
                val fx = (x + 0.5f) / cell - 0.5f
                val x0 = fx.toInt().coerceIn(0, cols - 1)
                val x1 = (x0 + 1).coerceAtMost(cols - 1)
                val tx = (fx - x0).coerceIn(0f, 1f)
                val top = current[y0 * cols + x0] + (current[y0 * cols + x1] - current[y0 * cols + x0]) * tx
                val bottom = current[y1 * cols + x0] + (current[y1 * cols + x1] - current[y1 * cols + x0]) * tx
                val background = (top + (bottom - top) * ty).coerceAtLeast(20f)
                val gain = (SHADOW_TARGET / background).coerceIn(0.6f, 2.8f)
                val index = y * width + x
                val c = pixels[index]
                val a = (c ushr 24) and 0xFF
                val r = (((c shr 16) and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * gain).roundToInt().coerceIn(0, 255)
                pixels[index] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Levels adjustment for readable text: maps the 1.5th percentile to black and
     * the 90th percentile (paper) to white, keeping colour through per-channel gain.
     */
    fun enhanceReadability(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val histogram = IntArray(256)
        for (color in pixels) histogram[luminance(color)]++
        val low = percentile(histogram, pixels.size, 0.015f).toFloat()
        val high = percentile(histogram, pixels.size, 0.90f).toFloat()
        val range = max(40f, high - low)
        val gain = 255f / range
        val offset = -low * gain
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            val r = (((c shr 16) and 0xFF) * gain + offset).roundToInt().coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) * gain + offset).roundToInt().coerceIn(0, 255)
            val b = ((c and 0xFF) * gain + offset).roundToInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    private fun luminance(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }

    private fun percentile(histogram: IntArray, total: Int, fraction: Float): Int {
        if (total <= 0) return 0
        val target = (total * fraction).roundToInt().coerceIn(1, total)
        var sum = 0
        for (value in histogram.indices) {
            sum += histogram[value]
            if (sum >= target) return value
        }
        return histogram.lastIndex
    }

    /**
     * Full scan pipeline: perspective correction, rotation, optional shadow removal
     * and readability enhancement. Intermediates are recycled.
     */
    fun processScan(
        source: Bitmap,
        quad: ScanQuad,
        rotationQuarterTurns: Int = 0,
        removeShadows: Boolean = true,
        enhance: Boolean = true,
        maxOutputDimension: Int = MAX_OUTPUT_DIMENSION,
    ): Bitmap {
        var current = warpPerspective(source, quad, rotationQuarterTurns, maxOutputDimension)
        if (removeShadows) {
            val next = removeShadows(current)
            if (next !== current) current.recycle()
            current = next
        }
        if (enhance) {
            val next = enhanceReadability(current)
            if (next !== current) current.recycle()
            current = next
        }
        return current
    }
}
