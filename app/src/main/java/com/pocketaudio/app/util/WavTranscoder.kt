package com.pocketaudio.app.util

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.roundToInt

object WavTranscoder {

    const val TARGET_SAMPLE_RATE = 44100
    const val TARGET_CHANNELS = 1
    const val TARGET_BITS_PER_SAMPLE = 16
    const val WAV_HEADER_SIZE = 44
    const val MAX_AUDIO_BYTES = 200L * 1024L * 1024L // 200 MB firmware limit

    /**
     * Builds a standard 44-byte RIFF/WAVE header for 16-bit signed PCM little-endian audio.
     * Matches `ke(e)` in `index.html`.
     */
    fun buildWavHeader(
        pcmDataBytes: Long,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        channels: Int = TARGET_CHANNELS,
        bitsPerSample: Int = TARGET_BITS_PER_SAMPLE
    ): ByteArray {
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRate * blockAlign
        val dataSize32 = pcmDataBytes.coerceIn(0L, 0xFFFFFFFFL).toInt()
        val riffChunkSize = (36L + pcmDataBytes).coerceIn(36L, 0xFFFFFFFFL).toInt()

        val buffer = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        // "RIFF"
        buffer.put('R'.code.toByte())
        buffer.put('I'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.putInt(riffChunkSize)
        // "WAVE"
        buffer.put('W'.code.toByte())
        buffer.put('A'.code.toByte())
        buffer.put('V'.code.toByte())
        buffer.put('E'.code.toByte())
        // "fmt "
        buffer.put('f'.code.toByte())
        buffer.put('m'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put(' '.code.toByte())
        buffer.putInt(16) // PCM fmt chunk size
        buffer.putShort(1) // AudioFormat = 1 (PCM)
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign.toShort())
        buffer.putShort(bitsPerSample.toShort())
        // "data"
        buffer.put('d'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.putInt(dataSize32)

        return buffer.array()
    }

    const val DEFAULT_GAIN = 0.5f

    /**
     * Stateful streaming resampler & channel-to-mono mixer so decoded PCM buffers
     * can be processed chunk-by-chunk without loading the whole track into memory.
     *
     * Processing order:
     * 1. Mix down interleaved channels to mono
     * 2. Resample to 44100 Hz
     * 3. Multiply by [gain]
     * 4. Clamp to [-1.0, 1.0]
     * 5. Convert to little-endian Int16
     */
    class StreamingMonoResampler(
        private val inputSampleRate: Int,
        private val inputChannels: Int,
        private val gain: Float = DEFAULT_GAIN
    ) {
        private val ratio: Double = inputSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        private var srcPos: Double = 0.0
        private var hasPrevSample: Boolean = false
        private var prevSample: Float = 0f

        /**
         * Accepts interleaved 16-bit signed PCM frames (`shortCount` shorts total, where
         * `frames = shortCount / inputChannels`), mixes channels to mono by averaging,
         * linearly interpolates to 44,100 Hz, multiplies by [gain], clamps to [-1.0, 1.0],
         * and returns little-endian 16-bit PCM bytes.
         */
        fun processChunk(interleavedPcm: ShortArray, shortCount: Int): ByteArray {
            val channels = inputChannels.coerceAtLeast(1)
            val frameCount = shortCount / channels
            if (frameCount <= 0) return ByteArray(0)

            // 1. Mix interleaved channels to mono float samples [-1.0, 1.0]
            val mono = FloatArray(frameCount)
            if (channels == 1) {
                for (i in 0 until frameCount) {
                    mono[i] = interleavedPcm[i] / 32768f
                }
            } else {
                val invCh = 1f / channels.toFloat()
                for (i in 0 until frameCount) {
                    var sum = 0f
                    val base = i * channels
                    for (c in 0 until channels) {
                        sum += interleavedPcm[base + c] / 32768f
                    }
                    mono[i] = sum * invCh
                }
            }

            // 2. Resample to 44100 Hz, 3. Multiply by gain, 4. Clamp to [-1.0, 1.0], 5. Convert to LE Int16
            if (inputSampleRate == TARGET_SAMPLE_RATE) {
                val out = ByteArray(frameCount * 2)
                for (i in 0 until frameCount) {
                    val gained = mono[i] * gain
                    val s = clampToPcm16(gained)
                    out[i * 2] = (s and 0xFF).toByte()
                    out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                prevSample = mono[frameCount - 1]
                hasPrevSample = true
                return out
            }

            val estimatedOutFrames = ((frameCount / ratio).toInt() + 4).coerceAtLeast(4)
            var outBytes = ByteArray(estimatedOutFrames * 2)
            var outByteCount = 0

            fun appendShortLe(s: Int) {
                if (outByteCount + 2 > outBytes.size) {
                    outBytes = outBytes.copyOf(outBytes.size * 2)
                }
                outBytes[outByteCount++] = (s and 0xFF).toByte()
                outBytes[outByteCount++] = ((s shr 8) and 0xFF).toByte()
            }

            if (!hasPrevSample) {
                prevSample = mono[0]
                hasPrevSample = true
            }

            // srcPos is relative to the current chunk start (where index -1 is prevSample)
            while (srcPos < frameCount - 1) {
                val idx0 = floor(srcPos).toInt()
                val frac = (srcPos - idx0).toFloat()
                val s0 = if (idx0 < 0) prevSample else mono[idx0]
                val s1 = mono[(idx0 + 1).coerceIn(0, frameCount - 1)]
                val resampled = s0 + (s1 - s0) * frac
                val gained = resampled * gain
                appendShortLe(clampToPcm16(gained))
                srcPos += ratio
            }

            srcPos -= frameCount.toDouble()
            prevSample = mono[frameCount - 1]

            return if (outByteCount == outBytes.size) outBytes else outBytes.copyOf(outByteCount)
        }

        private fun clampToPcm16(v: Float): Int {
            val clamped = v.coerceIn(-1f, 1f)
            return (clamped * 32768f).roundToInt().coerceIn(-32768, 32767)
        }
    }

    /**
     * Pure helper for converting an interleaved 16-bit PCM array into 44.1 kHz 16-bit mono
     * little-endian PCM bytes with [gain] applied.
     */
    fun convertPcmToMono44kLe(
        interleavedPcm: ShortArray,
        inputSampleRate: Int = TARGET_SAMPLE_RATE,
        inputChannels: Int = 1,
        gain: Float = DEFAULT_GAIN
    ): ByteArray {
        val resampler = StreamingMonoResampler(
            inputSampleRate = inputSampleRate,
            inputChannels = inputChannels,
            gain = gain
        )
        return resampler.processChunk(interleavedPcm, interleavedPcm.size)
    }

    /**
     * Streams and decodes any Android-supported audio file (MP3, WAV, FLAC, M4A/AAC, OGG)
     * from [sourceUri] into a temporary 44.1 kHz, 16-bit, Mono WAV file in [outputWavFile]
     * without loading the entire audio into RAM.
     */
    fun transcodeToMono44kWav(
        context: Context,
        sourceUri: Uri,
        outputWavFile: File,
        gain: Float = DEFAULT_GAIN,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit
    ): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
            } ?: throw IllegalArgumentException("Unable to open audio file")

            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            var mimeType = ""

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = format
                    mimeType = mime
                    break
                }
            }

