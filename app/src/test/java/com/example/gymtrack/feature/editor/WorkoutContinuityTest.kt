package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.data.NoteLine
import com.example.gymtrack.feature.history.*
import com.example.gymtrack.feature.suggest.*
import org.junit.Assert.*
import org.junit.Test

class WorkoutContinuityTest {
    @Test fun splitWithSharedBoundaryDoesNotRemoveAnything() {
        val first = NoteLine("", "Row\n      8x 30\n\n\nPulldown\n      9x 40\n      9x 40", 1000, "Pull")
        val second = NoteLine("", "Cable Row\n      9x 40\n      9x 40\n      8x 45", 1000 + 30 * 60000L, "Pull")
        assertTrue(nearbySessions(first, second, 25))
        assertFalse(nearbySessions(first, second.copy(categoryName = "Legs"), 25))
        assertFalse(nearbySessions(first, second.copy(timestamp = 120 * 60000L), 25))
        val report = reviewPair(listOf(first, second))
        assertEquals(2, report.overlap)
        assertEquals(listOf(3, 3), report.counts)
    }

    @Test fun doubleEnterAndRapidCarriedWeightRequireIntent() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Row")
        d.type(1, "8x 40")
        d.state.submitKeypad()
        d.state.submitKeypad()
        assertEquals(2, d.lastIndex)
        d.advance(2)
        d.type(2, "8x")
        d.state.submitKeypad()
        assertNotNull(d.state.duplicateCandidate)
        d.state.resolveDuplicate(false)
        assertEquals("", d.texts[2])
        d.type(2, "8x 40")
        d.state.submitKeypad()
        d.state.resolveDuplicate(true)
        assertEquals(3, d.lastIndex)
        d.advance(75)
        d.type(3, "8x 40")
        d.state.submitKeypad()
        assertEquals(4, d.lastIndex)
    }

    @Test fun transitionIsNotMeasuredRest() {
        val d = NoteEditorDriver()
        d.state.chooseMovement("Row")
        d.state.toggleSetClock()
        d.advance(30)
        d.typeAndEnter(1, "8x 40")
        d.state.chooseMovement("Lat Pulldown")
        d.advance(90)
        d.state.toggleSetClock()
        assertNull(d.state.pendingTiming!!.restMillis)
    }

    @Test fun groupedRepsCountForVolumeButDoNotSetAStraightSetTarget() {
        val parsed = com.example.gymtrack.core.util.WorkoutParser().parseWorkout("Row\n      8+3+2x 40").single()
        assertEquals(13, parsed.reps)
        assertEquals(8, parsed.firstRepSegment)
        val shown = setRowDisplay("8+3+2x 40", emptyList(), com.example.gymtrack.core.data.WeightUnit.KG)
        assertEquals(8, todaySet(shown, LoadUnit.KG).reps)
    }

    @Test fun quickManualLogsDoNotTeachShortRests() {
        val inputs = listOf(0, 2, 102).map {
            com.example.gymtrack.core.data.SetTypeInput("Row", 40.0, 8, offsetSeconds = it)
        }
        val results = com.example.gymtrack.core.data.SetTypeInference.classify(inputs)
        assertEquals(listOf(null, null, 100), results.map { it.restSeconds })
    }

    @Test fun equipmentStepsRequireRecordedEvidence() {
        val sets = listOf(PastSet(8, 40.0, LoadUnit.KG), PastSet(8, 40.0, LoadUnit.KG))
        val prior = listOf(PastSession(2, sets), PastSession(1, sets))
        fun next(history: List<PastSession>) = adaptiveSuggestion(history, emptyList(),
            TrainingGoal.NONE, ExerciseKind.COMPOUND, null, null, slot = 0).next!!
        assertEquals(40.0, next(prior).load, 0.0)
        val evidence = PastSession(0, listOf(PastSet(7, 37.5, LoadUnit.KG)))
        assertEquals(42.5, next(prior + evidence).load, 0.0)
    }

    @Test fun placementAndMeasuredRestChangeAdvice() {
        val sets = listOf(PastSet(8, 40.0, LoadUnit.KG), PastSet(8, 40.0, LoadUnit.KG))
        val history = listOf(PastSession(3, sets, order = 5), PastSession(2, sets), PastSession(1, sets))
        assertFalse(stalled(history))
        assertEquals(2, comparableSessions(history, 0).size)
        fun hint(slot: Int, rest: Int?) = adaptiveSuggestion(history.take(1), emptyList(),
            TrainingGoal.NONE, ExerciseKind.COMPOUND, 100, null, slot, rest).coachingReason.orEmpty()
        assertTrue(hint(0, null).contains("order"))
        assertTrue(hint(5, 25).contains("rest"))
    }
}
