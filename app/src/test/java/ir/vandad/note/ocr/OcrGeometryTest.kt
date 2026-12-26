package ir.vandad.note.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class OcrGeometryTest {

    private fun line(left: Float, top: Float, right: Float, bottom: Float, text: String): OcrRecognizedLine =
        OcrRecognizedLine(
            quad = OcrQuad(
                topLeft = OcrPoint(left, top),
                topRight = OcrPoint(right, top),
                bottomRight = OcrPoint(right, bottom),
                bottomLeft = OcrPoint(left, bottom),
            ),
            text = text,
            confidence = 0.9f,
        )

    private fun mapWith(vararg blocks: Triple<IntRange, IntRange, Float>): Pair<FloatArray, Pair<Int, Int>> {
        val w = 260
        val h = 180
        val map = FloatArray(w * h) { 0.02f }
        for ((xs, ys, value) in blocks) {
            for (y in ys) for (x in xs) map[y * w + x] = value
        }
        return map to (w to h)
    }

    @Test
    fun detectTextBoxesFindsComponentsExpandsThemAndKeepsOrientation() {
        val (map, size) = mapWith(
            Triple(20..79, 20..35, 0.9f),
            Triple(100..179, 70..85, 0.9f),
        )
        val boxes = detectTextBoxes(map, size.first, size.second)
        assertEquals(2, boxes.size)
        val first = boxes.minByOrNull { it.left }!!
        assertTrue("unclip should expand left: ${first.left}", first.left < 16f)
        assertTrue("unclip should expand right: ${first.right}", first.right > 84f)
        assertTrue("unclip should expand top: ${first.top}", first.top < 16f)
        assertTrue("unclip should expand bottom: ${first.bottom}", first.bottom > 40f)
        val second = boxes.maxByOrNull { it.left }!!
        assertTrue(second.left > 90f && second.right > 180f)
        assertTrue(second.top > 55f && second.bottom > 90f)
    }

    @Test
    fun detectTextBoxesDropsLowScoreTinyAndNoiseComponents() {
        val (map, size) = mapWith(
            Triple(20..79, 20..35, 0.45f), // above thresh but mean score below boxThresh
            Triple(100..101, 20..21, 0.99f), // 2x2 block too small after unclip
        )
        map[60 * size.first + 200] = 0.99f // single pixel noise
        val boxes = detectTextBoxes(map, size.first, size.second)
        assertTrue(boxes.isEmpty())

        // Raising the same weak block above boxThresh accepts it.
        for (y in 20..35) for (x in 20..79) map[y * size.first + x] = 0.9f
        assertEquals(1, detectTextBoxes(map, size.first, size.second).size)
    }

    @Test
    fun minAreaRectFindsAxisAlignedAndRotatedEnclosingBoxes() {
        val axis = minAreaRect(
            listOf(OcrPoint(0f, 0f), OcrPoint(100f, 0f), OcrPoint(100f, 20f), OcrPoint(0f, 20f)),
        )
        assertNotNull(axis)
        assertEquals(20f, min(axis!!.halfWidth, axis.halfHeight) * 2f, 0.1f)
        assertEquals(100f, maxOf(axis.halfWidth, axis.halfHeight) * 2f, 0.1f)

        // A slanted band should have a rotated min-area rect, not its large axis-aligned bbox.
        val band = ArrayList<OcrPoint>()
        for (i in 0..100) {
            val cx = 20 + i
            val cy = 20 + i / 2f
            for (dy in -2..2) for (dx in -2..2) band.add(OcrPoint(cx + dx.toFloat(), cy + dy.toFloat()))
        }
        val rotated = minAreaRect(band)
        assertNotNull(rotated)
        val shortSide = min(rotated!!.halfWidth, rotated.halfHeight) * 2f
        assertTrue("band short side should stay small, was $shortSide", shortSide < 10f)
    }

    @Test
    fun detectTextBoxesHandlesSlantedComponent() {
        val w = 220
        val h = 160
        val map = FloatArray(w * h) { 0.02f }
        for (i in 0..70) {
            val cx = 40 + i
            val cy = 35 + i / 2
            for (dy in -4..4) for (dx in -3..3) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until w && y in 0 until h) map[y * w + x] = 0.92f
            }
        }
        val boxes = detectTextBoxes(map, w, h)
        assertEquals(1, boxes.size)
        val quad = boxes.single()
        val edges = quad.edgeLengths()
        assertTrue(edges.max() > 60f)
        assertTrue(quad.right - quad.left > 50f)
    }

    @Test
    fun rtlColumnsAreReadRightColumnFirstAndEnglishLeftColumnFirst() {
        val right = listOf(
            line(300f, 50f, 500f, 80f, "ر۱"),
            line(300f, 100f, 500f, 130f, "ر۲"),
            line(300f, 150f, 500f, 180f, "ر۳"),
        )
        val left = listOf(
            line(50f, 50f, 250f, 80f, "ل۱"),
            line(50f, 100f, 250f, 130f, "ل۲"),
            line(50f, 150f, 250f, 180f, "ل۳"),
        )
        val rtlOrdered = orderOcrLines(left + right, rtl = true)
        assertEquals(listOf("ر۱", "ر۲", "ر۳", "ل۱", "ل۲", "ل۳"), rtlOrdered.map { it.text })

        val ltrOrdered = orderOcrLines(right + left, rtl = false)
        assertEquals(listOf("ل۱", "ل۲", "ل۳", "ر۱", "ر۲", "ر۳"), ltrOrdered.map { it.text })
    }

    @Test
    fun spanningHeadingStaysAboveColumns() {
        val heading = line(50f, 10f, 500f, 30f, "عنوان")
        val right = listOf(
            line(300f, 60f, 500f, 90f, "ر۱"),
            line(300f, 110f, 500f, 140f, "ر۲"),
        )
        val left = listOf(
            line(50f, 60f, 250f, 90f, "ل۱"),
            line(50f, 110f, 250f, 140f, "ل۲"),
        )
        val ordered = orderOcrLines(right + left + heading, rtl = true)
        assertEquals(listOf("عنوان", "ر۱", "ر۲", "ل۱", "ل۲"), ordered.map { it.text })
    }

    @Test
    fun sideBySidePagesAreReadPageByPageRightToLeftForPersian() {
        val rightPage = listOf(
            line(520f, 40f, 780f, 70f, "صفحه راست ۱"),
            line(520f, 90f, 780f, 120f, "صفحه راست ۲"),
        )
        val leftPage = listOf(
            line(80f, 40f, 340f, 70f, "صفحه چپ ۱"),
            line(80f, 90f, 340f, 120f, "صفحه چپ ۲"),
        )
        val rtl = orderOcrLines(leftPage + rightPage, rtl = true)
        assertEquals(
            listOf("صفحه راست ۱", "صفحه راست ۲", "صفحه چپ ۱", "صفحه چپ ۲"),
            rtl.map { it.text },
        )
        val ltr = orderOcrLines(rightPage + leftPage, rtl = false)
        assertEquals(
            listOf("صفحه چپ ۱", "صفحه چپ ۲", "صفحه راست ۱", "صفحه راست ۲"),
            ltr.map { it.text },
        )
    }

    @Test
    fun sameLineBoxesAreOrderedByDirectionAndJoinedWithSpaces() {
        val a = line(100f, 100f, 180f, 120f, "Hello")
        val b = line(200f, 100f, 280f, 120f, "world")
        assertEquals(listOf("world", "Hello"), orderOcrLines(listOf(a, b), rtl = true).map { it.text })
        assertEquals(listOf("Hello", "world"), orderOcrLines(listOf(a, b), rtl = false).map { it.text })
        assertEquals("world Hello", assembleOcrText(orderOcrLines(listOf(a, b), rtl = true)))
        assertEquals("Hello world", assembleOcrText(orderOcrLines(listOf(a, b), rtl = false)))
    }

    @Test
    fun assembleJoinsSameLineWithSpaceAndNewLineWithNewline() {
        val ordered = listOf(
            line(10f, 10f, 50f, 30f, " سلام "),
            line(60f, 10f, 100f, 30f, "دنیا"),
            line(10f, 40f, 80f, 60f, "خط دوم"),
            line(10f, 70f, 80f, 90f, "   "),
            line(10f, 100f, 80f, 120f, "پایان"),
        )
        assertEquals("سلام دنیا\nخط دوم\nپایان", assembleOcrText(ordered))
        assertEquals("", assembleOcrText(emptyList()))
    }
}
