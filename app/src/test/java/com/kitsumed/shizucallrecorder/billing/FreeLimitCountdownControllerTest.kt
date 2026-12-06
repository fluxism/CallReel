/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.billing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class FreeLimitCountdownControllerTest {

    @Test
    fun firesWarningThenLimitReached() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val warningLatch = CountDownLatch(1)
            val limitLatch = CountDownLatch(1)
            val warningSeconds = AtomicInteger(-1)

            val controller = FreeLimitCountdownController(
                scope = scope,
                limitMs = 200L,
                warningBeforeMs = 80L,
                onWarning = { seconds ->
                    warningSeconds.set(seconds)
                    warningLatch.countDown()
                },
                onLimitReached = {
                    limitLatch.countDown()
                }
            )

            controller.start()

            assertTrue("Expected warning callback before limit", warningLatch.await(1, TimeUnit.SECONDS))
            assertEquals(1, warningSeconds.get())
            assertTrue("Expected limit callback at end of allowance", limitLatch.await(1, TimeUnit.SECONDS))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pauseSuspendsCountdownAndPreservesRemainingAllowance() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            var fakeNow = 1_000L
            val limitLatch = CountDownLatch(1)

            val controller = FreeLimitCountdownController(
                scope = scope,
                limitMs = 500L,
                warningBeforeMs = 100L,
                clockMs = { fakeNow },
                onWarning = {},
                onLimitReached = { limitLatch.countDown() }
            )

            controller.start()
            fakeNow += 200L
            controller.pause()

            assertEquals(300L, controller.remainingMs())

            // Even while paused for a long virtual/real period, limit must not fire.
            fakeNow += 5_000L
            assertFalse("Limit must not fire while paused", limitLatch.await(250, TimeUnit.MILLISECONDS))
            assertEquals(300L, controller.remainingMs())

            controller.resume()
            assertTrue("Limit should fire after resuming remaining 300ms", limitLatch.await(1, TimeUnit.SECONDS))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun stopCancelsPendingCallbacks() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val warningLatch = CountDownLatch(1)
            val limitLatch = CountDownLatch(1)

            val controller = FreeLimitCountdownController(
                scope = scope,
                limitMs = 200L,
                warningBeforeMs = 100L,
                onWarning = { warningLatch.countDown() },
                onLimitReached = { limitLatch.countDown() }
            )

            controller.start()
            controller.stop()

            assertFalse("Warning must not fire after stop()", warningLatch.await(300, TimeUnit.MILLISECONDS))
            assertFalse("Limit must not fire after stop()", limitLatch.await(100, TimeUnit.MILLISECONDS))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reportsUsageDeltasOnPauseAndStopWithoutDoubleCounting() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            var fakeNow = 10_000L
            var totalReportedMs = 0L

            val controller = FreeLimitCountdownController(
                scope = scope,
                limitMs = 60_000L,
                warningBeforeMs = 5_000L,
                checkpointIntervalMs = 0L,
                clockMs = { fakeNow },
                onUsageCheckpoint = { delta -> totalReportedMs += delta },
                onWarning = {},
                onLimitReached = {}
            )

            controller.start()
            fakeNow += 12_000L
            controller.pause()
            assertEquals(12_000L, totalReportedMs)

            // Paused time must not be counted.
            fakeNow += 30_000L
            controller.resume()
            fakeNow += 8_000L
            controller.stop()

            assertEquals(20_000L, totalReportedMs)
            assertEquals(20_000L, controller.elapsedMs())

            // Calling stop() again must not double-count.
            controller.stop()
            assertEquals(20_000L, totalReportedMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun limitReachedFlushesExactLimitWithoutDoubleCountingOnSubsequentStop() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val limitLatch = CountDownLatch(1)
            var totalReportedMs = 0L
            lateinit var controller: FreeLimitCountdownController

            controller = FreeLimitCountdownController(
                scope = scope,
                limitMs = 150L,
                warningBeforeMs = 50L,
                checkpointIntervalMs = 0L,
                onUsageCheckpoint = { delta -> totalReportedMs += delta },
                onWarning = {},
                onLimitReached = {
                    // Simulate RecordingForegroundService calling stop() inside onLimitReached.
                    controller.stop()
                    limitLatch.countDown()
                }
            )

            controller.start()
            assertTrue("Expected limit callback", limitLatch.await(1, TimeUnit.SECONDS))
            assertEquals(150L, totalReportedMs)
        } finally {
            scope.cancel()
        }
    }
}
