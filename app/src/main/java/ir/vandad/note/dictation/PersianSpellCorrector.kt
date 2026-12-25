package ir.vandad.note.dictation

/**
 * Fully local Persian spelling help for dictation.
 *
 * Only script normalization, a small explicit dictionary of common Persian
 * misspellings and common "می/نمی" verb spacing are applied. There is no
 * network call and no language model here.
 */
object PersianSpellCorrector {
    private const val ZWNJ = "\u200C"

    private val PERSIAN_STEMS = listOf(
        "شود", "شوم", "شوی", "شویم", "شوید", "شوند", "شد", "شدم", "شدی", "شدیم", "شدید", "شدند",
        "کند", "کنم", "کنی", "کنیم", "کنید", "کنند", "کرد", "کردم", "کردی", "کردیم", "کردید", "کردند",
        "رود", "روم", "روی", "رویم", "روید", "روند", "رفت", "رفتم", "رفتی", "رفتیم", "رفتید", "رفتند",
        "آید", "آیم", "آیی", "آییم", "آیند", "آمد", "آمدم", "آمدی", "آمدیم", "آمدید", "آمدند",
        "گیرد", "گیرم", "گیری", "گیریم", "گیرید", "گیرند", "گرفت", "گرفتم", "گرفتی", "گرفتیم", "گرفتید", "گرفتند",
        "گوید", "گویم", "گویی", "گوییم", "گویید", "گویند", "گفت", "گفتم", "گفتی", "گفتیم", "گفتید", "گفتند",
        "بیند", "بینم", "بینی", "بینیم", "بینید", "بینند", "دید", "دیدم", "دیدی", "دیدیم", "دیدید", "دیدند",
        "داند", "دانم", "دانی", "دانیم", "دانید", "دانند", "دانست", "دانستم", "دانستی", "دانستیم",
        "خواهد", "خواهم", "خواهی", "خواهیم", "خواهید", "خواهند", "خواست", "خواستم", "خواستی", "خواستیم",
        "خورد", "خورم", "خوری", "خوریم", "خورید", "خورند",
        "نویسد", "نویسم", "نویسی", "نویسیم", "نویسید", "نویسند", "نوشت", "نوشتم", "نوشتی", "نوشتیم",
        "خواند", "خوانم", "خوانی", "خوانیم", "خوانید", "خوانند", "خواندم", "خواندی", "خواندیم",
        "فهمد", "فهمم", "فهمی", "فهمیم", "فهمید", "فهمند", "فهمیدم", "فهمیدی",
        "دهد", "دهم", "دهی", "دهیم", "دهید", "دهند", "داد", "دادم", "دادی", "دادیم", "دادید", "دادند",
        "گذارد", "گذارم", "گذاری", "گذاریم", "گذارید", "گذارند", "گذاشت", "گذاشتم", "گذاشتی", "گذاشتیم",
        "سازد", "سازم", "سازی", "سازیم", "سازید", "سازند", "ساخت", "ساختم", "ساختی", "ساختیم",
        "شنود", "شنوم", "شنوی", "شنویم", "شنوید", "شنوند", "شنید", "شنیدم", "شنیدی", "شنیدیم",
        "رسد", "رسم", "رسی", "رسیم", "رسید", "رسند", "رسیدم", "رسیدی", "رسیدیم",
        "آورد", "آوردم", "آوردی", "آوردیم", "آوردند", "آورم", "آورند",
        "برد", "برم", "بری", "بریم", "برید", "برند", "بست", "بستم", "بستی", "بستیم",
        "آموزد", "آموزم", "آموزی", "آموزیم", "آموزند", "آموخت", "آموختم", "آموختی", "آموختیم",
        "پرسد", "پرسم", "پرسی", "پرسیم", "پرسید", "پرسند", "پرسیدم", "پرسیدی",
        "زند", "زنم", "زنی", "زنیم", "زنید", "زنند", "زد", "زدم", "زدی", "زدیم",
        "ایستد", "ایستم", "ایستی", "ایستیم", "ایستاد", "ایستادم", "ایستادی",
        "نشیند", "نشینم", "نشینی", "نشینیم", "نشست", "نشستم", "نشستی", "نشستیم",
        "ماند", "مانم", "مانی", "مانیم", "مانند", "ماندم", "ماندی", "ماندیم",
        "شکند", "شکنم", "شکنی", "شکنیم", "شکست", "شکستم", "شکستی", "شکستیم",
    )

