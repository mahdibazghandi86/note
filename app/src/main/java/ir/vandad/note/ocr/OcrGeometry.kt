package ir.vandad.note.ocr

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A point in image coordinates (pixels). */
data class OcrPoint(val x: Float, val y: Float)

/** Four corners in clockwise order starting at the top-left corner. */
data class OcrQuad(
    val topLeft: OcrPoint,
    val topRight: OcrPoint,
    val bottomRight: OcrPoint,
    val bottomLeft: OcrPoint,
) {
    fun corners(): List<OcrPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    val left: Float get() = minOf(topLeft.x, topRight.x, bottomRight.x, bottomLeft.x)
    val top: Float get() = minOf(topLeft.y, topRight.y, bottomRight.y, bottomLeft.y)
    val right: Float get() = maxOf(topLeft.x, topRight.x, bottomRight.x, bottomLeft.x)
    val bottom: Float get() = maxOf(topLeft.y, topRight.y, bottomRight.y, bottomLeft.y)
}

/** One recognized text box with its decoded logical-order text. */
data class OcrRecognizedLine(
    val quad: OcrQuad,
    val text: String,
    val confidence: Float,
) {
    val left: Float get() = quad.left
    val top: Float get() = quad.top
    val right: Float get() = quad.right
    val bottom: Float get() = quad.bottom
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/** Orders four points clockwise around their centroid, starting at the top-left. */
fun orderQuadCorners(points: List<OcrPoint>): OcrQuad? {
    if (points.size != 4) return null
    val cx = points.sumOf { it.x.toDouble() }.toFloat() / 4f
    val cy = points.sumOf { it.y.toDouble() }.toFloat() / 4f
    val sorted = points.sortedBy { atan2((it.y - cy).toDouble(), (it.x - cx).toDouble()) }
    val start = sorted.indices.minByOrNull { sorted[it].x + sorted[it].y } ?: 0
    val ordered = List(4) { sorted[(start + it) % 4] }
    return OcrQuad(ordered[0], ordered[1], ordered[2], ordered[3])
}

/**
 * DB post-processing for the PP-OCRv5 probability map.
 *
 * The map is thresholded at [thresh], connected components become candidate
 * text regions, low-score regions are dropped at [boxThresh], and each region
 * is expanded by the DBNet unclip distance then enclosed in its minimum-area
 * rectangle. Coordinates are in the probability map's pixel space.
 */
fun detectTextBoxes(
    probabilities: FloatArray,
    width: Int,
    height: Int,
    thresh: Float = 0.3f,
    boxThresh: Float = 0.6f,
    unclipRatio: Float = 1.5f,
    maxCandidates: Int = 1000,
    minSize: Float = 3f,
): List<OcrQuad> {
    if (width <= 0 || height <= 0 || probabilities.size < width * height) return emptyList()
    val total = width * height
    val visited = BooleanArray(total)
    val queue = IntArray(total)
    val boxes = mutableListOf<OcrQuad>()

    var start = 0
    while (start < total) {
        if (visited[start] || probabilities[start] < thresh) {
            start += 1
            continue
        }
        var head = 0
        var tail = 0
        queue[tail++] = start
        visited[start] = true
        val points = ArrayList<OcrPoint>()
        var probSum = 0f
        while (head < tail) {
            val index = queue[head++]
            val x = index % width
            val y = index / width
            points.add(OcrPoint(x.toFloat(), y.toFloat()))
            probSum += probabilities[index]
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= height) continue
                val row = yy * width
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val xx = x + dx
                    if (xx < 0 || xx >= width) continue
                    val next = row + xx
                    if (!visited[next] && probabilities[next] >= thresh) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
            }
        }
        if (points.size < 3) {
            start += 1
            continue
        }
        val score = probSum / points.size.toFloat()
        val rect = minAreaRect(points) ?: run {
            start += 1
            continue
        }
        val rectWidth = rect.halfWidth * 2f
        val rectHeight = rect.halfHeight * 2f
        if (min(rectWidth, rectHeight) < minSize || score < boxThresh) {
            start += 1
            continue
        }
        val area = rectWidth * rectHeight
        val perimeter = 2f * (rectWidth + rectHeight)
        if (area <= 0f || perimeter <= 0f) {
            start += 1
            continue
        }
        val offset = area * unclipRatio / perimeter
        val expandedWidth = rectWidth + 2f * offset
        val expandedHeight = rectHeight + 2f * offset
        if (min(expandedWidth, expandedHeight) < minSize + 2f) {
            start += 1
            continue
        }
        val quad = orderQuadCorners(rect.corners(offset))
        if (quad != null && boxes.size < maxCandidates) boxes.add(quad)
        start += 1
    }
    return boxes
}

