package ir.vandad.note.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class AudioChunkingTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun constantSamples(seconds: Int, value: Short = 1200, rate: Int = 16_000): ShortArray =
        ShortArray(seconds * rate) { value }

    private fun readWavHeader(file: File): Triple<Int, Int, Int> {
        val bytes = file.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        assertEquals("RIFF", riff)
        assertEquals("WAVE", wave)
        val riffSize = buffer.getInt(4)
        assertEquals(bytes.size - 8, riffSize)
        val format = buffer.getShort(20).toInt()
        val channels = buffer.getShort(22).toInt()
        val sampleRate = buffer.getInt(24)
        val bits = buffer.getShort(34).toInt()
        val dataSize = buffer.getInt(40)
        assertEquals(1, format)
        assertEquals(1, channels)
        assertEquals(16, bits)
        assertEquals(bytes.size - 44, dataSize)
        return Triple(sampleRate, channels, bits)
    }

    @Test
    fun shortAudioStaysInOneValidWavChunk() {
        val dir = temp.newFolder("short")
        val chunker = Pcm16Chunker(dir)
        chunker.feed(constantSamples(seconds = 1))
        val chunks = chunker.finish()

        assertEquals(1, chunks.size)
        assertEquals(16_000, chunks[0].sampleCount)
        assertEquals(1000L, chunks[0].durationMs)
        assertTrue(chunks[0].file.exists())
        assertEquals(44 + 16_000 * 2, chunks[0].file.length().toInt())
        assertEquals(Triple(16_000, 1, 16), readWavHeader(chunks[0].file))
    }

    @Test
    fun longAudioSplitsBetween15And24SecondsAndKeepsEverySample() {
        val dir = temp.newFolder("long")
        val chunker = Pcm16Chunker(dir)
        val totalSeconds = 50
        // Constant low-level signal: every 20 ms window is a valid quiet cut.
        chunker.feed(constantSamples(seconds = totalSeconds))
        val chunks = chunker.finish()

        assertTrue("Expected several chunks, got ${chunks.size}", chunks.size >= 3)
        assertEquals(totalSeconds * 16_000, chunks.sumOf { it.sampleCount })
        var totalFileBytes = 0L
        chunks.forEach { chunk ->
            assertTrue("chunk too short: ${chunk.durationMs}ms", chunk.durationMs in 15_000L..24_000L)
            assertEquals(44 + chunk.sampleCount * 2, chunk.file.length().toInt())
            assertEquals(Triple(16_000, 1, 16), readWavHeader(chunk.file))
            totalFileBytes += chunk.file.length()
        }
        assertEquals(totalFileBytes, dir.listFiles()!!.sumOf { it.length() })
    }

    @Test
    fun streamingFeedsInSmallPiecesKeepTheSameTotalAndCutOnQuietWindow() {
        val dir = temp.newFolder("stream")
        val chunker = Pcm16Chunker(dir)
        val rate = 16_000
        val seconds = 32
        val loud = ShortArray(seconds * rate) { index ->
            // Loud first 17.5 seconds, then near silence for the rest.
            if (index < (17.5 * rate).toInt()) 20_000.toShort() else 5.toShort()
        }
        var offset = 0
        while (offset < loud.size) {
            val length = minOf(1111, loud.size - offset)
            chunker.feed(loud, offset, length)
            offset += length
        }
        val chunks = chunker.finish()

        assertEquals(seconds * rate, chunks.sumOf { it.sampleCount })
        assertEquals(2, chunks.size)
        assertTrue(chunks[0].durationMs in 17_500L..18_000L)
        // The last 20 ms cut window falls inside the quiet area, not in the loud speech part.
        val samples = readWavSamples(chunks[0].file)
        val quietTail = samples.takeLast(160)
        assertTrue(quietTail.all { kotlin.math.abs(it.toInt()) <= 10 })
        assertTrue(samples.dropLast(400).any { kotlin.math.abs(it.toInt()) > 1000 })
    }

    @Test
    fun wavDecoderResamplesStereo44kPcm16To16kMono() {
        val dir = temp.newFolder("wav")
        val input = File(temp.root, "stereo-44k.wav")
        writeTestWav(input, sampleRate = 44_100, channels = 2, bits = 16, seconds = 1.0) { frame ->
            val value = (sin(2.0 * PI * 440.0 * frame / 44_100.0) * 12_000).roundToInt()
            intArrayOf(value, value)
        }
        val chunker = Pcm16Chunker(dir)
        val progress = mutableListOf<Float>()
        val handled = WavPcmDecoder.decodeIfSupported(input, chunker, { progress += it })
        val chunks = chunker.finish()

        assertTrue(handled)
        assertEquals(1, chunks.size)
        assertTrue("samples=${chunks[0].sampleCount}", chunks[0].sampleCount in 15_990..16_010)
        assertTrue(progress.last() == 1f)
        assertEquals(Triple(16_000, 1, 16), readWavHeader(chunks[0].file))
    }

    @Test
    fun wavDecoderSupportsFloat32AndRejectsNonWav() {
        val dir = temp.newFolder("wav-float")
        val input = File(temp.root, "mono-float.wav")
        writeFloatWav(input, sampleRate = 16_000, channels = 1, seconds = 0.25)
        val chunker = Pcm16Chunker(dir)
        assertTrue(WavPcmDecoder.decodeIfSupported(input, chunker, {}))
        assertEquals(4000, chunker.finish().single().sampleCount)

        val notWav = File(temp.root, "notes.mp3")
        notWav.writeText("not a wav file at all, just some bytes that are longer than 44 bytes")
        val other = Pcm16Chunker(temp.newFolder("other"))
        assertFalse(WavPcmDecoder.decodeIfSupported(notWav, other, {}))
        assertTrue(other.finish().isEmpty())
    }

    @Test
    fun resamplerPreservesOutputAcrossArbitraryBufferBoundaries() {
        val source = FloatArray(44_100) { index ->
            (sin(2.0 * PI * 220.0 * index / 44_100.0) * 0.8).toFloat()
        }
        val oneShot = LinearResampler(44_100)
        val full = oneShot.process(source) + oneShot.finish()

        val streamed = LinearResampler(44_100)
        val pieces = mutableListOf<Float>()
        var offset = 0
        val sizes = intArrayOf(1, 7, 1024, 3, 4096, 13)
        var sizeIndex = 0
        while (offset < source.size) {
            val take = minOf(sizes[sizeIndex % sizes.size], source.size - offset)
            pieces += streamed.process(source.copyOfRange(offset, offset + take)).toList()
            offset += take
            sizeIndex += 1
        }
        pieces += streamed.finish().toList()

        assertTrue(full.isNotEmpty())
        assertTrue(full.size in 15_990..16_010)
        assertEquals(full.size, pieces.size)
        for (i in full.indices) {
            assertEquals("sample $i differs", full[i], pieces[i], 0.00001f)
        }
    }

    @Test
    fun resamplerPassesThrough16kWithoutDelay() {
        val resampler = LinearResampler(16_000)
        val input = floatArrayOf(0.1f, -0.2f, 0.3f)
        val output = resampler.process(input)
        assertTrue(input.contentEquals(output))
        assertEquals(0, resampler.finish().size)
    }

    private fun readWavSamples(file: File): ShortArray {
        val bytes = file.readBytes()
        val count = (bytes.size - 44) / 2
        val buffer = ByteBuffer.wrap(bytes, 44, count * 2).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(count) { buffer.short }
    }

    private fun writeTestWav(
        file: File,
        sampleRate: Int,
        channels: Int,
        bits: Int,
        seconds: Double,
        frameValues: (Int) -> IntArray,
    ) {
        val frames = (sampleRate * seconds).roundToInt()
        val bytesPerSample = bits / 8
        val data = ByteBuffer.allocate(frames * channels * bytesPerSample).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until frames) {
            val values = frameValues(frame)
            for (channel in 0 until channels) {
                when (bits) {
                    16 -> data.putShort(values[channel].toShort())
                    8 -> data.put((values[channel] / 256 + 128).toByte())
                    else -> error("unsupported")
                }
            }
        }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + data.capacity())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * bytesPerSample)
        header.putShort((channels * bytesPerSample).toShort())
        header.putShort(bits.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(data.capacity())
        file.writeBytes(header.array() + data.array())
    }

    private fun writeFloatWav(file: File, sampleRate: Int, channels: Int, seconds: Double) {
        val frames = (sampleRate * seconds).roundToInt()
        val data = ByteBuffer.allocate(frames * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until frames) {
            repeat(channels) { data.putFloat(0.25f) }
        }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + data.capacity())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(3)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * 4)
        header.putShort((channels * 4).toShort())
        header.putShort(32)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(data.capacity())
        file.writeBytes(header.array() + data.array())
    }
}
