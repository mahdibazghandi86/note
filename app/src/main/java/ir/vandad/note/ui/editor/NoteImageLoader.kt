package ir.vandad.note.ui.editor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ir.vandad.note.data.vault.VaultStore
import ir.vandad.note.ui.photo.PhotoProcessor
import java.util.concurrent.ConcurrentHashMap

/** Loads and caches images from one course assets folder for the editor. */
class NoteImageLoader(
    private val vault: VaultStore,
    private val courseId: String,
) {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun load(path: String): ImageBitmap? {
        if (!isLocalAssetImagePath(path)) return null
        cache[path]?.let { return it }
        val bytes = vault.readAsset(courseId, path) ?: return null
        val bitmap = PhotoProcessor.decodeBitmap(bytes, maxDimension = 1600) ?: return null
        val image = bitmap.asImageBitmap()
        cache[path] = image
        return image
    }
}