internal data class OrientedRect(
    val cx: Float,
    val cy: Float,
    val ux: Float,
    val uy: Float,
    val vx: Float,
    val vy: Float,
    val halfWidth: Float,
    val halfHeight: Float,
) {
    fun corners(expand: Float = 0f): List<OcrPoint> {
        val hw = halfWidth + expand
        val hh = halfHeight + expand
        val corners = ArrayList<OcrPoint>(4)
        for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) {
            corners.add(
                OcrPoint(
                    cx + ux * sx * hw + vx * sy * hh,
                    cy + uy * sx * hw + vy * sy * hh,
                ),
            )
        }
        return corners
    }
}

/** Minimum-area enclosing rectangle of a point set (rotating over convex hull edges). */
internal fun minAreaRect(points: List<OcrPoint>): OrientedRect? {
    val hull = convexHull(points)
    if (hull.isEmpty()) return null
    if (hull.size == 1) {
        val p = hull[0]
        return OrientedRect(p.x, p.y, 1f, 0f, 0f, 1f, 0.5f, 0.5f)
    }
    if (hull.size == 2) {
        val a = hull[0]
        val b = hull[1]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy).coerceAtLeast(1e-6f)
        val ux = dx / len
        val uy = dy / len
        return OrientedRect(
            cx = (a.x + b.x) / 2f,
            cy = (a.y + b.y) / 2f,
            ux = ux,
            uy = uy,
            vx = -uy,
            vy = ux,
            halfWidth = len / 2f,
            halfHeight = 0.5f,
        )
    }
    var bestArea = Float.MAX_VALUE
    var best: OrientedRect? = null
    for (i in hull.indices) {
        val a = hull[i]
        val b = hull[(i + 1) % hull.size]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len < 1e-6f) continue
        val ux = dx / len
        val uy = dy / len
        val vx = -uy
        val vy = ux
        var minU = Float.MAX_VALUE
        var maxU = -Float.MAX_VALUE
        var minV = Float.MAX_VALUE
        var maxV = -Float.MAX_VALUE
        for (p in hull) {
            val pu = p.x * ux + p.y * uy
            val pv = p.x * vx + p.y * vy
            if (pu < minU) minU = pu
            if (pu > maxU) maxU = pu
            if (pv < minV) minV = pv
            if (pv > maxV) maxV = pv
        }
        val w = maxU - minU
        val h = maxV - minV
        val area = w * h
        if (area < bestArea) {
            bestArea = area
            val midU = (minU + maxU) / 2f
            val midV = (minV + maxV) / 2f
            best = OrientedRect(
                cx = ux * midU + vx * midV,
                cy = uy * midU + vy * midV,
                ux = ux,
                uy = uy,
                vx = vx,
                vy = vy,
                halfWidth = w / 2f,
                halfHeight = h / 2f,
            )
        }
    }
    return best
}

