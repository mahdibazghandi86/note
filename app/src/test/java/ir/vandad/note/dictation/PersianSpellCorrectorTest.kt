package ir.vandad.note.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersianSpellCorrectorTest {

    @Test
    fun detectsPersianAndEnglishFromLetters() {
        assertEquals(DetectedLanguage.PERSIAN, PersianSpellCorrector.detectLanguage("سلام دنیا"))
        assertEquals(DetectedLanguage.ENGLISH, PersianSpellCorrector.detectLanguage("hello world"))
        assertEquals(DetectedLanguage.PERSIAN, PersianSpellCorrector.detectLanguage("سلام دنیا hello"))
        assertEquals(DetectedLanguage.ENGLISH, PersianSpellCorrector.detectLanguage("hello سلام"))
        assertNull(PersianSpellCorrector.detectLanguage("۱۲۳ ، !"))
        assertNull(PersianSpellCorrector.detectLanguage(""))
    }

    @Test
    fun manualLanguageOverridesTheDetector() {
        assertEquals(
            DetectedLanguage.PERSIAN,
            PersianSpellCorrector.resolveLanguage(DictationLanguage.PERSIAN, "hello world"),
        )
        assertEquals(
            DetectedLanguage.ENGLISH,
            PersianSpellCorrector.resolveLanguage(DictationLanguage.ENGLISH, "سلام دنیا"),
        )
        assertEquals(
            DetectedLanguage.ENGLISH,
            PersianSpellCorrector.resolveLanguage(DictationLanguage.AUTO, "hello"),
        )
        assertEquals(
            DetectedLanguage.PERSIAN,
            PersianSpellCorrector.resolveLanguage(DictationLanguage.AUTO, "۱۲۳"),
        )
    }

    @Test
    fun normalizesArabicLettersDiacriticsAndDigits() {
        assertEquals("یک کتاب", PersianSpellCorrector.normalizeCharacters("يك كتاب"))
        assertEquals("مدرسه", PersianSpellCorrector.normalizeCharacters("مدرسة"))
        assertEquals("مدرسه", PersianSpellCorrector.normalizeCharacters("مَدرَسه"))
        assertEquals("۱۲۳۴", PersianSpellCorrector.normalizeCharacters("١٢٣٤"))
        assertEquals("۱۲۰", PersianSpellCorrector.normalizeCharacters("۱۲۰"))
        // Hamza on yeh is correct Persian spelling and must be preserved.
        assertEquals("تأثیر مسئله", PersianSpellCorrector.normalizeCharacters("تأثیر مسئله"))
    }

    @Test
    fun fixesCommonMisspellingsWithLocalDictionary() {
        assertEquals("حاضر", PersianSpellCorrector.correct("حاظر", DetectedLanguage.PERSIAN))
        assertEquals("استفاده", PersianSpellCorrector.correct("اسفاده", DetectedLanguage.PERSIAN))
        assertEquals("اطلاعات", PersianSpellCorrector.correct("اطلعات", DetectedLanguage.PERSIAN))
        assertEquals("دانشگاه", PersianSpellCorrector.correct("دانشگاع", DetectedLanguage.PERSIAN))
        assertEquals("ریاضی", PersianSpellCorrector.correct("ریاظی", DetectedLanguage.PERSIAN))
        assertEquals("مدرسه", PersianSpellCorrector.correct("مدرصه", DetectedLanguage.PERSIAN))
        assertEquals("به‌هرحال", PersianSpellCorrector.correct("بهرحال", DetectedLanguage.PERSIAN))
    }

    @Test
    fun addsZwnjToMiAndNamiVerbs() {
        assertEquals("می‌شود", PersianSpellCorrector.correct("میشود", DetectedLanguage.PERSIAN))
        assertEquals("نمی‌شود", PersianSpellCorrector.correct("نمیشود", DetectedLanguage.PERSIAN))
        assertEquals("می‌کند", PersianSpellCorrector.correct("میکند", DetectedLanguage.PERSIAN))
        assertEquals("نمی‌کند", PersianSpellCorrector.correct("نمیکند", DetectedLanguage.PERSIAN))
        assertEquals("می‌روم", PersianSpellCorrector.correct("میروم", DetectedLanguage.PERSIAN))
        assertEquals("می‌خواهم", PersianSpellCorrector.correct("میخواهم", DetectedLanguage.PERSIAN))
        assertEquals("می‌شود", PersianSpellCorrector.correct("می شود", DetectedLanguage.PERSIAN))
        assertEquals("نمی‌شود", PersianSpellCorrector.correct("نمی شود", DetectedLanguage.PERSIAN))
        // Already correct text stays correct.
        assertEquals("می‌شود", PersianSpellCorrector.correct("می‌شود", DetectedLanguage.PERSIAN))
        assertEquals("نمی‌کند", PersianSpellCorrector.correct("نمی‌کند", DetectedLanguage.PERSIAN))
    }

    @Test
    fun leavesNonVerbMiWordsAlone() {
        assertEquals("میان", PersianSpellCorrector.correct("میان", DetectedLanguage.PERSIAN))
        assertEquals("میز", PersianSpellCorrector.correct("میز", DetectedLanguage.PERSIAN))
        assertEquals("میدان", PersianSpellCorrector.correct("میدان", DetectedLanguage.PERSIAN))
        assertEquals("می‌شود یا نمی‌شود، خوب است.", PersianSpellCorrector.correct("میشود یا نمیشود، خوب است.", DetectedLanguage.PERSIAN))
        assertEquals("می را دیدم", PersianSpellCorrector.correct("می را دیدم", DetectedLanguage.PERSIAN))
    }

    @Test
    fun keepsPunctuationAndEnglishText() {
        assertEquals(
            "می‌شود، خوب است!",
            PersianSpellCorrector.correct("میشود، خوب است!", DetectedLanguage.PERSIAN),
        )
        assertEquals(
            "The derivative of x squared is 2x.",
            PersianSpellCorrector.correct("The derivative of x squared is 2x.", DetectedLanguage.ENGLISH),
        )
        assertEquals(
            "میشود hello",
            PersianSpellCorrector.correct("میشود hello", DetectedLanguage.ENGLISH),
        )
    }
}
