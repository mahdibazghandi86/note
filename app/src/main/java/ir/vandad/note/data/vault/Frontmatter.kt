package ir.vandad.note.data.vault

import java.time.Instant

/** Time stamps kept in the frontmatter of each note markdown file. */
data class NoteMeta(
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Reads and writes the small YAML frontmatter block at the top of a note:
 *
 * ```
 * ---
 * created: 2026-12-25T10:00:00Z
 * updated: 2026-12-25T10:05:00Z
 * ---
 *
 * note body
 * ```
 *
 * Everything else in the file belongs to the body and is never changed by this code.
 */
object Frontmatter {
    private const val DELIMITER = "---"
    private const val CREATED_KEY = "created"
    private const val UPDATED_KEY = "updated"

    /** Returns the parsed metadata (or null when the file has none) and the markdown body. */
    fun split(content: String): Pair<NoteMeta?, String> {
        val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        if (lines.firstOrNull()?.trim() != DELIMITER) return null to normalized

        var endIndex = -1
        for (i in 1 until lines.size) {
            if (lines[i].trim() == DELIMITER) {
                endIndex = i
                break
            }
        }
        if (endIndex < 0) return null to normalized

        var created: Long? = null
        var updated: Long? = null
        for (i in 1 until endIndex) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim().trim('"', '\'')
            when (key) {
                CREATED_KEY -> created = parseTime(value)
                UPDATED_KEY -> updated = parseTime(value)
            }
        }

        val rest = lines.subList(endIndex + 1, lines.size).joinToString("\n")
        val body = if (rest.startsWith("\n")) rest.substring(1) else rest
        val meta = when {
            created != null && updated != null -> NoteMeta(created, updated)
            created != null -> NoteMeta(created, created)
            updated != null -> NoteMeta(updated, updated)
            else -> null
        }
        return meta to body
    }

    /** Builds a note file with the metadata block followed by the body. */
    fun render(meta: NoteMeta, body: String): String {
        val head = buildString {
            append(DELIMITER).append('\n')
            append(CREATED_KEY).append(": ").append(formatTime(meta.createdAt)).append('\n')
            append(UPDATED_KEY).append(": ").append(formatTime(meta.updatedAt)).append('\n')
            append(DELIMITER).append('\n')
        }
        return if (body.isEmpty()) head else "$head\n$body"
    }

    private fun parseTime(value: String): Long? =
        runCatching { Instant.parse(value).toEpochMilli() }.getOrNull() ?: value.toLongOrNull()

    private fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).toString()
}
