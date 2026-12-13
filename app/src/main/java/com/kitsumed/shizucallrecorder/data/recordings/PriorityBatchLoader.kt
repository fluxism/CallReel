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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bounded-concurrency, priority-ordered, batched asynchronous metadata loader.
 *
 * Designed for resolving media durations on demand as rows enter the viewport:
 * - Newly prioritized items jump to the front of the queue (keeping their viewport order).
 * - Queue length is bounded so fast flinging through thousands of recordings drops stale
 *   off-screen entries instead of building a huge backlog.
 * - At most [maxConcurrency] workers run simultaneously on [workerDispatcher].
 * - Results are coalesced over [batchFlushIntervalMs] (and flushed immediately when a wave
 *   finishes) to avoid Compose recomposition storms.
 */
internal class PriorityBatchLoader<T, R>(
    private val scope: CoroutineScope,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxConcurrency: Int = 4,
    private val batchFlushIntervalMs: Long = 50L,
    private val maxPendingQueueSize: Int = 64,
    private val keyOf: (T) -> String,
    private val load: suspend (T) -> R,
    private val onBatchReady: (Map<String, R>) -> Unit,
    private val onWaveIdle: () -> Unit = {}
) {
    private val lock = Any()
    private val pending = ArrayDeque<T>()
    private val inFlight = HashSet<String>()
    private val pendingBatch = LinkedHashMap<String, R>()
    private val workerJobs = ArrayList<Job>()
    private var flushJob: Job? = null
    private var activeWorkers = 0
    private var generation = 0L

    /**
     * Moves [items] to the front of the pending queue (preserving their given order) and
     * spins up up to [maxConcurrency] worker coroutines.
     */
    fun prioritize(items: List<T>) {
        if (items.isEmpty()) return

        val workersToSpawn: Int
        val currentGen: Long
        synchronized(lock) {
            val incomingKeys = HashSet<String>(items.size * 2)
            val deduplicated = ArrayList<T>(items.size)
            for (item in items) {
                val key = keyOf(item)
                if (key !in inFlight && incomingKeys.add(key)) {
                    deduplicated.add(item)
                }
            }
            if (deduplicated.isEmpty()) return

            // Remove any existing pending copies of these keys so they move cleanly to the front.
            if (pending.isNotEmpty()) {
                val retained = ArrayList<T>(pending.size)
                for (existing in pending) {
                    if (keyOf(existing) !in incomingKeys) {
                        retained.add(existing)
                    }
                }
                pending.clear()
                for (item in deduplicated) {
                    pending.addLast(item)
                }
                for (item in retained) {
                    if (pending.size >= maxPendingQueueSize) break
                    pending.addLast(item)
                }
            } else {
                for (item in deduplicated) {
                    if (pending.size >= maxPendingQueueSize) break
                    pending.addLast(item)
                }
            }

            val desiredWorkers = minOf(maxConcurrency, pending.size + activeWorkers)
            workersToSpawn = (desiredWorkers - activeWorkers).coerceAtLeast(0)
            activeWorkers += workersToSpawn
            currentGen = generation
        }

        repeat(workersToSpawn) {
            lateinit var job: Job
            job = scope.launch(workerDispatcher) {
                runWorker(currentGen)
            }
            val added = synchronized(lock) {
                if (generation == currentGen) {
                    workerJobs.add(job)
                    true
                } else {
                    false
                }
            }
            if (added) {
                job.invokeOnCompletion {
                    synchronized(lock) {
                        workerJobs.remove(job)
                    }
                }
            } else {
                job.cancel()
            }
        }
    }

    /** Cancels all active workers and clears any pending items and unflushed batches. */
    fun cancelAll() {
        val jobsToCancel: List<Job>
        val flushToCancel: Job?
        synchronized(lock) {
            generation++
            pending.clear()
            inFlight.clear()
            pendingBatch.clear()
            activeWorkers = 0
            jobsToCancel = ArrayList(workerJobs)
            workerJobs.clear()
            flushToCancel = flushJob
            flushJob = null
        }
        flushToCancel?.cancel()
        for (job in jobsToCancel) {
            job.cancel()
        }
    }

    private suspend fun runWorker(myGen: Long) {
        var decremented = false
        try {
            while (true) {
                val next = synchronized(lock) {
                    if (generation != myGen) {
                        decremented = true
                        null
                    } else {
                        val polled = pending.removeFirstOrNull()
                        if (polled == null) {
                            activeWorkers = (activeWorkers - 1).coerceAtLeast(0)
                            decremented = true
                            null
                        } else {
                            inFlight.add(keyOf(polled))
                            polled
                        }
                    }
                } ?: break

                val key = keyOf(next)
                var result: R? = null
                var succeeded = false
                try {
                    result = load(next)
                    succeeded = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort metadata loading; skip failed entry without stalling the queue.
                } finally {
                    val immediateBatch: Map<String, R>?
                    val shouldScheduleFlush: Boolean
                    val becameIdle: Boolean
                    synchronized(lock) {
                        if (generation != myGen) {
                            immediateBatch = null
                            shouldScheduleFlush = false
                            becameIdle = false
                        } else {
                            inFlight.remove(key)
                            if (succeeded && result != null) {
                                pendingBatch[key] = result
                            }
                            becameIdle = pending.isEmpty() && inFlight.isEmpty()
                            if (becameIdle) {
                                immediateBatch = if (pendingBatch.isNotEmpty()) {
                                    HashMap(pendingBatch).also { pendingBatch.clear() }
                                } else {
                                    null
                                }
                                flushJob?.cancel()
                                flushJob = null
                                shouldScheduleFlush = false
                            } else {
                                immediateBatch = null
                                shouldScheduleFlush = pendingBatch.isNotEmpty() && flushJob == null
                            }
                        }
                    }

                    if (immediateBatch != null) {
                        onBatchReady(immediateBatch)
                    } else if (shouldScheduleFlush) {
                        scheduleFlush(myGen)
                    }
                    if (becameIdle) {
                        onWaveIdle()
                    }
                }
            }
        } finally {
            if (!decremented) {
                synchronized(lock) {
                    if (generation == myGen) {
                        activeWorkers = (activeWorkers - 1).coerceAtLeast(0)
                    }
                }
            }
        }
    }

    private fun scheduleFlush(myGen: Long) {
        synchronized(lock) {
            if (generation != myGen || flushJob != null || pendingBatch.isEmpty()) return
            flushJob = scope.launch {
                delay(batchFlushIntervalMs)
                val batch = synchronized(lock) {
                    if (generation != myGen) {
                        null
                    } else {
                        flushJob = null
                        if (pendingBatch.isEmpty()) null else HashMap(pendingBatch).also { pendingBatch.clear() }
                    }
                }
                if (batch != null) {
                    onBatchReady(batch)
                }
            }
        }
    }
}
