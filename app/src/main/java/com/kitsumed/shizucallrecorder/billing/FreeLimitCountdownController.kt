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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tracks active (non-paused) recording duration for free-tier sessions and triggers
 * an advance warning and a clean stop callback when [limitMs] is reached.
 *
 * Paused intervals do not count against the user's free allowance.
 *
 * All timing uses an injectable [clockMs] so the state machine can be unit-tested deterministically.
 */
class FreeLimitCountdownController(
    private val scope: CoroutineScope,
    private val limitMs: Long = ProEntitlement.FREE_RECORDING_LIMIT_MS,
    private val warningBeforeMs: Long = ProEntitlement.FREE_LIMIT_WARNING_BEFORE_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onWarning: (remainingSeconds: Int) -> Unit,
    private val onLimitReached: () -> Unit
) {
    private val lock = Any()

    private var activeElapsedMs: Long = 0L
    private var runningSinceMs: Long? = null
    private var warningFired: Boolean = false
    private var limitFired: Boolean = false
    private var stopped: Boolean = false

    private var warningJob: Job? = null
    private var limitJob: Job? = null

    /** Starts counting active recording time from zero. */
    fun start() {
        synchronized(lock) {
            if (stopped || runningSinceMs != null) return
            runningSinceMs = clockMs()
            scheduleTimersLocked()
        }
    }

    /** Pauses the countdown while the recording itself is paused. */
    fun pause() {
        synchronized(lock) {
            val startedAt = runningSinceMs ?: return
            val now = clockMs()
            activeElapsedMs += (now - startedAt).coerceAtLeast(0L)
            runningSinceMs = null
            cancelJobsLocked()
        }
    }

    /** Resumes the countdown after a pause, preserving remaining free time. */
    fun resume() {
        synchronized(lock) {
            if (stopped || limitFired || runningSinceMs != null) return
            runningSinceMs = clockMs()
            scheduleTimersLocked()
        }
    }

    /** Cancels all pending timers permanently. */
    fun stop() {
        synchronized(lock) {
            stopped = true
            runningSinceMs = null
            cancelJobsLocked()
        }
    }

    /** Returns the remaining free recording time in milliseconds. */
    fun remainingMs(): Long {
        synchronized(lock) {
            val runningDelta = runningSinceMs?.let { (clockMs() - it).coerceAtLeast(0L) } ?: 0L
            return (limitMs - (activeElapsedMs + runningDelta)).coerceAtLeast(0L)
        }
    }

    private fun scheduleTimersLocked() {
        cancelJobsLocked()

        val remainingToLimit = (limitMs - activeElapsedMs).coerceAtLeast(0L)
        if (remainingToLimit == 0L) {
            triggerLimitLocked()
            return
        }

        val warningThresholdMs = (limitMs - warningBeforeMs).coerceAtLeast(0L)
        if (!warningFired && warningBeforeMs in 1 until limitMs) {
            val delayUntilWarning = (warningThresholdMs - activeElapsedMs).coerceAtLeast(0L)
            warningJob = scope.launch {
                if (delayUntilWarning > 0L) delay(delayUntilWarning)
                val shouldFire = synchronized(lock) {
                    if (stopped || runningSinceMs == null || warningFired || limitFired) {
                        false
                    } else {
                        warningFired = true
                        true
                    }
                }
                if (shouldFire) {
                    val remainingSeconds = ((warningBeforeMs + 999L) / 1000L).toInt()
                    onWarning(remainingSeconds)
                }
            }
        }

        limitJob = scope.launch {
            delay(remainingToLimit)
            val shouldFire = synchronized(lock) {
                if (stopped || runningSinceMs == null || limitFired) {
                    false
                } else {
                    limitFired = true
                    stopped = true
                    runningSinceMs = null
                    warningJob?.cancel()
                    warningJob = null
                    true
                }
            }
            if (shouldFire) {
                onLimitReached()
            }
        }
    }

    private fun triggerLimitLocked() {
        if (limitFired) return
        limitFired = true
        stopped = true
        runningSinceMs = null
        cancelJobsLocked()
        scope.launch { onLimitReached() }
    }

    private fun cancelJobsLocked() {
        warningJob?.cancel()
        warningJob = null
        limitJob?.cancel()
        limitJob = null
    }
}