            if (audioTrackIndex < 0 || trackFormat == null) {
                throw IllegalArgumentException("No supported audio stream found in file")
            }

            extractor.selectTrack(audioTrackIndex)
            val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                0L
            }

            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE
            }
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
            var pcmEncoding = if (trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            codec = MediaCodec.createDecoderByType(mimeType)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val effectiveGain = gain.coerceIn(0.1f, 1.5f)
            var resampler = StreamingMonoResampler(sampleRate, channelCount, effectiveGain)
            var totalPcmBytesWritten = 0L

            FileOutputStream(outputWavFile).use { fos ->
                BufferedOutputStream(fos, 64 * 1024).use { bos ->
                    // Reserve 44 bytes for the WAV header at start of file
                    bos.write(ByteArray(WAV_HEADER_SIZE))

                    val bufferInfo = MediaCodec.BufferInfo()
                    var inputEOS = false
                    var outputEOS = false
                    var lastReportedPercent = 0
                    var shortScratch = ShortArray(8192)

                    while (!outputEOS) {
                        if (isCancelled()) {
                            throw InterruptedException("Conversion cancelled")
                        }

                        if (!inputEOS) {
                            val inBufIndex = codec.dequeueInputBuffer(10_000L)
                            if (inBufIndex >= 0) {
                                val inBuf = codec.getInputBuffer(inBufIndex)
                                if (inBuf != null) {
                                    val sampleSize = extractor.readSampleData(inBuf, 0)
                                    if (sampleSize < 0) {
                                        codec.queueInputBuffer(
                                            inBufIndex,
                                            0,
                                            0,
                                            0L,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        inputEOS = true
                                    } else {
                                        val presentationTimeUs = extractor.sampleTime
                                        codec.queueInputBuffer(
                                            inBufIndex,
                                            0,
                                            sampleSize,
                                            presentationTimeUs,
                                            0
                                        )
                                        extractor.advance()

                                        if (durationUs > 0 && presentationTimeUs > 0) {
                                            val pct = ((presentationTimeUs * 100L) / durationUs)
                                                .toInt()
                                                .coerceIn(0, 99)
                                            if (pct > lastReportedPercent) {
                                                lastReportedPercent = pct
                                                onProgress(pct)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val outBufIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        when {
                            outBufIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val newFormat = codec.outputFormat
                                if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channelCount = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                }
                                if (newFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    pcmEncoding = newFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                }
                                resampler = StreamingMonoResampler(sampleRate, channelCount, effectiveGain)
                            }

                            outBufIndex >= 0 -> {
                                val outBuf = codec.getOutputBuffer(outBufIndex)
                                if (outBuf != null && bufferInfo.size > 0) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    outBuf.order(ByteOrder.LITTLE_ENDIAN)

                                    val shortCount = extractPcm16Shorts(outBuf, pcmEncoding) { needed ->
                                        if (shortScratch.size < needed) {
                                            shortScratch = ShortArray(needed)
                                        }
                                        shortScratch
                                    }

                                    if (shortCount > 0) {
                                        val wavChunk = resampler.processChunk(shortScratch, shortCount)
                                        if (wavChunk.isNotEmpty()) {
                                            bos.write(wavChunk)
                                            totalPcmBytesWritten += wavChunk.size
                                            if (totalPcmBytesWritten + WAV_HEADER_SIZE > MAX_AUDIO_BYTES) {
                                                throw IllegalStateException("Converted WAV exceeds 200 MB firmware limit")
                                            }
                                        }
                                    }
                                }

                                codec.releaseOutputBuffer(outBufIndex, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputEOS = true
                                }
                            }
                        }
                    }
                    bos.flush()
                }
            }

            if (totalPcmBytesWritten <= 0L) {
                throw IllegalStateException("Audio file produced empty PCM stream")
            }

            // Patch the 44-byte RIFF/WAVE header at offset 0
            val header = buildWavHeader(
                pcmDataBytes = totalPcmBytesWritten,
                sampleRate = TARGET_SAMPLE_RATE,
                channels = TARGET_CHANNELS,
                bitsPerSample = TARGET_BITS_PER_SAMPLE
            )
            RandomAccessFile(outputWavFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(header)
            }

            onProgress(100)
            return totalPcmBytesWritten + WAV_HEADER_SIZE
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private inline fun extractPcm16Shorts(
        buffer: ByteBuffer,
        pcmEncoding: Int,
        getScratch: (Int) -> ShortArray
    ): Int {
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floatBuf = buffer.asFloatBuffer()
                val count = floatBuf.remaining()
                val out = getScratch(count)
                for (i in 0 until count) {
                    val v = floatBuf.get().coerceIn(-1f, 1f)
                    out[i] = (v * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                }
                count
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                val count = buffer.remaining()
                val out = getScratch(count)
                for (i in 0 until count) {
                    val u8 = buffer.get().toInt() and 0xFF
                    out[i] = ((u8 - 128) shl 8).toShort()
                }
                count
            }

            else -> {
                val shortBuf = buffer.asShortBuffer()
                val count = shortBuf.remaining()
                val out = getScratch(count)
                shortBuf.get(out, 0, count)
                count
            }
        }
    }
}
