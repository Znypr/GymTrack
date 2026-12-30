package com.example.gymtrack.feature.suggest

import com.example.gymtrack.core.data.*
import com.example.gymtrack.core.util.*
import org.junit.Assert.*
import org.junit.Test

class AdaptiveCoachTest {
    private val kg = LoadUnit.KG
    private fun session(day: Long, vararg reps: Int) = PastSession(day, reps.map { PastSet(it, 50.0, kg) })
    private fun coach(history: List<PastSession>, today: List<TodaySet> = emptyList(), effort: Effort? = null) =
        adaptiveSuggestion(history, today, TrainingGoal.NONE, ExerciseKind.COMPOUND, null, effort).next!!

    @Test fun noIncreaseFromOneSessionOrAHardSet() {
        val history = listOf(session(2, 8, 8), session(1, 8, 7))
        assertEquals(50.0, coach(history.take(1)).load, 0.0)
        assertEquals(50.0, coach(history, effort = Effort.HARD).load, 0.0)
        assertEquals(SetSuggestionKind.PROGRESS, coach(history).kind)
    }

    @Test fun repDropChangesTheNextTargetWithoutFeedback() {
        val next = coach(listOf(session(2, 10, 9), session(1, 10, 8)), listOf(TodaySet(7, 50.0, kg)))
        assertEquals(8, next.reps)
        assertEquals(50.0, next.load, 0.0)
    }

    @Test fun stableFirstSetAloneIsNotAStall() {
        assertFalse(stalled(listOf(session(3, 10, 9), session(2, 10, 8), session(1, 10, 7))))
        assertTrue(stalled(listOf(session(3, 10, 7), session(2, 10, 8), session(1, 10, 8))))
    }

    @Test fun setsKeepTheirOwnSideBrandUnitAndEffortEvenWithAStaleHeader() {
        val variants = listOf("rear delts hs", "rear delts cable matrix", "rear delts hs")
        val rows = variants.indices.map { i ->
            SetEntity(workoutId = i.toLong(), exerciseId = 1, weight = 40f + i, reps = 8,
                isUnilateral = i == 2, weightUnit = "LB")
        }
        val builder = EquipmentHistoryBuilder(rows)
        variants.forEachIndexed { i, title ->
            val flag = if (i == 2) ExerciseFlag.UNILATERAL else ExerciseFlag.BILATERAL
            val meta = buildNoteRowMetadata(listOf("1s", "2s"), listOf(ExerciseFlag.BILATERAL, flag),
                efforts = listOf(null, Effort.STEADY))
            val n = NoteLine("", title + "\n      8x " + (40 + i), i.toLong(), rowMetadata = meta)
            builder.add(n, WorkoutParser().parseWorkout(n.text, rowMetadata = meta))
        }
        val history = builder.build()
        assertEquals(3, history.exerciseCount)
        assertEquals(40.0, history.forExercise(variants.first()).single().sets.single().load, 0.0)
        assertEquals(PastSet(8, 42.0, LoadUnit.LB, Effort.STEADY),
            history.matching(variants.first(), ExerciseFlag.UNILATERAL).single().sets.single())
        assertTrue(history.forExercise("rear delts cable cy").isEmpty())
    }

    @Test fun lateFinishAndEmptyHeadingDoNotInflateDuration() {
        val meta = buildNoteRowMetadata(listOf("5s", "3600s", "", "5400s"), emptyList())
        val text = "Row\n      8x 50\n\nCurl"
        assertEquals(3600, noteWorkoutDuration(text, meta, 0, 10_000_000L)?.seconds)
        assertEquals(3630, noteWorkoutDuration(text, meta, 0, 3_630_000L)?.seconds)
    }
}
