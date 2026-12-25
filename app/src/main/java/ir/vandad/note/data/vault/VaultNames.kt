package ir.vandad.note.data.vault

/** Turns course names and note titles into safe file names on any file system. */
object VaultNames {
    const val NOTE_EXTENSION = ".md"
    private const val MAX_LENGTH = 80
    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val MULTI_SPACE = Regex("\\s+")
    private val WINDOWS_RESERVED = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    /**
     * Keeps Persian and English letters and digits. Replaces characters that are not
     * allowed in file names, removes trailing dots and spaces (Obsidian and Windows
     * do not like them), and falls back to [fallback] when nothing is left.
     */
    fun sanitize(raw: String, fallback: String): String {
        var name = INVALID_CHARS.replace(raw, "-")
        name = MULTI_SPACE.replace(name, " ").trim()
        name = name.trim('.', ' ')
        if (name.startsWith(".")) name = name.trimStart('.', ' ')
        if (name.isEmpty()) name = fallback
        if (name.length > MAX_LENGTH) name = name.take(MAX_LENGTH).trimEnd('.', ' ')
        if (name.isEmpty()) name = fallback
        if (name.substringBefore('.').uppercase() in WINDOWS_RESERVED) name = "$name-"
        return name
    }

    fun titleFromNoteFile(fileName: String): String =
        fileName.removeSuffix(NOTE_EXTENSION).trim().ifEmpty { "بدون عنوان" }
}