    // Common spoken forms that need the same ZWNJ after می/نمی.
    private val SPOKEN_STEMS = listOf(
        "شه", "شد", "شم", "شی", "شیم", "شید", "شن",
        "رم", "ری", "ره", "ریم", "رید", "رن",
        "خوام", "خواد", "خوای", "خوایم", "خواید", "خوان",
        "تونم", "تونی", "تونه", "تونیم", "تونید", "تونن",
        "دونم", "دونی", "دونه", "دونیم", "دونید", "دونن",
        "بیام", "بیاد", "بیای", "بیایم", "بیاید", "بیان",
        "بگم", "بگی", "بگه", "بگیم", "بگید", "بگن",
        "کنم", "کنی", "کنه", "کنیم", "کنید", "کنن",
        "زنم", "زنی", "زنه", "زنیم", "زنید", "زنن",
        "خورم", "خوری", "خوره", "خوریم", "خورید", "خورن",
        "بینم", "بینی", "بینه", "بینیم", "بینید", "بینن",
        "گیرم", "گیری", "گیره", "گیریم", "گیرید", "گیرن",
        "خونم", "خونی", "خونه", "خونیم", "خونید", "خونن",
        "فهمم", "فهمی", "فهمه", "فهمیم", "فهمید", "فهمن",
        "بخوام", "بخواد", "بخوای", "بخوایم", "بخواید",
        "دارم", "داری", "داره", "داریم", "دارید", "دارن",
    )

    private val JOINABLE_STEMS: Set<String> = (PERSIAN_STEMS + SPOKEN_STEMS).toSet()

    private val WORD_FIXES: Map<String, String> = buildMap {
        // Common Persian spelling mistakes and ASR confusions.
        put("حاظر", "حاضر")
        put("حاظرم", "حاضرم")
        put("حاظرند", "حاضرند")
        put("اسفاده", "استفاده")
        put("اطلعات", "اطلاعات")
        put("دانشگاع", "دانشگاه")
        put("ریاظی", "ریاضی")
        put("مدرصه", "مدرسه")
        put("بهرحال", "به‌هرحال")
        put("بناابراین", "بنابراین")
        put("درحال", "در حال")
        put("بخاطر", "به‌خاطر")
        put("بهخاطر", "به‌خاطر")
        put("خیلیخوب", "خیلی خوب")

        for (stem in PERSIAN_STEMS + SPOKEN_STEMS) {
            put("می$stem", "می$ZWNJ$stem")
            put("نمی$stem", "نمی$ZWNJ$stem")
        }
    }

    private val WORD_TOKEN = Regex("[\\p{L}\\p{M}\\u200C]+")
    private val MI_SPACE = Regex("(?<![\\p{L}\\p{M}\\u200C])(نمی|می) +([\\p{L}\\p{M}\\u200C]+)")

    /**
     * Detects Persian vs English from the letters of [text].
     * Returns null when there are no Persian or Latin letters yet.
     */
    fun detectLanguage(text: String): DetectedLanguage? {
        var persian = 0
        var english = 0
        for (ch in text) {
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> english++
                isPersianLetter(ch) -> persian++
            }
        }
        if (persian == 0 && english == 0) return null
        return if (persian >= english) DetectedLanguage.PERSIAN else DetectedLanguage.ENGLISH
    }

    /** Manual mode wins; AUTO uses the local detector, defaulting to Persian. */
    fun resolveLanguage(mode: DictationLanguage, text: String): DetectedLanguage = when (mode) {
        DictationLanguage.PERSIAN -> DetectedLanguage.PERSIAN
        DictationLanguage.ENGLISH -> DetectedLanguage.ENGLISH
        DictationLanguage.AUTO -> detectLanguage(text) ?: DetectedLanguage.PERSIAN
    }

    /** Applies local normalization and dictionary spelling fixes for the resolved language. */
    fun correct(text: String, language: DetectedLanguage): String {
        if (text.isEmpty() || language != DetectedLanguage.PERSIAN) return text
        var result = normalizeCharacters(text)
        result = WORD_TOKEN.replace(result) { match -> WORD_FIXES[match.value] ?: match.value }
        result = MI_SPACE.replace(result) { match ->
            val prefix = match.groupValues[1]
            val verb = match.groupValues[2]
            if (verb in JOINABLE_STEMS) "$prefix$ZWNJ$verb" else match.value
        }
        return result
    }

    /** Character-level Persian normalization only (Arabic letters, diacritics, digits). */
    fun normalizeCharacters(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                'ي', 'ى' -> append('ی')
                'ك' -> append('ک')
                'ة' -> append('ه')
                'ـ' -> Unit
                in '\u064B'..'\u0652' -> Unit
                in '\u0660'..'\u0669' -> append(('۰'.code + (ch.code - '٠'.code)).toChar())
                in '\u06F0'..'\u06F9' -> append(ch)
                else -> append(ch)
            }
        }
    }

    private fun isPersianLetter(ch: Char): Boolean {
        val block = when (ch.code) {
            in 0x0600..0x06FF -> true
            in 0x0750..0x077F -> true
            in 0x08A0..0x08FF -> true
            in 0xFB50..0xFDFF -> true
            in 0xFE70..0xFEFF -> true
            else -> false
        }
        return block && ch.isLetter()
    }
}
