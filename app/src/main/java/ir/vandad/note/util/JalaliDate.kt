package ir.vandad.note.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Persian (Jalali) calendar date.
 * The conversion is a Kotlin port of the well-tested jalaali-js algorithm.
 */
data class JalaliDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<JalaliDate> {
    override fun compareTo(other: JalaliDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    /** "1405/10/03" */
    fun format(): String = "%04d/%02d/%02d".format(year, month, day)

    /** "۳ دی ۱۴۰۵" */
    fun formatPersian(): String =
        "${toPersianDigits(day.toString())} ${monthName(month)} ${toPersianDigits(year.toString())}"

    fun toLocalDate(): LocalDate = JalaliConverter.jalaliToGregorian(this)
}

private val PERSIAN_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

fun monthName(jalaliMonth: Int): String {
    require(jalaliMonth in 1..12) { "Invalid Jalali month: $jalaliMonth" }
    return PERSIAN_MONTHS[jalaliMonth - 1]
}

fun toPersianDigits(input: String): String =
    buildString(input.length) {
        for (ch in input) {
            append(if (ch in '0'..'9') PERSIAN_DIGITS[ch - '0'] else ch)
        }
    }

fun toLatinDigits(input: String): String =
    buildString(input.length) {
        for (ch in input) {
            val index = PERSIAN_DIGITS.indexOf(ch)
            append(if (index >= 0) ('0' + index) else ch)
        }
    }

object JalaliConverter {
    private val BREAKS = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )

    private data class JalCalResult(val leap: Int, val gy: Int, val march: Int)

