package ir.vandad.note.whisper

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Decodes WAV/MP3/M4A/AAC/FLAC/OGG files to 16 kHz mono PCM16 WAV chunks.
 *
 * PCM WAV files are parsed directly (no codec needed). Other formats use the
 * platform MediaExtractor + MediaCodec decoders; no network is involved.
 */
class AndroidAudioDecoder : AudioDecoder {
    override suspend fun decode(
        input: File,
        outputDir: File,
        onProgress: (Float) -> Unit,
    ): List<AudioChunk> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val chunker = Pcm16Chunker(outputDir)
        val handledWav = WavPcmDecoder.decodeIfSupported(input, chunker, onProgress)
        if (!handledWav) {
            decodeWithMediaCodec(input, chunker, onProgress)
        }
        currentCoroutineContext().ensureActive()
        val chunks = chunker.finish()
        if (chunks.isEmpty()) throw IOException("No audio samples decoded")
        onProgress(1f)
        chunks
    }

    private suspend fun decodeWithMediaCodec(
        input: File,
        chunker: Pcm16Chunker,
        onProgress: (Float) -> Unit,
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(input.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    trackIndex = index
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) throw IOException("No audio track")
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("Audio MIME is missing")
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                16_000
            }
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var resampler = LinearResampler(sampleRate)
            var inputDone = false
            var outputDone = false
            var lastProgress = 0f
            val info = MediaCodec.BufferInfo()

            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime,
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = decoder.outputFormat
                        if (outputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        pcmEncoding = if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        resampler = LinearResampler(sampleRate)
                    }

                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    else -> if (outputIndex >= 0) {
                        if (info.size > 0) {
                            val outputBuffer = decoder.getOutputBuffer(outputIndex)
                            if (outputBuffer != null) {
                                outputBuffer.position(info.offset)
                                outputBuffer.limit(info.offset + info.size)
                                val bytes = ByteArray(info.size)
                                outputBuffer.get(bytes)
                                val mono = decodePcmToMono(bytes, channels, pcmEncoding)
                                chunker.feed(floatsToPcm16(resampler.process(mono)))
                            }
                        }
                        decoder.releaseOutputBuffer(outputIndex, false)
                        if (durationUs > 0L && info.presentationTimeUs > 0L) {
                            val progress = (info.presentationTimeUs.toFloat() / durationUs.toFloat())
                                .coerceIn(0f, 1f)
                            if (progress > lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            chunker.feed(floatsToPcm16(resampler.finish()))
        } finally {
            codec?.let { decoder ->
                runCatching { decoder.stop() }
                runCatching { decoder.release() }
            }
            runCatching { extractor.release() }
        }
    }

    private fun decodePcmToMono(bytes: ByteArray, channels: Int, encoding: Int): FloatArray {
        val channelCount = channels.coerceAtLeast(1)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val frameBytes = 4 * channelCount
                val frames = bytes.size / frameBytes
                FloatArray(frames) { frame ->
                    var sum = 0f
                    var offset = frame * frameBytes
                    repeat(channelCount) {
                        sum += Float.fromBits(readIntLe(bytes, offset))
                        offset += 4
                    }
                    sum / channelCount
                }
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                val frames = bytes.size / channelCount
                FloatArray(frames) { frame ->
                    var sum = 0f
                    var offset = frame * channelCount
                    repeat(channelCount) {
                        sum += (((bytes[offset].toInt() and 0xFF) - 128) / 128f)
                        offset += 1
                    }
                    sum / channelCount
                }
            }

            else -> {
                val frameBytes = 2 * channelCount
                val frames = bytes.size / frameBytes
                FloatArray(frames) { frame ->
                    var sum = 0f
                    var offset = frame * frameBytes
                    repeat(channelCount) {
                        val sample = ((bytes[offset].toInt() and 0xFF) or
                            (bytes[offset + 1].toInt() shl 8)).toShort().toInt()
                        sum += sample / 32768f
                        offset += 2
                    }
                    sum / channelCount
                }
            }
        }
    }

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            (bytes[offset + 3].toInt() shl 24)

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
    }
}

/**
 * Pure Kotlin PCM WAV reader for uncompressed 8/16/24/32-bit PCM and 32-bit
 * float WAV files. Returns false for other files so the caller can try the
 * platform decoder.
 */
