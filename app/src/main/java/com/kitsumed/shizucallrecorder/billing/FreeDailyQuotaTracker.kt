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

import com.kitsumed.shizucallrecorder.data.AppPreferences
import java.time.LocalDate

/**
 * Tracks cumulative active (non-paused) free-tier recording duration per local calendar day.
 *
 * The daily allowance resets automatically when the local calendar date advances.
 */
class FreeDailyQuotaTracker(
    private val storage: Storage,
    private val dailyLimitMs: Long = ProEntitlement.FREE_RECORDING_LIMIT_MS,
    private val todayProvider: () -> LocalDate = { LocalDate.now() }
) {
    interface Storage {
        fun getUsageDate(): String
        fun getUsageMs(): Long
        fun setUsage(dateIso: String, usedMs: Long)
    }

    private val lock = Any()

    /** Milliseconds of free-tier active recording already consumed today. */
    fun usedTodayMs(): Long = synchronized(lock) {
        val today = todayProvider().toString()
        if (storage.getUsageDate() != today) {
            0L
        } else {
            storage.getUsageMs().coerceIn(0L, dailyLimitMs)
        }
    }

    /** Milliseconds of free-tier active recording remaining today. */
    fun remainingTodayMs(): Long = (dailyLimitMs - usedTodayMs()).coerceAtLeast(0L)

    /** True when the user has exhausted today's free-tier recording allowance. */
    fun isLimitExhaustedToday(): Boolean = remainingTodayMs() <= 0L

    /**
     * Adds [deltaMs] of active recording time to today's usage and returns the remaining
     * allowance for today in milliseconds.
     */
    fun recordUsage(deltaMs: Long): Long = synchronized(lock) {
        val today = todayProvider().toString()
        val storedDate = storage.getUsageDate()
        val currentUsed = if (storedDate == today) {
            storage.getUsageMs().coerceIn(0L, dailyLimitMs)
        } else {
            0L
        }
        val safeDelta = deltaMs.coerceAtLeast(0L)
        val updatedUsed = (currentUsed + safeDelta).coerceAtMost(dailyLimitMs)
        if (storedDate != today || updatedUsed != currentUsed) {
            storage.setUsage(today, updatedUsed)
        }
        (dailyLimitMs - updatedUsed).coerceAtLeast(0L)
    }

    /** Clears stored daily usage for today. */
    fun reset() = synchronized(lock) {
        storage.setUsage(todayProvider().toString(), 0L)
    }

    companion object {
        fun fromPreferences(preferences: AppPreferences): FreeDailyQuotaTracker {
            return FreeDailyQuotaTracker(
                storage = object : Storage {
                    override fun getUsageDate(): String = preferences.getFreeDailyUsageDate()
                    override fun getUsageMs(): Long = preferences.getFreeDailyUsageMs()
                    override fun setUsage(dateIso: String, usedMs: Long) {
                        preferences.setFreeDailyUsage(dateIso, usedMs)
                    }
                }
            )
        }
    }
}
