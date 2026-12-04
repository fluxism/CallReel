/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.transcription

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

/**
 * Decodes any Android-supported audio or video recording URI (Opus, AAC, AMR-WB, MP4, etc.)
 * into 16 kHz mono float PCM suitable for sherpa-onnx / NVIDIA Parakeet TDT 0.6B v2.
 */
object AudioPcmDecoder {
    const val TARGET_SAMPLE_RATE = 16_000
    const val PREFERRED_CHUNK_SECONDS = 25
    const val MIN_PAUSE_SPLIT_SECONDS = 18

    data class AudioChunk(
        val startMs: Long,
        val endMs: Long,
        val samples: FloatArray
    )

    /**
     * Decodes the first audio track of [uri] into 16 kHz mono normalized float samples in [-1, 1].
     */
    fun decodeTo16kMono(context: Context, uri: Uri): FloatArray {
        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Could not open recording file.")

        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(pfd.fileDescriptor)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                throw IllegalStateException("No audio track found in recording.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Missing audio MIME type.")
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val outputChunks = ArrayList<FloatArray>()
            var totalSamples = 0
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val mono = extractMonoFloat(outBuf.slice(), srcChannels, pcmEncoding)
                            val resampled = resampleLinear(mono, srcSampleRate, TARGET_SAMPLE_RATE)
                            if (resampled.isNotEmpty()) {
                                outputChunks.add(resampled)
                                totalSamples += resampled.size
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                }
            }

            val combined = FloatArray(totalSamples)
            var offset = 0
            for (chunk in outputChunks) {
                chunk.copyInto(combined, destinationOffset = offset)
                offset += chunk.size
            }
            return combined
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { pfd.close() }
        }
    }

    private fun extractMonoFloat(
        buffer: java.nio.ByteBuffer,
        channels: Int,
        pcmEncoding: Int
    ): FloatArray {
        val le = buffer.order(ByteOrder.LITTLE_ENDIAN)
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatBuf = le.asFloatBuffer()
            val frameCount = floatBuf.remaining() / channels
            val out = FloatArray(frameCount)
            for (f in 0 until frameCount) {
                var sum = 0f
                for (c in 0 until channels) sum += floatBuf.get()
                out[f] = (sum / channels).coerceIn(-1f, 1f)
            }
            return out
        } else {
            val shortBuf = le.asShortBuffer()
            val frameCount = shortBuf.remaining() / channels
            val out = FloatArray(frameCount)
            for (f in 0 until frameCount) {
                var sum = 0f
                for (c in 0 until channels) sum += shortBuf.get() / 32768f
                out[f] = (sum / channels).coerceIn(-1f, 1f)
            }
            return out
        }
    }

    /**
     * Linearly resamples mono float PCM from [srcRate] to [dstRate].
     */
    fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) {
            return input
        }
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((input.size.toDouble() / ratio).toInt()).coerceAtLeast(1)
        val out = FloatArray(outLen)
        val maxIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceAtMost(maxIdx)
            val idx1 = (idx0 + 1).coerceAtMost(maxIdx)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] * (1f - frac) + input[idx1] * frac
        }
        return out
    }

    /**
     * Splits a 16 kHz mono recording into 18–25 second chunks, preferring quiet pauses between
     * [minSplitSeconds] and [maxChunkSeconds] so Parakeet maintains optimal accuracy (97–99%)
     * without cutting mid-word.
     */
    fun splitIntoChunks(
        samples: FloatArray,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        minSplitSeconds: Int = MIN_PAUSE_SPLIT_SECONDS,
        maxChunkSeconds: Int = PREFERRED_CHUNK_SECONDS
    ): List<AudioChunk> {
        if (samples.isEmpty()) return emptyList()
        val maxSamples = maxChunkSeconds * sampleRate
        val minSamples = minSplitSeconds * sampleRate
        val windowSamples = (sampleRate / 10).coerceAtLeast(1) // 100ms RMS energy window

        val chunks = mutableListOf<AudioChunk>()
        var start = 0
        while (start < samples.size) {
            val remaining = samples.size - start
            val end = if (remaining <= maxSamples) {
                samples.size
            } else {
                val searchStart = start + minSamples
                val searchEnd = min(start + maxSamples, samples.size)
                findQuietestSplitPoint(samples, searchStart, searchEnd, windowSamples)
            }
            val slice = samples.copyOfRange(start, end)
            val startMs = start.toLong() * 1000L / sampleRate
            val endMs = end.toLong() * 1000L / sampleRate
            chunks.add(AudioChunk(startMs, endMs, slice))
            start = end
        }
        return chunks
    }

    private fun findQuietestSplitPoint(
        samples: FloatArray,
        searchStart: Int,
        searchEnd: Int,
        windowSamples: Int
    ): Int {
        var bestPos = searchEnd
        var bestEnergy = Float.MAX_VALUE
        var pos = searchStart
        while (pos + windowSamples <= searchEnd) {
            var energy = 0f
            for (i in pos until pos + windowSamples) {
                energy += abs(samples[i])
            }
            if (energy < bestEnergy) {
                bestEnergy = energy
                bestPos = pos + windowSamples / 2
            }
            pos += windowSamples
        }
        return bestPos
    }
}
