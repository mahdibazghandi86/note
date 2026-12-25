package ir.vandad.note.data.search

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import ir.vandad.note.data.vault.CourseColor
import ir.vandad.note.data.vault.VaultNoteEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** A note that matched a search, read back from the local FTS index. */
data class NoteSearchHit(
    val courseId: String,
    val courseName: String,
    val courseColor: CourseColor,
    val noteId: String,
    val title: String,
    val body: String,
    val updatedAt: Long,
)

/** Search over the vault. The FTS index is derived and can be rebuilt at any time. */
interface NoteSearchIndex {
    suspend fun rebuild(notes: List<VaultNoteEntry>)
    suspend fun search(query: String): List<NoteSearchHit>
}

/**
 * Local SQLite FTS5 index stored in the app's private files folder.
 *
 * Markdown files in the vault stay the source of truth. The index stores a
 * normalized copy of each title and body with the unicode61 tokenizer
 * (remove_diacritics 2), so Arabic/Persian letter variants and half-spaces
 * match regardless of how the user typed the query. No network is involved.
 */
class FtsSearchStore(
    private val driver: SQLiteDriver,
    private val dbFile: File,
) : NoteSearchIndex {
    private val mutex = Mutex()

    override suspend fun rebuild(notes: List<VaultNoteEntry>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            withConnection { connection ->
                connection.exec("BEGIN IMMEDIATE")
                try {
                    connection.exec("DELETE FROM notes_meta")
                    connection.exec("DELETE FROM notes_fts")
                    connection.prepare(
                        "INSERT INTO notes_meta (course_id, note_id, course_name, course_color, title, body, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    ).use { meta ->
                        connection.prepare(
                            "INSERT INTO notes_fts (course_id, note_id, title, body) VALUES (?, ?, ?, ?)",
                        ).use { fts ->
                            for (note in notes) {
                                val normalizedTitle = normalizePersian(note.title)
                                val normalizedBody = normalizePersian(note.body)
                                meta.bindText(1, note.courseId)
                                meta.bindText(2, note.noteId)
                                meta.bindText(3, note.courseName)
                                meta.bindText(4, note.courseColor.key)
                                meta.bindText(5, note.title)
                                meta.bindText(6, note.body)
                                meta.bindLong(7, note.updatedAt)
                                meta.step()
                                meta.reset()

                                fts.bindText(1, note.courseId)
                                fts.bindText(2, note.noteId)
                                fts.bindText(3, normalizedTitle)
                                fts.bindText(4, normalizedBody)
                                fts.step()
                                fts.reset()
                            }
                        }
                    }
                    connection.exec("COMMIT")
                } catch (error: Throwable) {
                    runCatching { connection.exec("ROLLBACK") }
                    throw error
                }
            }
        }
    }

    override suspend fun search(query: String): List<NoteSearchHit> = withContext(Dispatchers.IO) {
        val tokens = searchTokens(query)
        if (tokens.isEmpty()) return@withContext emptyList()
        val matchQuery = buildFtsQuery(tokens)
        mutex.withLock {
            withConnection { connection ->
                connection.prepare(
                    """
                    SELECT m.course_id, m.course_name, m.course_color, m.note_id, m.title, m.body, m.updated_at
                    FROM notes_fts
                    JOIN notes_meta m ON m.course_id = notes_fts.course_id AND m.note_id = notes_fts.note_id
                    WHERE notes_fts MATCH ?
                    ORDER BY bm25(notes_fts, 0.0, 0.0, 5.0, 1.0), m.updated_at DESC
                    LIMIT 60
                    """.trimIndent(),
                ).use { statement ->
                    statement.bindText(1, matchQuery)
                    val hits = mutableListOf<NoteSearchHit>()
                    while (statement.step()) {
                        hits.add(
                            NoteSearchHit(
                                courseId = statement.getText(0),
                                courseName = statement.getText(1),
                                courseColor = CourseColor.fromKey(statement.getText(2)),
                                noteId = statement.getText(3),
                                title = statement.getText(4),
                                body = statement.getText(5),
                                updatedAt = statement.getLong(6),
                            ),
                        )
                    }
                    hits
                }
            }
        }
    }

    private fun <T> withConnection(block: (SQLiteConnection) -> T): T {
        dbFile.parentFile?.mkdirs()
        val connection = driver.open(dbFile.absolutePath)
        try {
            ensureSchema(connection)
            return block(connection)
        } finally {
            connection.close()
        }
    }

    private fun ensureSchema(connection: SQLiteConnection) {
        connection.exec(
            "CREATE TABLE IF NOT EXISTS notes_meta (" +
                "course_id TEXT NOT NULL, note_id TEXT NOT NULL, course_name TEXT NOT NULL, " +
                "course_color TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, " +
                "updated_at INTEGER NOT NULL, PRIMARY KEY (course_id, note_id))",
        )
        connection.exec(
            "CREATE VIRTUAL TABLE IF NOT EXISTS notes_fts USING fts5(" +
                "course_id UNINDEXED, note_id UNINDEXED, title, body, " +
                "tokenize = 'unicode61 remove_diacritics 2')",
        )
    }

    private fun SQLiteConnection.exec(sql: String) {
        prepare(sql).use { statement -> statement.step() }
    }

    private inline fun <T> SQLiteStatement.use(block: (SQLiteStatement) -> T): T {
        try {
            return block(this)
        } finally {
            close()
        }
    }
}

/** FTS5 query that requires every word (prefix match) of the user's query. */
fun buildFtsQuery(tokens: List<String>): String =
    tokens.filter { it.isNotBlank() }.joinToString(" AND ") { token ->
        "\"" + token.replace("\"", "\"\"") + "\"*"
    }
