package com.example.gymtrack.feature.home

import com.example.gymtrack.core.data.NoteLine
import com.example.gymtrack.core.timer.NoteTimerState
import com.example.gymtrack.core.util.SetTiming
import com.example.gymtrack.core.util.buildNoteRowMetadata
import org.junit.Assert.*
import org.junit.Test

class AutoFinishTest {
    private val start = 1_800_000_000_000L
    private val timer = NoteTimerState(start, startedAtEpochMillis = start, isRunning = true)
    private fun note(text: String, vararg times: String, timings: List<SetTiming?> = emptyList()) =
        NoteLine("", text, start, rowMetadata = buildNoteRowMetadata(times.toList(), emptyList(), timings))

    @Test fun latestSetWinsOverRowOrderAndNewHeading() {
        val note = note("Press\n8x50\n6x50\n\nCurl", "0s", "130s", "40s", "", "160s")
        assertEquals(AutoFinish(start + 130000, start + 160000 + IDLE_FINISH_MS), note.autoFinish(timer))
    }

    @Test fun draftsAndIncompleteTimedSetsStayOpen() {
        assertNull(note("Press\n\nCurl", "10s", "", "20s").autoFinish(timer))
        assertNull(note("Press\n8x50\n6x", "0s", "80s", "").autoFinish(timer))
        assertNull(note("Press\n8x50\n", "0s", "80s", "",
            timings = listOf(null, null, SetTiming(start + 90000, null, null))).autoFinish(timer))
    }

    @Test fun pausedOrUnrelatedTimersCannotFinishAndResumeRestartsGracePeriod() {
        val note = note("Press\n8x50", "0s", "30s")
        assertNull(note.autoFinish(timer.copy(isRunning = false)))
        assertNull(note.autoFinish(timer.copy(activeNoteTimestamp = start + 1)))
        val resume = start + 7200000
        assertEquals(resume + IDLE_FINISH_MS, note.autoFinish(timer.copy(startedAtEpochMillis = resume))?.deadline)
    }

    @Test fun measuredEndAndFurtherEditsDoNotAddIdleTimeToDuration() {
        val end = start + 45000
        val note = note("Press\n8x50", "0s", "70s", timings = listOf(null, SetTiming(start, end, null)))
        assertEquals(end, note.autoFinish(timer)?.lastSet)
        assertEquals(end + 10 + IDLE_FINISH_MS, idleDeadline(end, start, end + 10))
    }
}
