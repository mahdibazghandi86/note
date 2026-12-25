package ir.vandad.note.ui.voice

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/** Minimal player contract used by the voice block, so tests can use a fake. */
interface VoicePlayback {
    val isPlaying: Boolean
    val positionMs: Long
    val durationMs: Long
    val isEnded: Boolean

    fun setSource(file: File)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun release()
}

fun interface VoicePlaybackFactory {
    fun create(): VoicePlayback
}

/** Local Media3 ExoPlayer wrapper. Plays only local files from the course assets folder. */
class Media3VoicePlayback(context: Context) : VoicePlayback {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null
    private var ended = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) ended = true
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) ended = false
        }
    }

    private fun ensurePlayer(): ExoPlayer =
        player ?: ExoPlayer.Builder(appContext).build().also {
            it.addListener(listener)
            player = it
        }

    override val isPlaying: Boolean
        get() = player?.isPlaying == true

    override val positionMs: Long
        get() = player?.currentPosition?.coerceAtLeast(0L) ?: 0L

    override val durationMs: Long
        get() = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    override val isEnded: Boolean
        get() = ended

    @OptIn(UnstableApi::class)
    override fun setSource(file: File) {
        val p = ensurePlayer()
        ended = false
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        p.prepare()
        p.playWhenReady = false
    }

    override fun play() {
        val p = player ?: return
        if (ended) {
            p.seekTo(0L)
            ended = false
        }
        p.play()
    }

    override fun pause() {
        player?.pause()
    }

    override fun seekTo(positionMs: Long) {
        val p = player ?: return
        val target = positionMs.coerceAtLeast(0L)
        p.seekTo(target)
        if (target < durationMs) ended = false
    }

    override fun release() {
        player?.release()
        player = null
        ended = false
    }
}
