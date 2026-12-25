package ir.vandad.note.whisper

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor

/** One 16 kHz mono PCM16 WAV chunk ready for whisper.cpp. */
data class AudioChunk(
    val file: File,
    val sampleCount: Int,
    val durationMs: Long,
)

/** Decodes an audio file into 16 kHz mono PCM16 WAV chunks. */
interface AudioDecoder {
    suspend fun decode(input: File, outputDir: File, onProgress: (Float) -> Unit): List<AudioChunk>
}

/** Writes a standard 44-byte RIFF/WAVE PCM16 mono file. */
fun writePcm16Wav(file: File, samples: ShortArray, count: Int = samples.size, sampleRate: Int = 16_000) {
    file.parentFile?.mkdirs()
    val dataSize = count * 2
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(36 + dataSize)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16)
    header.putShort(1) // PCM
    header.putShort(1) // mono
    header.putInt(sampleRate)
    header.putInt(sampleRate * 2)
    header.putShort(2)
    header.putShort(16)
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(dataSize)

    FileOutputStream(file).use { out ->
        out.write(header.array())
        val data = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
        var index = 0
        while (index < count) {
            data.clear()
            val take = minOf(count - index, 4096)
            for (i in 0 until take) data.putShort(samples[index + i])
            out.write(data.array(), 0, take * 2)
            index += take
        }
    }
}

/**
 * Splits a continuous 16 kHz mono sample stream into overlapping-context chunks
 * of roughly 15-24 seconds, preferring a quiet 20 ms window as the cut point.
 * Short files stay in one chunk. Chunk files are written as PCM16 WAV.
 */
class Pcm16Chunker(
    private val outputDir: File,
    private val sampleRate: Int = 16_000,
    private val targetMs: Int = 20_000,
    private val minCutMs: Int = 15_000,
    private val maxCutMs: Int = 24_000,
) {
    private val targetSamples = sampleRate * targetMs / 1000
    private val minCutSamples = sampleRate * minCutMs / 1000
    private val maxCutSamples = sampleRate * maxCutMs / 1000
    private val quietWindow = sampleRate * 20 / 1000
    private var buffer = ShortArray(maxOf(targetSamples, sampleRate))
    private var size = 0
    private var chunkIndex = 0
    private val chunks = mutableListOf<AudioChunk>()

    fun feed(samples: ShortArray, offset: Int = 0, length: Int = samples.size) {
        var position = offset
        val end = offset + length
        while (position < end) {
            ensureCapacity((end - position).coerceAtMost(4096))
            val take = minOf(end - position, buffer.size - size)
            if (take <= 0) break
            System.arraycopy(samples, position, buffer, size, take)
            size += take
            position += take
            if (size >= targetSamples) cutChunk()
        }
    }

    fun finish(): List<AudioChunk> {
        if (size > 0) {
            emitChunk(size)
            size = 0
        }
        return chunks.toList()
    }

    private fun ensureCapacity(extra: Int) {
        if (size + extra <= buffer.size) return
        var newSize = buffer.size * 2
        while (newSize < size + extra) newSize *= 2
        buffer = buffer.copyOf(newSize)
    }

    private fun cutChunk() {
        val maxEnd = minOf(size, maxCutSamples)
        val minStart = minOf(minCutSamples, maxEnd)
        val cut = findQuietCut(minStart, maxEnd)
        emitChunk(cut)
        val remaining = size - cut
        if (remaining > 0) System.arraycopy(buffer, cut, buffer, 0, remaining)
        size = remaining
    }

    private fun findQuietCut(minStart: Int, maxEnd: Int): Int {
        if (maxEnd - minStart <= quietWindow) return maxEnd
        var bestStart = minStart
        var bestEnergy = Long.MAX_VALUE
        var start = minStart
        while (start + quietWindow <= maxEnd) {
            var energy = 0L
            for (i in start until start + quietWindow) {
                energy += abs(buffer[i].toInt())
            }
            if (energy < bestEnergy) {
                bestEnergy = energy
                bestStart = start
            }
            start += quietWindow
        }
        return (bestStart + quietWindow / 2).coerceIn(minStart, maxEnd)
    }

    private fun emitChunk(count: Int) {
        if (count <= 0) return
        chunkIndex += 1
        val file = File(outputDir, "chunk-%04d.wav".format(chunkIndex))
        writePcm16Wav(file, buffer, count, sampleRate)
        chunks += AudioChunk(
            file = file,
            sampleCount = count,
            durationMs = count * 1000L / sampleRate,
        )
    }
}

/**
 * Streaming linear-interpolation resampler to 16 kHz. Keeps only a few samples
 * between decoder buffers, so long files do not need to fit in memory.
 */
class LinearResampler(
    private val sourceRate: Int,
    private val targetRate: Int = 16_000,
) {
    private val passthrough = sourceRate == targetRate
    private val step = sourceRate.toDouble() / targetRate.toDouble()
    private var pending = FloatArray(0)
    private var position = 0.0

    fun process(input: FloatArray): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        if (passthrough) return input.copyOf()
        val combined = FloatArray(pending.size + input.size)
        System.arraycopy(pending, 0, combined, 0, pending.size)
        System.arraycopy(input, 0, combined, pending.size, input.size)

        var out = FloatArray((((combined.size - position) / step).toInt().coerceAtLeast(0)) + 4)
        var count = 0
        while (true) {
            val index = floor(position).toInt()
            if (index + 1 >= combined.size) break
            val fraction = (position - index).toFloat()
            val first = combined[index]
            val second = combined[index + 1]
            out[count++] = first + (second - first) * fraction
            position += step
        }
        val keepFrom = floor(position).toInt().coerceAtMost(combined.size)
        pending = if (keepFrom < combined.size) {
            combined.copyOfRange(keepFrom, combined.size)
        } else {
            FloatArray(0)
        }
        position -= keepFrom
        return out.copyOf(count)
    }

    fun finish(): FloatArray {
        if (passthrough || pending.isEmpty()) return FloatArray(0)
        var out = FloatArray((((pending.size - position) / step).toInt().coerceAtLeast(0)) + 4)
        var count = 0
        while (position <= (pending.size - 1).toDouble()) {
            val index = floor(position).toInt().coerceIn(0, pending.size - 1)
            val fraction = (position - index).toFloat()
            val first = pending[index]
            val second = if (index + 1 < pending.size) pending[index + 1] else first
            out[count++] = first + (second - first) * fraction
            position += step
        }
        pending = FloatArray(0)
        return out.copyOf(count)
    }
}

internal fun floatsToPcm16(samples: FloatArray): ShortArray = ShortArray(samples.size) { index ->
    val clamped = samples[index].coerceIn(-1f, 1f)
    (clamped * 32767f).toInt().coerceIn(-32768, 32767).toShort()
}