/** Andrew monotone-chain convex hull in counter-clockwise order. */
internal fun convexHull(points: List<OcrPoint>): List<OcrPoint> {
    val sorted = points.distinct().sortedWith(compareBy({ it.x }, { it.y }))
    if (sorted.size <= 2) return sorted
    val lower = ArrayList<OcrPoint>()
    for (p in sorted) {
        while (lower.size >= 2 && cross(lower[lower.lastIndex - 1], lower.last(), p) <= 0f) {
            lower.removeAt(lower.lastIndex)
        }
        lower.add(p)
    }
    val upper = ArrayList<OcrPoint>()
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

private fun cross(o: OcrPoint, a: OcrPoint, b: OcrPoint): Float =
    (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

/**
 * Orders recognized lines in correct reading order:
 * - multi-column pages and side-by-side pages are read column by column
 *   (right-to-left for Persian, left-to-right for English),
 * - headings that span all columns stay above the columns,
 * - lines inside a column are read top-to-bottom and right-to-left/left-to-right.
 *
 * Uses a recursive XY-cut with column detection first, so a long two-column
 * page is never interleaved row by row.
 */
fun orderOcrLines(lines: List<OcrRecognizedLine>, rtl: Boolean): List<OcrRecognizedLine> {
    if (lines.size <= 1) return lines
    val heights = lines.map { it.height.coerceAtLeast(1f) }.sorted()
    val medianHeight = heights[heights.size / 2]
    return xyCut(lines, rtl, medianHeight, 0)
}

private fun xyCut(
    items: List<OcrRecognizedLine>,
    rtl: Boolean,
    medianHeight: Float,
    depth: Int,
): List<OcrRecognizedLine> {
    if (items.size <= 1) return items
    if (depth >= 32) return fallbackLineOrder(items, rtl)

    val columnGap = max(10f, medianHeight * 0.5f)
    val vertical = findVerticalSplit(items, columnGap)
    if (vertical != null) {
        val (left, right) = vertical
        val columns = if (rtl) listOf(right, left) else listOf(left, right)
        return columns.flatMap { xyCut(it, rtl, medianHeight, depth + 1) }
    }

    val rowGap = max(4f, medianHeight * 0.35f)
    val horizontal = findHorizontalSplit(items, rowGap)
    if (horizontal != null) {
        val (top, bottom) = horizontal
        return xyCut(top, rtl, medianHeight, depth + 1) +
            xyCut(bottom, rtl, medianHeight, depth + 1)
    }
    return fallbackLineOrder(items, rtl)
}

private fun findVerticalSplit(
    items: List<OcrRecognizedLine>,
    minGap: Float,
): Pair<List<OcrRecognizedLine>, List<OcrRecognizedLine>>? {
    val sorted = items.sortedBy { it.left }
    val merged = ArrayList<Pair<Float, Float>>()
    for (item in sorted) {
        val left = item.left
        val right = item.right
        if (merged.isEmpty() || left > merged.last().second) {
            merged.add(left to right)
        } else if (right > merged.last().second) {
            merged[merged.lastIndex] = merged.last().first to right
        }
    }
    if (merged.size < 2) return null
    var bestGap = 0f
    var bestSplitX = 0f
    for (i in 0 until merged.size - 1) {
        val gapStart = merged[i].second
        val gapEnd = merged[i + 1].first
        val gap = gapEnd - gapStart
        if (gap >= minGap && gap > bestGap) {
            bestGap = gap
            bestSplitX = (gapStart + gapEnd) / 2f
        }
    }
    if (bestGap <= 0f) return null
    val left = items.filter { it.centerX < bestSplitX }
    val right = items.filter { it.centerX >= bestSplitX }
    if (left.isEmpty() || right.isEmpty()) return null
    return left to right
}

private fun findHorizontalSplit(
    items: List<OcrRecognizedLine>,
    minGap: Float,
): Pair<List<OcrRecognizedLine>, List<OcrRecognizedLine>>? {
    val sorted = items.sortedBy { it.top }
    var currentBottom = sorted.first().bottom
    var bestGap = 0f
    var bestSplitY = 0f
    for (i in 1 until sorted.size) {
        val item = sorted[i]
        val gap = item.top - currentBottom
        if (gap >= minGap && gap > bestGap) {
            bestGap = gap
            bestSplitY = (currentBottom + item.top) / 2f
        }
        if (item.bottom > currentBottom) currentBottom = item.bottom
    }
    if (bestGap <= 0f) return null
    val top = items.filter { it.centerY < bestSplitY }
    val bottom = items.filter { it.centerY >= bestSplitY }
    if (top.isEmpty() || bottom.isEmpty()) return null
    return top to bottom
}

private fun fallbackLineOrder(
    items: List<OcrRecognizedLine>,
    rtl: Boolean,
): List<OcrRecognizedLine> {
    val groups = mutableListOf<MutableList<OcrRecognizedLine>>()
    for (item in items.sortedBy { it.centerY }) {
        val target = groups.firstOrNull { group ->
            val reference = group.first()
            val overlap = verticalOverlap(reference, item)
            overlap >= 0.5f * min(reference.height.coerceAtLeast(1f), item.height.coerceAtLeast(1f))
        }
        if (target != null) target.add(item) else groups.add(mutableListOf(item))
    }
    groups.sortBy { group -> group.minOf { it.top } }
    return groups.flatMap { group ->
        if (rtl) {
            group.sortedWith(compareByDescending<OcrRecognizedLine> { it.left }.thenByDescending { it.right })
        } else {
            group.sortedWith(compareBy<OcrRecognizedLine> { it.left }.thenBy { it.right })
        }
    }
}

private fun verticalOverlap(a: OcrRecognizedLine, b: OcrRecognizedLine): Float =
    max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))

/**
 * Joins ordered boxes: boxes on the same visual line get a space, new lines get
 * a newline. Persian words already arrive in logical order from the recognizer.
 */
fun assembleOcrText(ordered: List<OcrRecognizedLine>): String {
    val builder = StringBuilder()
    var previous: OcrRecognizedLine? = null
    for (line in ordered) {
        val text = line.text.trim()
        if (text.isEmpty()) continue
        val prev = previous
        if (prev != null) {
            val minHeight = min(prev.height, line.height).coerceAtLeast(1f)
            val overlap = verticalOverlap(prev, line)
            val sameLine = overlap >= 0.5f * minHeight ||
                abs(prev.centerY - line.centerY) <= 0.35f * minHeight
            builder.append(if (sameLine) ' ' else '\n')
        }
        builder.append(text)
        previous = line
    }
    return builder.toString().trim()
}

/** Helpers used by tests and the engine to measure the four edges of a quad. */
fun OcrQuad.edgeLengths(): List<Float> = listOf(
    hypot(topRight.x - topLeft.x, topRight.y - topLeft.y),
    hypot(bottomRight.x - topRight.x, bottomRight.y - topRight.y),
    hypot(bottomLeft.x - bottomRight.x, bottomLeft.y - bottomRight.y),
    hypot(topLeft.x - bottomLeft.x, topLeft.y - bottomLeft.y),
)

/** True when the quad is fully inside a [width] x [height] bitmap. */
fun OcrQuad.isInside(width: Int, height: Int): Boolean =
    corners().all { it.x >= 0f && it.y >= 0f && it.x <= width && it.y <= height }

/** Euclidean length helper kept internal for geometry tests. */
internal fun distance(a: OcrPoint, b: OcrPoint): Float = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
