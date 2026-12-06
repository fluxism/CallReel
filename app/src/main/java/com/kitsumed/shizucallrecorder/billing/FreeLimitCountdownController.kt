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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Tracks active (non-paused) recording duration for free-tier sessions against the remaining
 * daily allowance [limitMs], triggers an advance warning and a clean stop callback when
 * [limitMs] is reached, and reports incremental active usage deltas via [onUsageCheckpoint].
 *
 * Paused intervals do not count against the user's free daily allowance.
 *
 * All timing uses an injectable [clockMs] so the state machine can be unit-tested deterministically.
 */
class FreeLimitCountdownController(
    private val scope: CoroutineScope,
    private val limitMs: Long = ProEntitlement.FREE_RECORDING_LIMIT_MS,
    private val warningBeforeMs: Long = ProEntitlement.FREE_LIMIT_WARNING_BEFORE_MS,
    private val checkpointIntervalMs: Long = 30_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onUsageCheckpoint: ((deltaMs: Long) -> Unit)? = null,
    private val onWarning: (remainingSeconds: Int) -> Unit,
    private val onLimitReached: () -> Unit
) {
    private val lock = Any()

    private var activeElapsedMs: Long = 0L
    private var flushedElapsedMs: Long = 0L
    private var runningSinceMs: Long? = null
    private var warningFired: Boolean = false
    private var limitFired: Boolean = false
    private var stopped: Boolean = false

    private var warningJob: Job? = null
    private var limitJob: Job? = null
    private var checkpointJob: Job? = null

    /** Starts counting active recording time from zero. */
    fun start() {
        synchronized(lock) {
            if (stopped || runningSinceMs != null) return
            runningSinceMs = clockMs()
            scheduleTimersLocked()
        }
    }

    /** Pauses the countdown while the recording itself is paused and flushes elapsed usage. */
    fun pause() {
        val delta = synchronized(lock) {
            val startedAt = runningSinceMs ?: return
            val now = clockMs()
            activeElapsedMs += (now - startedAt).coerceAtLeast(0L)
            runningSinceMs = null
            cancelJobsLocked()
            consumeUnflushedDeltaLocked()
        }
        if (delta > 0L) {
            onUsageCheckpoint?.invoke(delta)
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

    /** Cancels all pending timers permanently and flushes any remaining active elapsed time. */
    fun stop() {
        val delta = synchronized(lock) {
            runningSinceMs?.let { startedAt ->
                activeElapsedMs += (clockMs() - startedAt).coerceAtLeast(0L)
            }
            stopped = true
            runningSinceMs = null
            cancelJobsLocked()
            consumeUnflushedDeltaLocked()
        }
        if (delta > 0L) {
            onUsageCheckpoint?.invoke(delta)
        }
    }

    /** Returns the total active (non-paused) recording time elapsed in milliseconds. */
    fun elapsedMs(): Long {
        synchronized(lock) {
            val runningDelta = runningSinceMs?.let { (clockMs() - it).coerceAtLeast(0L) } ?: 0L
            return (activeElapsedMs + runningDelta).coerceAtMost(limitMs.coerceAtLeast(0L))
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

        if (onUsageCheckpoint != null && checkpointIntervalMs > 0L) {
            checkpointJob = scope.launch {
                while (isActive) {
                    delay(checkpointIntervalMs)
                    val delta = synchronized(lock) {
                        val startedAt = runningSinceMs
                        if (stopped || startedAt == null || limitFired) {
                            return@launch
                        }
                        val now = clockMs()
                        activeElapsedMs += (now - startedAt).coerceAtLeast(0L)
                        runningSinceMs = now
                        consumeUnflushedDeltaLocked()
                    }
                    if (delta > 0L) {
                        onUsageCheckpoint.invoke(delta)
                    }
                }
            }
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
            var delta = 0L
            val shouldFire = synchronized(lock) {
                if (stopped || runningSinceMs == null || limitFired) {
                    false
                } else {
                    activeElapsedMs = limitMs.coerceAtLeast(0L)
                    limitFired = true
                    stopped = true
                    runningSinceMs = null
                    warningJob?.cancel()
                    warningJob = null
                    checkpointJob?.cancel()
                    checkpointJob = null
                    delta = consumeUnflushedDeltaLocked()
                    true
                }
            }
            if (shouldFire) {
                if (delta > 0L) {
                    onUsageCheckpoint?.invoke(delta)
                }
                onLimitReached()
            }
        }
    }

    private fun consumeUnflushedDeltaLocked(): Long {
        val clampedTotal = activeElapsedMs.coerceIn(0L, limitMs.coerceAtLeast(0L))
        val delta = (clampedTotal - flushedElapsedMs).coerceAtLeast(0L)
        flushedElapsedMs += delta
        return delta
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
        checkpointJob?.cancel()
        checkpointJob = null
    }
}
