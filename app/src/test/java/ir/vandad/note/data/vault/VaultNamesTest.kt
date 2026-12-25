package ir.vandad.note.data.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultNamesTest {

    @Test
    fun keepsPersianLettersAndSpaces() {
        assertEquals("ریاضی ۱", VaultNames.sanitize("ریاضی ۱", fallback = "درس"))
        assertEquals("فصل ۳ - مشتق", VaultNames.sanitize("  فصل ۳ - مشتق  ", fallback = "درس"))
    }

    @Test
    fun replacesCharactersThatBreakFileNames() {
        val sanitized = VaultNames.sanitize("آمار / فصل: ۱*؟", fallback = "درس")
        for (bad in listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')) {
            assertFalse("Found $bad in $sanitized", sanitized.contains(bad))
        }
        assertTrue(sanitized.contains("آمار"))
    }

    @Test
    fun removesControlCharactersAndLineBreaks() {
        val sanitized = VaultNames.sanitize("خط\nاول\tدوم", fallback = "درس")
        assertFalse(sanitized.contains('\n'))
        assertFalse(sanitized.contains('\t'))
        assertTrue(sanitized.contains("خط"))
        assertTrue(sanitized.contains("دوم"))
    }

    @Test
    fun emptyOrDotsOnlyFallsBack() {
        assertEquals("جزوه", VaultNames.sanitize("", fallback = "جزوه"))
        assertEquals("جزوه", VaultNames.sanitize("   ", fallback = "جزوه"))
        assertEquals("جزوه", VaultNames.sanitize("...", fallback = "جزوه"))
    }

    @Test
    fun trimsDotsAtBothEnds() {
        assertEquals("مخفی", VaultNames.sanitize(" .مخفی... ", fallback = "درس"))
    }

    @Test
    fun avoidsWindowsReservedNames() {
        assertEquals("CON-", VaultNames.sanitize("CON", fallback = "درس"))
        assertEquals("nul-", VaultNames.sanitize("nul", fallback = "درس"))
    }

    @Test
    fun limitsLength() {
        val sanitized = VaultNames.sanitize("ا".repeat(200), fallback = "درس")
        assertTrue(sanitized.length <= 80)
    }

    @Test
    fun titleComesFromFileName() {
        assertEquals("فصل ۳", VaultNames.titleFromNoteFile("فصل ۳.md"))
        assertEquals("بدون عنوان", VaultNames.titleFromNoteFile(".md"))
    }
}