    private fun jalCal(jy: Int): JalCalResult {
        val bl = BREAKS.size
        val gy = jy + 621
        var leapJ = -14
        var jp = BREAKS[0]
        var jump = 0

        require(jy >= BREAKS[0] && jy < BREAKS[bl - 1]) {
            "Jalali year out of supported range: $jy"
        }

        for (i in 1 until bl) {
            val jm = BREAKS[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += (jump / 33) * 8 + (jump % 33) / 4
            jp = jm
        }
        var n = jy - jp
        leapJ += (n / 33) * 8 + (mod(n, 33) + 3) / 4
        if (mod(jump, 33) == 4 && jump - n == 4) leapJ += 1
        val leapG = (gy / 4) - (((gy / 100 + 1) * 3) / 4) - 150
        val march = 20 + leapJ - leapG

        if (jump - n < 6) n = n - jump + ((jump + 4) / 33) * 33
        var leap = mod(mod(n + 1, 33) - 1, 4)
        if (leap == -1) leap = 4

        return JalCalResult(leap = leap, gy = gy, march = march)
    }

    /** Gregorian to Julian day number. */
    private fun g2d(gy: Int, gm: Int, gd: Int): Long {
        var d = ((gy + (gm - 8) / 6 + 100100) * 1461) / 4 +
            (153 * mod(gm + 9, 12) + 2) / 5 + gd - 34840408
        d = d - ((gy + 100100 + (gm - 8) / 6) / 100) * 3 / 4 + 752
        return d.toLong()
    }

    private fun d2g(jdn: Long): Triple<Int, Int, Int> {
        var j = 4 * jdn + 139361631
        j += ((4 * jdn + 183187720) / 146097) * 3 / 4 * 4 - 3908
        val i = ((j % 1461).nonNegative()) / 4 * 5 + 308
        val gd = (((i % 153).nonNegative()) / 5 + 1).toInt()
        val gm = ((i / 153 % 12) + 1).toInt()
        val gy = (j / 1461 - 100100 + (8 - gm) / 6).toInt()
        return Triple(gy, gm, gd)
    }

    private fun j2d(jy: Int, jm: Int, jd: Int): Long {
        val r = jalCal(jy)
        return g2d(r.gy, 3, r.march) + (jm - 1) * 31L - (jm / 7) * (jm - 7) + jd - 1
    }

    private fun d2j(jdn: Long): JalaliDate {
        val gy = d2g(jdn).first
        var jy = gy - 621
        val r = jalCal(jy)
        val jdn1f = g2d(gy, 3, r.march)
        var k = jdn - jdn1f
        if (k >= 0) {
            if (k <= 185) {
                val jm = 1 + (k / 31).toInt()
                val jd = (k % 31).toInt() + 1
                return JalaliDate(jy, jm, jd)
            }
            k -= 186
        } else {
            jy -= 1
            k += 179
            if (r.leap == 1) k += 1
        }
        val jm = 7 + (k / 30).toInt()
        val jd = (k % 30).toInt() + 1
        return JalaliDate(jy, jm, jd)
    }

    private fun mod(a: Int, b: Int): Int = a - (a / b) * b
    private fun Long.nonNegative(): Long = ((this % 1461) + 1461) % 1461

    fun gregorianToJalali(year: Int, month: Int, day: Int): JalaliDate =
        d2j(g2d(year, month, day))

    fun jalaliToGregorian(jalali: JalaliDate): LocalDate {
        require(jalali.month in 1..12) { "Invalid Jalali month: ${jalali.month}" }
        val maxDay = monthLength(jalali.year, jalali.month)
        require(jalali.day in 1..maxDay) { "Invalid Jalali day: ${jalali.day} for ${jalali.year}/${jalali.month}" }
        val (gy, gm, gd) = d2g(j2d(jalali.year, jalali.month, jalali.day))
        return LocalDate.of(gy, gm, gd)
    }

    fun isLeapYear(jalaliYear: Int): Boolean = jalCal(jalaliYear).leap == 0

    /** Number of days in a Jalali month: 31, 30 or 29 (Esfand in a leap year has 30). */
    fun monthLength(jalaliYear: Int, jalaliMonth: Int): Int = when {
        jalaliMonth in 1..6 -> 31
        jalaliMonth in 7..11 -> 30
        jalaliMonth == 12 -> if (isLeapYear(jalaliYear)) 30 else 29
        else -> throw IllegalArgumentException("Invalid Jalali month: $jalaliMonth")
    }
}

// --- Helper functions used across the app ---

fun LocalDate.toJalali(): JalaliDate =
    JalaliConverter.gregorianToJalali(year, monthValue, dayOfMonth)

fun LocalDate.toJalaliString(): String = toJalali().format()

fun LocalDate.toJalaliPersianString(): String = toJalali().formatPersian()

fun jalaliToLocalDate(jy: Int, jm: Int, jd: Int): LocalDate =
    JalaliConverter.jalaliToGregorian(JalaliDate(jy, jm, jd))

fun persianWeekdayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> "شنبه"
    DayOfWeek.SUNDAY -> "یکشنبه"
    DayOfWeek.MONDAY -> "دوشنبه"
    DayOfWeek.TUESDAY -> "سه‌شنبه"
    DayOfWeek.WEDNESDAY -> "چهارشنبه"
    DayOfWeek.THURSDAY -> "پنجشنبه"
    DayOfWeek.FRIDAY -> "جمعه"
}

/** "پنجشنبه ۳ دی ۱۴۰۵" */
fun LocalDate.toPersianDayTitle(): String =
    "${persianWeekdayName(dayOfWeek)} ${toJalali().formatPersian()}"

/** "دی ۱۴۰۵" */
fun jalaliMonthTitle(year: Int, month: Int): String =
    "${monthName(month)} ${toPersianDigits(year.toString())}"

/**
 * Parses a Jalali date written as "1405/10/03" or "1405-10-03"
 * (Latin or Persian digits). Returns null when the text is not a valid date.
 */
fun parseJalaliDate(input: String): LocalDate? {
    val parts = toLatinDigits(input.trim()).split('/', '-', ' ').filter { it.isNotBlank() }
    if (parts.size != 3) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    return runCatching { JalaliConverter.jalaliToGregorian(JalaliDate(year, month, day)) }.getOrNull()
}

/** Gregorian epoch day, the form stored in the database. */
fun LocalDate.toEpochDayLong(): Long = toEpochDay()

fun Long.epochDayToLocalDate(): LocalDate = LocalDate.ofEpochDay(this)

fun Long.epochDayToJalali(): JalaliDate = epochDayToLocalDate().toJalali()

fun LocalDate.toStartOfDayMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zone).toInstant().toEpochMilli()

fun Long.millisToLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
