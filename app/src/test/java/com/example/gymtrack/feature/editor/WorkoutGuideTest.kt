package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.data.WeightUnit
import com.example.gymtrack.core.muscle.Muscle
import com.example.gymtrack.core.util.parseNoteRowMetadata
import com.example.gymtrack.feature.suggest.*
import org.junit.Assert.*
import org.junit.Test

class WorkoutGuideTest {
    @Test fun notificationEndWaitsForExplicitLogAndEffortSurvivesReopen() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Bench Press")
        d.state.toggleSetClock(commitFilled = false)
        d.type(1, "8x 50")
        d.advance(35)
        d.state.toggleSetClock(commitFilled = false)
        assertEquals(35000L, d.state.pendingTiming?.workMillis)
        assertFalse(d.state.hasLoggedSet)
        d.advance(15)
        d.state.onKeypadNext()
        d.state.rate(d.state.latestSetId!!, com.example.gymtrack.core.util.Effort.HARD)
        val again = NoteEditorDriver(d.lastSave.toNoteLine(), d.now)
        assertEquals(com.example.gymtrack.core.util.Effort.HARD, again.state.effort(again.state.latestSetId))
        assertEquals(35000L, parseNoteRowMetadata(d.lastSave.rowMetadata)[1].timing?.workMillis)
    }

    @Test fun replacingAnUnusedSetupChangesBothHeaderAndOpenRowSide() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Leg Press")
        d.state.chooseMovement("Leg Extension", com.example.gymtrack.core.data.ExerciseFlag.UNILATERAL)
        d.typeAndEnter(1, "8x 40")
        val rows = parseNoteRowMetadata(d.lastSave.rowMetadata)
        assertTrue(rows.take(2).all { it.flag == com.example.gymtrack.core.data.ExerciseFlag.UNILATERAL })
    }

    @Test fun `swapping unstarted exercise leaves logged blocks intact`() {
        val d = NoteEditorDriver()
        assertTrue(d.state.chooseMovement("Leg Press"))
        assertTrue(d.state.chooseMovement("Hack Squat"))
        assertEquals(listOf("Hack Squat", ""), d.texts)
        d.type(1, "8x 50")
        assertFalse(d.state.chooseMovement("Squat"))
        d.enter(1)
        assertTrue(d.state.chooseMovement("Seated Leg Curl"))
        assertEquals("Hack Squat", d.texts.first())
        assertEquals(listOf("", "Seated Leg Curl", ""), d.texts.takeLast(3))
        assertEquals(d.state.lines.last().id, d.state.keypadRowId)
    }

    @Test fun `measured rest excludes work and typing even across reopen`() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Bench Press")
        d.state.toggleSetClock()
        d.advance(30)
        d.state.toggleSetClock()
        d.advance(10)
        d.typeAndEnter(1, "6x 50")
        d.advance(80)
        d.state.toggleSetClock()
        val r = NoteEditorDriver(d.lastSave.toNoteLine(), d.now)
        r.state.restoreKeypadOnOpen(true)
        assertNotNull(r.state.pendingTiming)
        r.advance(32)
        r.type(2, "6x 50")
        r.state.toggleSetClock()
        val meta = parseNoteRowMetadata(r.lastSave.rowMetadata)
        assertEquals(30000L, meta[1].timing?.workMillis)
        assertNull(meta[1].timing?.restMillis)
        assertEquals(90000L, meta[2].timing?.restMillis)
        assertEquals(32000L, meta[2].timing?.workMillis)
        assertEquals("1'30", restLabel(r.texts[2]))
        assertEquals("2'30''", meta[2].absoluteTime)
        // The display rounds to five seconds. The next rest uses the precise end.
        val again = NoteEditorDriver(r.lastSave.toNoteLine(), r.now)
        again.state.restoreKeypadOnOpen(true)
        again.advance(10)
        again.state.toggleSetClock()
        assertEquals(10000L, again.state.pendingTiming?.restMillis)
        val deleted = r.state.deleteSetRow(2)!!
        r.state.undoDelete(deleted)
        assertEquals(meta, parseNoteRowMetadata(r.lastSave.rowMetadata))
    }

    @Test fun `cancelling timer preserves the draft and prevents phantom timing`() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Bench Press")
        d.state.toggleSetClock()
        d.state.onKeypadNext()
        assertEquals(1, d.lastIndex)
        d.type(1, "6x 50")
        d.state.cancelSetClock()
        d.state.onKeypadNext()
        assertNull(parseNoteRowMetadata(d.lastSave.rowMetadata)[1].timing)
        assertTrue(d.texts[1].contains("6x 50"))
    }

    @Test fun `all offered names have muscle mappings`() {
        val data = GuideContext()
        assertEquals(emptyList<String>(), movementNames.filter { data.movement(it).targets == null })
    }

    @Test fun `live volume excludes ramp sets and credits secondary at half`() {
        val live = countWorkingSets(listOf("Leg Press" to listOf("8x 30", "8x 120", "6x 120")), WeightUnit.KG, GuideContext())
        assertEquals(2f, live.counts[Muscle.QUADS])
        assertEquals(1f, live.counts[Muscle.GLUTE_MAX])
    }

    @Test fun `same set requires three distinct workouts and same unit`() {
        val sessions = (1L..3L).map { PastSession(it, listOf(PastSet(6, 50.0, LoadUnit.KG))) }
        assertTrue(repeatedFirstSet(sessions))
        assertFalse(repeatedFirstSet(List(3) { sessions.first() }))
        assertFalse(repeatedFirstSet(sessions.take(2) + PastSession(3, listOf(PastSet(6, 50.0, LoadUnit.LB)))))
        val history = SuggestionHistory(mapOf("Leg Press" to sessions))
        val ranked = rankMovements("Legs", GuideContext(), LiveLoad(emptyMap(), emptyList(), emptySet()), history, TrainingGoal.NONE, null)
        assertEquals("Leg Press", ranked.first().name)
        assertEquals("Hack Squat", ranked[1].name)
    }
}
