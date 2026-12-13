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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingsCacheStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun roundTripsAudioAndVideoEntriesWithUnicodeAndUnknownDurations() {
        val store = RecordingsCacheStore(File(tempFolder.root, "recordings_index.bin"))
        val folderUri = "content://com.android.externalstorage.documents/tree/primary%3ARecordings"
        val entries = listOf(
            CachedRecordingEntry(
                uriString = "$folderUri/document/primary%3ARecordings%2FAlex.opus",
                fileName = "Alex_📞_20261204_1427_in.opus",
                lastModifiedMs = 1_765_000_000_000L,
                sizeBytes = 42_190L,
                durationMs = 123_456L,
                mimeType = "audio/opus",
                mediaKind = MediaKind.AUDIO
            ),
            CachedRecordingEntry(
                uriString = "$folderUri/document/primary%3ARecordings%2FVideo.mp4",
                fileName = "Meet_20261204_1500_out.mp4",
                lastModifiedMs = 1_765_000_120_000L,
                sizeBytes = 8_500_000L,
                durationMs = RecordingItem.DURATION_UNKNOWN,
                mimeType = "video/mp4",
                mediaKind = MediaKind.VIDEO
            )
        )

        store.save(CachedLibrarySnapshot(folderUri, entries))

        val loaded = store.load(folderUri)
        assertNotNull(loaded)
        assertEquals(folderUri, loaded!!.folderUriString)
        assertEquals(entries, loaded.entries)
    }

    @Test
    fun returnsNullWhenFolderUriDiffers() {
        val store = RecordingsCacheStore(File(tempFolder.root, "recordings_index.bin"))
        store.save(CachedLibrarySnapshot("content://folder/a", emptyList()))

        assertNotNull(store.load("content://folder/a"))
        assertNull(store.load("content://folder/b"))
    }

    @Test
    fun handlesCorruptAndTruncatedFilesGracefully() {
        val file = File(tempFolder.root, "corrupt.bin")
        file.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05))
        val store = RecordingsCacheStore(file)

        assertNull(store.load("content://folder/a"))
    }

    @Test
    fun matchesDurationValidatesSizeAndTimestamp() {
        val valid = CachedRecordingEntry(
            uriString = "content://doc/1",
            fileName = "call.opus",
            lastModifiedMs = 10_000L,
            sizeBytes = 5_000L,
            durationMs = 60_000L,
            mimeType = "audio/opus",
            mediaKind = MediaKind.AUDIO
        )
        assertTrue(valid.matchesDurationFor(sizeBytes = 5_000L, lastModifiedMs = 10_000L))
        assertFalse(valid.matchesDurationFor(sizeBytes = 5_001L, lastModifiedMs = 10_000L))
        assertFalse(valid.matchesDurationFor(sizeBytes = 5_000L, lastModifiedMs = 10_001L))

        val unknown = valid.copy(durationMs = RecordingItem.DURATION_UNKNOWN)
        assertFalse(unknown.matchesDurationFor(sizeBytes = 5_000L, lastModifiedMs = 10_000L))
    }

    @Test
    fun roundTripsLargeLibraryCleanly() {
        val store = RecordingsCacheStore(File(tempFolder.root, "large_index.bin"))
        val folderUri = "content://com.android.externalstorage.documents/tree/primary%3ACalls"
        val entries = List(2_000) { idx ->
            CachedRecordingEntry(
                uriString = "$folderUri/document/call_$idx.opus",
                fileName = "Caller_${idx}_20261204_1200_in.opus",
                lastModifiedMs = 1_765_000_000_000L + idx * 1_000L,
                sizeBytes = 10_000L + idx,
                durationMs = (idx + 1) * 1_000L,
                mimeType = "audio/opus",
                mediaKind = if (idx % 10 == 0) MediaKind.VIDEO else MediaKind.AUDIO
            )
        }

        store.save(CachedLibrarySnapshot(folderUri, entries))
        val loaded = store.load(folderUri)
        assertNotNull(loaded)
        assertEquals(2_000, loaded!!.entries.size)
        assertEquals(entries.first(), loaded.entries.first())
        assertEquals(entries.last(), loaded.entries.last())
    }
}
