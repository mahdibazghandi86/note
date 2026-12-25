package ir.vandad.note.ui.editor

/** One text match inside a note, as offsets in the note body. */
data class NoteTextMatch(val start: Int, val end: Int)

/**
 * Finds every non-overlapping literal match of [query] in [text].
 * Matching ignores letter case; an empty or blank query has no matches.
 */
fun findNoteMatches(text: String, query: String): List<NoteTextMatch> {
    if (query.isBlank() || text.isEmpty()) return emptyList()
    val matches = mutableListOf<NoteTextMatch>()
    var from = 0
    while (from <= text.length - query.length) {
        val found = text.indexOf(query, startIndex = from, ignoreCase = true)
        if (found == -1) break
        matches.add(NoteTextMatch(found, found + query.length))
        from = found + maxOf(1, query.length)
    }
    return matches
}
