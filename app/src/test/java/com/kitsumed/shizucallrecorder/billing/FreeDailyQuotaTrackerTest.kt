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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FreeDailyQuotaTrackerTest {

    private class InMemoryStorage(
        private var date: String = "",
        private var usedMs: Long = 0L
    ) : FreeDailyQuotaTracker.Storage {
        override fun getUsageDate(): String = date
        override fun getUsageMs(): Long = usedMs
        override fun setUsage(dateIso: String, usedMs: Long) {
            this.date = dateIso
            this.usedMs = usedMs
        }
    }

    @Test
    fun defaultLimitIsOneHourPerDay() {
        assertEquals(60 * 60 * 1000L, ProEntitlement.FREE_RECORDING_LIMIT_MS)
        assertEquals(1, ProEntitlement.FREE_RECORDING_LIMIT_HOURS)
        assertEquals(60, ProEntitlement.FREE_RECORDING_LIMIT_MINUTES)

        val storage = InMemoryStorage()
        val tracker = FreeDailyQuotaTracker(storage = storage)
        assertEquals(60 * 60 * 1000L, tracker.remainingTodayMs())
        assertEquals(0L, tracker.usedTodayMs())
        assertFalse(tracker.isLimitExhaustedToday())
    }

    @Test
    fun accumulatesUsageAcrossMultipleCallsAndExhaustsAtOneHour() {
        var currentDay = LocalDate.of(2026, 12, 6)
        val storage = InMemoryStorage()
        val tracker = FreeDailyQuotaTracker(
            storage = storage,
            dailyLimitMs = ProEntitlement.FREE_RECORDING_LIMIT_MS,
            todayProvider = { currentDay }
        )

        // Call 1: 25 minutes
        val remainingAfterCall1 = tracker.recordUsage(25 * 60 * 1000L)
        assertEquals(35 * 60 * 1000L, remainingAfterCall1)
        assertEquals(25 * 60 * 1000L, tracker.usedTodayMs())
        assertEquals(35 * 60 * 1000L, tracker.remainingTodayMs())
        assertFalse(tracker.isLimitExhaustedToday())

        // Call 2: 20 minutes
        val remainingAfterCall2 = tracker.recordUsage(20 * 60 * 1000L)
        assertEquals(15 * 60 * 1000L, remainingAfterCall2)
        assertEquals(45 * 60 * 1000L, tracker.usedTodayMs())
        assertFalse(tracker.isLimitExhaustedToday())

        // Call 3: 20 minutes attempted (clamped to remaining 15 minutes)
        val remainingAfterCall3 = tracker.recordUsage(20 * 60 * 1000L)
        assertEquals(0L, remainingAfterCall3)
        assertEquals(60 * 60 * 1000L, tracker.usedTodayMs())
        assertEquals(0L, tracker.remainingTodayMs())
        assertTrue(tracker.isLimitExhaustedToday())
    }

    @Test
    fun resetsAutomaticallyOnNextCalendarDay() {
        var currentDay = LocalDate.of(2026, 12, 6)
        val storage = InMemoryStorage()
        val tracker = FreeDailyQuotaTracker(
            storage = storage,
            dailyLimitMs = ProEntitlement.FREE_RECORDING_LIMIT_MS,
            todayProvider = { currentDay }
        )

        tracker.recordUsage(60 * 60 * 1000L)
        assertTrue(tracker.isLimitExhaustedToday())

        // Advance to tomorrow -> full 1-hour allowance restored automatically.
        currentDay = LocalDate.of(2026, 12, 7)
        assertEquals(0L, tracker.usedTodayMs())
        assertEquals(60 * 60 * 1000L, tracker.remainingTodayMs())
        assertFalse(tracker.isLimitExhaustedToday())

        // Recording 10 minutes on the new day starts fresh from 0.
        val remaining = tracker.recordUsage(10 * 60 * 1000L)
        assertEquals(50 * 60 * 1000L, remaining)
        assertEquals(10 * 60 * 1000L, tracker.usedTodayMs())
    }

    @Test
    fun ignoresNegativeDeltasAndSupportsReset() {
        val currentDay = LocalDate.of(2026, 12, 6)
        val storage = InMemoryStorage()
        val tracker = FreeDailyQuotaTracker(
            storage = storage,
            dailyLimitMs = 60_000L,
            todayProvider = { currentDay }
        )

        tracker.recordUsage(10_000L)
        tracker.recordUsage(-5_000L)
        assertEquals(10_000L, tracker.usedTodayMs())
        assertEquals(50_000L, tracker.remainingTodayMs())

        tracker.reset()
        assertEquals(0L, tracker.usedTodayMs())
        assertEquals(60_000L, tracker.remainingTodayMs())
    }
}