object WavPcmDecoder {
    fun decodeIfSupported(
        file: File,
        chunker: Pcm16Chunker,
        onProgress: (Float) -> Unit,
    ): Boolean {
        if (file.length() < 44L) return false
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                return false
            }
            var audioFormat = -1
            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var dataOffset = -1L
            var dataSize = 0L
            var position = 12L
            val fileLength = raf.length()
            while (position + 8L <= fileLength) {
                raf.seek(position)
                val idBytes = ByteArray(4)
                raf.readFully(idBytes)
                val chunkSize = raf.readUInt32Le()
                val chunkData = position + 8L
                when (String(idBytes, Charsets.US_ASCII)) {
                    "fmt " -> {
                        val fmtSize = minOf(chunkSize, 40L).toInt()
                        if (fmtSize < 16) return false
                        val fmt = ByteArray(fmtSize)
                        raf.readFully(fmt)
                        audioFormat = readShortLe(fmt, 0)
                        channels = readShortLe(fmt, 2)
                        sampleRate = readIntLe(fmt, 4)
                        bitsPerSample = readShortLe(fmt, 14)
                    }

                    "data" -> {
                        dataOffset = chunkData
                        dataSize = minOf(chunkSize, (fileLength - chunkData).coerceAtLeast(0L))
                    }
                }
                if (audioFormat > 0 && dataOffset >= 0L) break
                val next = chunkData + chunkSize + (chunkSize and 1L)
                if (next <= position) break
                position = next
            }

            val pcm = audioFormat == 1 && bitsPerSample in setOf(8, 16, 24, 32)
            val float = audioFormat == 3 && bitsPerSample == 32
            if ((!pcm && !float) || channels !in 1..8 || sampleRate !in 8_000..192_000) return false
            if (dataOffset < 0L || dataSize <= 0L) return false

            val bytesPerSample = bitsPerSample / 8
            val frameBytes = bytesPerSample * channels
            if (frameBytes <= 0) return false
            val resampler = LinearResampler(sampleRate)
            raf.seek(dataOffset)
            val buffer = ByteArray(frameBytes * 4096)
            var remaining = dataSize
            var processed = 0L
            while (remaining >= frameBytes) {
                val toRead = (minOf(remaining, buffer.size.toLong()) / frameBytes * frameBytes).toInt()
                if (toRead <= 0) break
                raf.readFully(buffer, 0, toRead)
                val frames = toRead / frameBytes
                val mono = FloatArray(frames)
                var offset = 0
                for (frame in 0 until frames) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += readWavSample(buffer, offset, bitsPerSample, float)
                        offset += bytesPerSample
                    }
                    mono[frame] = sum / channels
                }
                chunker.feed(floatsToPcm16(resampler.process(mono)))
                processed += toRead
                remaining -= toRead
                onProgress((processed.toFloat() / dataSize.toFloat()).coerceIn(0f, 1f))
            }
            chunker.feed(floatsToPcm16(resampler.finish()))
            onProgress(1f)
            return true
        }
    }

    private fun readWavSample(buffer: ByteArray, offset: Int, bits: Int, float: Boolean): Float = when {
        float -> Float.fromBits(readIntLe(buffer, offset))
        bits == 8 -> ((buffer[offset].toInt() and 0xFF) - 128) / 128f
        bits == 16 -> readShortLe(buffer, offset) / 32768f
        bits == 24 -> {
            val value = (buffer[offset].toInt() and 0xFF) or
                ((buffer[offset + 1].toInt() and 0xFF) shl 8) or
                (buffer[offset + 2].toInt() shl 16)
            value / 8388608f
        }

        else -> readIntLe(buffer, offset) / 2147483648f
    }

    private fun readShortLe(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) or (bytes[offset + 1].toInt() shl 8)).toShort().toInt()

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            (bytes[offset + 3].toInt() shl 24)

    private fun RandomAccessFile.readUInt32Le(): Long {
        val bytes = ByteArray(4)
        readFully(bytes)
        return (bytes[0].toLong() and 0xFF) or
            ((bytes[1].toLong() and 0xFF) shl 8) or
            ((bytes[2].toLong() and 0xFF) shl 16) or
            ((bytes[3].toLong() and 0xFF) shl 24)
    }
}
