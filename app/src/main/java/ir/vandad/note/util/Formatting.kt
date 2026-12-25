package ir.vandad.note.util

import java.time.Instant
import java.time.ZoneId

/** "امروز، ۰۹:۳۰" / "دیروز، ۱۸:۰۵" / "۳ دی" / "۳ دی ۱۴۰۵" */
fun formatRelativeDate(
    millis: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val date = dateTime.toLocalDate()
    val time = toPersianDigits("%02d:%02d".format(dateTime.hour, dateTime.minute))
    return when {
        date == today -> "امروز، $time"
        date == today.minusDays(1) -> "دیروز، $time"
        date.year == today.year -> {
            val jalali = date.toJalali()
            "${toPersianDigits(jalali.day.toString())} ${monthName(jalali.month)}"
        }
        else -> date.toJalali().formatPersian()
    }
}

/** "پنجشنبه ۳ دی ۱۴۰۵، ساعت ۰۹:۳۰" */
fun formatDateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
    val date = dateTime.toLocalDate().toPersianDayTitle()
    val time = toPersianDigits("%02d:%02d".format(dateTime.hour, dateTime.minute))
    return "$date، ساعت $time"
}

/** First letter or digit of a course name, used in the course tile. */
fun monogramOf(name: String): String {
    val trimmed = name.trim()
    val first = trimmed.firstOrNull { it.isLetterOrDigit() } ?: trimmed.firstOrNull() ?: return "د"
    return first.toString().uppercase()
}

/** "۵" for 5; counts stay in Persian digits everywhere in the UI. */
fun persianCount(count: Int): String = toPersianDigits(count.toString())
