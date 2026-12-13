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

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PriorityBatchLoaderTest {

    @Test
    fun boundsConcurrencyAndDeliversAllBatchedResults() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val active = AtomicInteger(0)
            val maxSeen = AtomicInteger(0)
            val results = ConcurrentHashMap<String, Long>()
            val idleLatch = CountDownLatch(1)

            val loader = PriorityBatchLoader<String, Long>(
                scope = scope,
                workerDispatcher = Dispatchers.Default,
                maxConcurrency = 3,
                batchFlushIntervalMs = 20L,
                keyOf = { it },
                load = { key ->
                    val current = active.incrementAndGet()
                    maxSeen.accumulateAndGet(current) { a, b -> maxOf(a, b) }
                    try {
                        delay(15L)
                        key.removePrefix("item_").toLong() * 1000L
                    } finally {
                        active.decrementAndGet()
                    }
                },
                onBatchReady = { batch -> results.putAll(batch) },
                onWaveIdle = { idleLatch.countDown() }
            )

            val items = (1..15).map { "item_$it" }
            loader.prioritize(items)

            assertTrue("Expected loader wave to finish", idleLatch.await(5, TimeUnit.SECONDS))
            assertTrue("Max concurrency exceeded limit: ${maxSeen.get()}", maxSeen.get() <= 3)
            assertEquals(15, results.size)
            assertEquals(15_000L, results["item_15"])
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun newlyPrioritizedItemsJumpToFrontAndTailIsBounded() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val gate = CompletableDeferred<Unit>()
            val firstStarted = CountDownLatch(1)
            val processedOrder = Collections.synchronizedList(mutableListOf<String>())
            val idleLatch = CountDownLatch(1)

            val loader = PriorityBatchLoader<String, Int>(
                scope = scope,
                workerDispatcher = Dispatchers.Default,
                maxConcurrency = 1,
                batchFlushIntervalMs = 10L,
                maxPendingQueueSize = 4,
                keyOf = { it },
                load = { key ->
                    processedOrder.add(key)
                    if (key == "old_1") {
                        firstStarted.countDown()
                        gate.await()
                    }
                    1
                },
                onBatchReady = {},
                onWaveIdle = { idleLatch.countDown() }
            )

            loader.prioritize(listOf("old_1", "old_2", "old_3", "old_4", "old_5"))
            assertTrue(firstStarted.await(2, TimeUnit.SECONDS))

            // Scroll jumped to new_1, new_2, new_3 -> they must jump ahead and evict old tail beyond maxPendingQueueSize=4.
            loader.prioritize(listOf("new_1", "new_2", "new_3"))
            gate.complete(Unit)

            assertTrue(idleLatch.await(5, TimeUnit.SECONDS))
            // old_1 ran first; then new_1, new_2, new_3 jumped ahead of old_2; old_3/old_4/old_5 dropped by cap=4.
            assertEquals(listOf("old_1", "new_1", "new_2", "new_3", "old_2"), processedOrder)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun skipsFailingProbesWithoutStallingRemainingItems() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val results = ConcurrentHashMap<String, Long>()
            val idleLatch = CountDownLatch(1)

            val loader = PriorityBatchLoader<String, Long>(
                scope = scope,
                workerDispatcher = Dispatchers.Default,
                maxConcurrency = 2,
                batchFlushIntervalMs = 10L,
                keyOf = { it },
                load = { key ->
                    if (key == "bad") throw IllegalStateException("corrupt header")
                    5_000L
                },
                onBatchReady = { batch -> results.putAll(batch) },
                onWaveIdle = { idleLatch.countDown() }
            )

            loader.prioritize(listOf("good_1", "bad", "good_2"))
            assertTrue(idleLatch.await(5, TimeUnit.SECONDS))
            assertEquals(mapOf("good_1" to 5_000L, "good_2" to 5_000L), results)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelAllSuppressesStaleCallbacksFromPreviousGeneration() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CountDownLatch(1)
            val gate = CompletableDeferred<Unit>()
            val results = ConcurrentHashMap<String, Long>()
            val secondWaveIdle = CountDownLatch(1)

            val loader = PriorityBatchLoader<String, Long>(
                scope = scope,
                workerDispatcher = Dispatchers.Default,
                maxConcurrency = 1,
                batchFlushIntervalMs = 10L,
                keyOf = { it },
                load = { key ->
                    if (key == "stale") {
                        started.countDown()
                        gate.await()
                        999L
                    } else {
                        42L
                    }
                },
                onBatchReady = { batch -> results.putAll(batch) },
                onWaveIdle = {
                    if (results.containsKey("fresh")) secondWaveIdle.countDown()
                }
            )

            loader.prioritize(listOf("stale"))
            assertTrue(started.await(2, TimeUnit.SECONDS))
            loader.cancelAll()
            gate.complete(Unit)

            loader.prioritize(listOf("fresh"))
            assertTrue(secondWaveIdle.await(5, TimeUnit.SECONDS))
            assertEquals(mapOf("fresh" to 42L), results)
        } finally {
            scope.cancel()
        }
    }
}
