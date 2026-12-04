package com.kitsumed.shizucallrecorder.transcription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPcmDecoderTest {

    @Test
    fun resampleLinearDownsamples48kTo16k() {
        val input = FloatArray(48_000) { i -> if (i % 2 == 0) 0.5f else 0.5f }
        val output = AudioPcmDecoder.resampleLinear(input, 48_000, 16_000)
        assertEquals(16_000, output.size)
        assertEquals(0.5f, output[0], 0.001f)
        assertEquals(0.5f, output[output.lastIndex], 0.001f)
    }

    @Test
    fun splitIntoChunksKeepsShortAudioWhole() {
        val samples = FloatArray(16_000 * 10) { 0.1f } // 10 seconds
        val chunks = AudioPcmDecoder.splitIntoChunks(samples)
        assertEquals(1, chunks.size)
        assertEquals(0L, chunks[0].startMs)
        assertEquals(10_000L, chunks[0].endMs)
        assertEquals(samples.size, chunks[0].samples.size)
    }

    @Test
    fun splitIntoChunksPrefersQuietPauseInSplitWindow() {
        val sr = 16_000
        // 35 seconds of loud audio with a quiet 1-second pause at 20–21 seconds
        val samples = FloatArray(sr * 35) { i ->
            if (i in (sr * 20) until (sr * 21)) 0.0f else 0.6f
        }
        val chunks = AudioPcmDecoder.splitIntoChunks(samples, sampleRate = sr)
        assertEquals(2, chunks.size)
        // First chunk should split right inside the 20s–21s quiet window
        assertTrue("Expected split near 20-21s, was ${chunks[0].endMs}ms", chunks[0].endMs in 20_000L..21_000L)
        assertEquals(chunks[0].endMs, chunks[1].startMs)
        assertEquals(35_000L, chunks[1].endMs)
    }

    @Test
    fun savedTranscriptFormatsTimestamps() {
        assertEquals("00:00", SavedTranscript.formatTimestamp(0L))
        assertEquals("01:05", SavedTranscript.formatTimestamp(65_000L))
        val transcript = SavedTranscript(
            uriString = "content://test/1",
            text = "Hello world",
            segments = listOf(
                TranscriptSegment(0L, 20_000L, "Hello there."),
                TranscriptSegment(20_000L, 40_000L, "How are you?")
            ),
            modelName = "Parakeet",
            createdAtMs = 1L
        )
        assertEquals("[00:00] Hello there.\n\n[00:20] How are you?", transcript.formattedWithTimestamps())
    }
}
