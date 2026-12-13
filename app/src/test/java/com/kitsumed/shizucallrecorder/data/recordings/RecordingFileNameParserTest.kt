/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.data.recordings

import com.kitsumed.shizucallrecorder.data.call.CallDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingFileNameParserTest {

    @Test
    fun parsesDefaultTemplateWithCallerNameAndDirection() {
        val fileName = "20261204_142731.123-0500_in_Alex_Work.opus"
        assertEquals(CallDirection.INCOMING, RecordingFileNameParser.parseDirection(fileName))
        assertEquals("Alex Work", RecordingFileNameParser.parseDisplayTitle(fileName))
    }

    @Test
    fun parsesOutgoingPhoneNumber() {
        val fileName = "20261204_100215.000-0500_out_+15551234567.m4a"
        assertEquals(CallDirection.OUTGOING, RecordingFileNameParser.parseDirection(fileName))
        assertEquals("+15551234567", RecordingFileNameParser.parseDisplayTitle(fileName))
    }

    @Test
    fun parsesNewDefaultTemplateWithNamePhoneDateAndDirection() {
        val fileName = "John Doe_+1234567890_20261204_1427_in.opus"
        assertEquals(CallDirection.INCOMING, RecordingFileNameParser.parseDirection(fileName))
        assertEquals("John Doe +1234567890", RecordingFileNameParser.parseDisplayTitle(fileName))

        val unknownCaller = "+1234567890_20261204_1427_out.opus"
        assertEquals(CallDirection.OUTGOING, RecordingFileNameParser.parseDirection(unknownCaller))
        assertEquals("+1234567890", RecordingFileNameParser.parseDisplayTitle(unknownCaller))
    }

    @Test
    fun handlesCustomTemplateGracefully() {
        val fileName = "Project Sync.opus"
        assertNull(RecordingFileNameParser.parseDirection(fileName))
        assertEquals("Project Sync", RecordingFileNameParser.parseDisplayTitle(fileName))
    }

    @Test
    fun formatsDurationsCorrectly() {
        assertEquals("00:00", RecordingFileNameParser.formatDuration(0L))
        assertEquals("05:00", RecordingFileNameParser.formatDuration(5 * 60 * 1000L))
        assertEquals("48:16", RecordingFileNameParser.formatDuration((48 * 60 + 16) * 1000L))
        assertEquals("1:05:09", RecordingFileNameParser.formatDuration((3600 + 5 * 60 + 9) * 1000L))
    }

    @Test
    fun formatsUnknownDurationAsPlaceholder() {
        assertEquals("--:--", RecordingFileNameParser.formatDurationOrPlaceholder(RecordingItem.DURATION_UNKNOWN))
        assertEquals("00:00", RecordingFileNameParser.formatDurationOrPlaceholder(0L))
        assertEquals("01:05", RecordingFileNameParser.formatDurationOrPlaceholder(65_000L))
    }

    @Test
    fun classifiesAudioVideoDirectoriesAndOtherFiles() {
        assertEquals(MediaKind.AUDIO, RecordingMediaClassifier.classify("call.opus", "audio/ogg"))
        assertEquals(MediaKind.AUDIO, RecordingMediaClassifier.classify("call.m4a", "application/octet-stream"))
        assertEquals(MediaKind.VIDEO, RecordingMediaClassifier.classify("call.mp4", "video/mp4"))
        assertEquals(MediaKind.VIDEO, RecordingMediaClassifier.classify("call.mkv", null))
        assertNull(RecordingMediaClassifier.classify("notes.txt", "text/plain"))
        // Directories must never be misclassified as video even if named like a media file.
        assertNull(RecordingMediaClassifier.classify("archive.mp4", "vnd.android.document/directory"))
        assertTrue(RecordingMediaClassifier.isDirectoryMime("vnd.android.document/directory"))
    }

    @Test
    fun waveformBarsAreDeterministicAndBounded() {
        val a = RecordingFileNameParser.generateWaveformBars("test_call.opus", 32)
        val b = RecordingFileNameParser.generateWaveformBars("test_call.opus", 32)
        assertEquals(32, a.size)
        assertEquals(a, b)
        assertTrue(a.all { it in 0.16f..1.0f })
    }
}
