package ir.vandad.note.data.search

/** A half-open range [start, end) in original text. */
data class HighlightRange(val start: Int, val end: Int)

/**
 * Search normalization for Persian and English text with a map back to the
 * original characters, so highlighting and snippets stay accurate.
 *
 * Rules: Arabic yeh/kaf to Persian, alef variants unified, heh variants unified,
 * diacritics and tatweel removed, Persian/Arabic digits to Latin, half-space
 * and whitespace collapsed to one space, Latin letters lower-cased.
 */
class NormalizedText private constructor(
    val original: String,
    val normalized: String,
    private val starts: IntArray,
    private val ends: IntArray,
) {
    fun originalStart(normalizedIndex: Int): Int {
        if (starts.isEmpty()) return 0
        return starts[normalizedIndex.coerceIn(0, starts.lastIndex)]
    }

    /** Original exclusive end for a normalized exclusive end. */
    fun originalEnd(normalizedEndExclusive: Int): Int {
        if (ends.isEmpty()) return original.length
        val index = (normalizedEndExclusive - 1).coerceIn(0, ends.lastIndex)
        return ends[index]
    }

    companion object {
        fun of(text: String): NormalizedText {
            val out = StringBuilder(text.length)
            val startList = ArrayList<Int>(text.length)
            val endList = ArrayList<Int>(text.length)

            for (index in text.indices) {
                val ch = text[index]
                if (ch == '\u200C' || ch == '\u200D' || ch == '\uFEFF' || ch.isWhitespace()) {
                    if (out.isNotEmpty() && out[out.length - 1] != ' ') {
                        out.append(' ')
                        startList.add(index)
                        endList.add(index + 1)
                    }
                    continue
                }
                val mapped: Char? = when {
                    ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' || ch in '\u06D6'..'\u06ED' -> null
                    ch == '\u064A' || ch == '\u0649' -> '\u06CC' // ي، ى -> ی
                    ch == '\u0643' -> '\u06A9' // ك -> ک
                    ch == '\u0629' || ch == '\u06C0' -> '\u0647' // ة، ۀ -> ه
                    ch == '\u0622' || ch == '\u0623' || ch == '\u0625' || ch == '\u0671' -> '\u0627' // آ، أ، إ، ٱ -> ا
                    ch in '\u06F0'..'\u06F9' -> '0' + (ch.code - 0x06F0)
                    ch in '\u0660'..'\u0669' -> '0' + (ch.code - 0x0660)
                    else -> ch.lowercaseChar()
                }
                if (mapped != null) {
                    out.append(mapped)
                    startList.add(index)
                    endList.add(index + 1)
                }
            }

            // No trailing space in the normalized text.
            if (out.isNotEmpty() && out[out.length - 1] == ' ') {
                out.deleteCharAt(out.length - 1)
                startList.removeAt(startList.lastIndex)
                endList.removeAt(endList.lastIndex)
            }

            return NormalizedText(
                original = text,
                normalized = out.toString(),
                starts = startList.toIntArray(),
                ends = endList.toIntArray(),
            )
        }
    }
}

/** Normalized text used both for the FTS5 index and for every query. */
fun normalizePersian(text: String): String = NormalizedText.of(text).normalized

private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+")

/** Words of a search query after Persian normalization. */
fun searchTokens(query: String): List<String> {
    val normalized = normalizePersian(query)
    if (normalized.isEmpty()) return emptyList()
    return TOKEN_REGEX.findAll(normalized)
        .map { it.value }
        .filter { it.isNotEmpty() }
        .distinct()
        .toList()
}

/**
 * Positions of query words in [text]. Matching uses Persian normalization, so
 * a query like «مي‌شود» highlights «می‌شود» and «می شود» as well.
 */
fun highlightRanges(text: String, tokens: List<String>): List<HighlightRange> {
    if (text.isEmpty() || tokens.isEmpty()) return emptyList()
    val normalized = NormalizedText.of(text)
    val ranges = mutableListOf<HighlightRange>()
    for (rawToken in tokens) {
        val token = normalizePersian(rawToken)
        if (token.isEmpty() || token.length > normalized.normalized.length) continue
        var from = 0
        while (from <= normalized.normalized.length - token.length) {
            val found = normalized.normalized.indexOf(token, from)
            if (found == -1) break
            val start = normalized.originalStart(found)
            val end = normalized.originalEnd(found + token.length)
            if (end > start) ranges.add(HighlightRange(start, end))
            from = found + token.length.coerceAtLeast(1)
        }
    }
    if (ranges.isEmpty()) return emptyList()
    ranges.sortBy { it.start }
    val merged = mutableListOf<HighlightRange>()
    for (range in ranges) {
        val last = merged.lastOrNull()
        if (last != null && range.start <= last.end) {
            merged[merged.lastIndex] = HighlightRange(last.start, maxOf(last.end, range.end))
        } else {
            merged.add(range)
        }
    }
    return merged
}

/** A short plain-text excerpt around the first matched word, for the results list. */
fun makeSearchSnippet(text: String, tokens: List<String>, maxLength: Int = 170): String {
    if (text.isBlank()) return ""
    // One-to-one replacement keeps character offsets valid for highlighting.
    val flat = text.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
    val normalized = NormalizedText.of(flat)
    var hitNormalized = -1
    for (token in tokens) {
        val clean = normalizePersian(token)
        if (clean.isEmpty()) continue
        val found = normalized.normalized.indexOf(clean)
        if (found >= 0 && (hitNormalized == -1 || found < hitNormalized)) hitNormalized = found
    }
    val hitOriginal = if (hitNormalized >= 0) normalized.originalStart(hitNormalized) else 0
    var start = maxOf(0, hitOriginal - 48)
    if (start > 0) {
        val space = flat.indexOf(' ', start)
        if (space in start until hitOriginal) start = space + 1
    }
    var end = minOf(flat.length, start + maxLength)
    if (end < flat.length) {
        val space = flat.lastIndexOf(' ', end)
        if (space > start + maxLength / 2) end = space
    }
    val core = flat.substring(start, end).trim()
    if (core.isEmpty()) return ""
    return buildString {
        if (start > 0) append("… ")
        append(core)
        if (end < flat.length) append(" …")
    }
}
