package ir.vandad.note.data.vault

/** Colors a course can have. The key is stored in course.json. */
enum class CourseColor(val key: String) {
    BLUE("blue"),
    GREEN("green"),
    AMBER("amber"),
    VIOLET("violet"),
    ROSE("rose"),
    TEAL("teal");

    companion object {
        fun fromKey(key: String?): CourseColor =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: BLUE
    }
}

/** A course folder under vault/courses. [id] is the folder name. */
data class Course(
    val id: String,
    val name: String,
    val color: CourseColor,
    val createdAt: Long,
    val noteCount: Int = 0,
    val lastEditedAt: Long? = null,
)

/** One note in a course. [id] is the markdown file name, for example "فصل ۳.md". */
data class NoteSummary(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val snippet: String = "",
)

/** Full note content read from a markdown file. */
data class Note(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** A note with its course information, used to build the local search index. */
data class VaultNoteEntry(
    val courseId: String,
    val courseName: String,
    val courseColor: CourseColor,
    val noteId: String,
    val title: String,
    val body: String,
    val updatedAt: Long,
)
