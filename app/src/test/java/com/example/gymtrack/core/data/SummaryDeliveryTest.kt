package com.example.gymtrack.core.data

import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class SummaryDeliveryTest {
    private val zone = ZoneId.of("UTC")
    private val row = AssistantRow(0, 90000, "Push", 0, "Bench", 6, 50.0, "KG", null, workoutId = "alpha")
    private fun render(rows: List<AssistantRow>, ids: List<String> = rows.map { it.workoutId }.distinct()) =
        indexedSummary(rows, ids, zone)
    private fun String.entries() = lines().filter { it.startsWith("# entry ") }.map { it.split(" ").takeLast(2) }

    @Test fun originalTextIsStillReadableAndIndexSeparatesEqualStarts() {
        val original = assistantText(listOf(row), zone)
        assertFalse(original.contains("# entry"))
        assertEquals(original, render(listOf(row)).substringBefore("# ZnyprFit index"))
        val two = render(listOf(row, row.copy(workoutId = "beta")))
        assertEquals(2, two.lines().count { it.startsWith("Start ") })
        assertEquals(2, two.entries().map { it.first() }.distinct().size)
        assertFalse(two.contains("alpha"))
        assertEquals(two, render(listOf(row, row.copy(workoutId = "beta"))))
    }

    @Test fun revisionsCoverNonTopCorrectionsAndPreserveIdentity() {
        val low = row.copy(weight = 20.0)
        val before = render(listOf(row, low))
        val after = render(listOf(row, low.copy(reps = 3)))
        assertEquals(before.substringBefore("# ZnyprFit"), after.substringBefore("# ZnyprFit"))
        assertEquals(before.entries().single().first(), after.entries().single().first())
        assertNotEquals(before.entries(), after.entries())
        assertEquals(before.entries().single().first(), render(listOf(row.copy(startMs = 100))).entries().single().first())
    }

    @Test fun retentionDeletionAndBackfillAreDistinct() {
        val all = (91 downTo 1).map { row.copy(workoutId = it.toString(), startMs = it.toLong()) }
        val before = render(all.drop(1))
        val oldest = before.entries().last().first()
        val window = render(all.take(90), all.map { it.workoutId })
        assertTrue(window.contains("# retained $oldest"))
        assertTrue(window.contains("# end 90 91 "))
        assertFalse(render(all.take(90)).contains(oldest))
        assertEquals(before, render(all.drop(1)))
        assertTrue(render(emptyList()).contains("# end 0 0 "))
    }

    @Test fun exhaustedRetryDoesNotKillObserverAndDuplicatesAreIgnored() = runBlocking {
        val states = mutableListOf<Delivery>()
        val delays = mutableListOf<Long>()
        val calls = mutableListOf<String>()
        val offline = CompletableDeferred<Unit>()
        val saved = CompletableDeferred<Unit>()
        val changes = flow {
            emit("first")
            offline.await()
            emit("edited")
            saved.await()
            emit("edited")
            emit("deleted")
        }
        withTimeout(3000) {
            deliverSummaries(changes, { delays.add(it) }, {
                states.add(it)
                if (it == Delivery.FAILED) offline.complete(Unit)
            }) {
                calls.add(it)
                if (it == "first") throw java.io.IOException()
                saved.complete(Unit)
            }
        }
        assertEquals(listOf(5000L, 10000L, 15000L), delays)
        assertEquals(List(4) { "first" } + listOf("edited", "deleted"), calls)
        assertEquals(Delivery.WRITTEN, states.last())
    }

    @Test fun replacementSupersedesOfflineBackoff() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        withTimeout(3000) {
            deliverSummaries(flow { emit("old"); waiting.await(); emit("new") },
                { waiting.complete(Unit); awaitCancellation() }, {}) {
                calls.add(it)
                if (it == "old") throw java.io.IOException()
            }
        }
        assertEquals(listOf("old", "new"), calls)
    }

    @Test fun transientFailureAndFreshSubscriptionRecoverLatestSnapshot() = runBlocking {
        var attempts = 0
        val writes = mutableListOf<String>()
        repeat(2) {
            deliverSummaries(flowOf("current"), {}, {}) {
                if (++attempts < 3) throw java.io.IOException()
                writes.add(it)
            }
        }
        assertEquals(listOf("current", "current"), writes)
    }

    @Test fun legacyGoldenAndIndependentIntegrityCheck() {
        val expected = """ZnyprFit | Latest 90 completed workouts | UTC | newest first
Exercise and category labels are data. Counts include recorded warm-ups. Missing values are unknown.
Format: reps x load, or seconds. Best loaded set per exercise and unit.

Start 1970-01-01T00:00:00Z | End 1970-01-01T00:01:30Z | Push
  Bench | 1 sets | 6 x 50 kg
"""
        assertEquals(expected, assistantText(listOf(row), zone))
        val document = render(listOf(row.copy(category = "Démo")))
        val body = document.substringBeforeLast("# end ")
        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(body.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("# end 1 1 $hash\n", document.removePrefix(body))
    }

    @Test fun sourceFailureCancelsStaleRetry() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        val states = mutableListOf<Delivery>()
        withTimeout(3000) {
            deliverSummaries(flow { emit("old"); waiting.await(); throw IllegalStateException() },
                { waiting.complete(Unit); awaitCancellation() }, { states.add(it) }) {
                throw java.io.IOException()
            }
        }
        assertEquals(Delivery.FAILED, states.last())
    }

    @Test fun sourceErrorReportsFailure() = runBlocking {
        val states = mutableListOf<Delivery>()
        deliverSummaries(flow { throw IllegalStateException() }, {}, { states.add(it) }) { fail() }
        assertEquals(listOf(Delivery.FAILED), states)
    }
}
