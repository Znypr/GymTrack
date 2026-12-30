package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.data.ExerciseFlag
import com.example.gymtrack.core.util.ExerciseAttachment.*
import com.example.gymtrack.core.util.WorkoutParser
import com.example.gymtrack.feature.suggest.*
import org.junit.Assert.*
import org.junit.Test

class AttachmentOptionsTest {
    private fun parse(title: String) = WorkoutParser().parseWorkout("$title\n      8x 25").single()

    @Test fun allChoicesSurviveParsingAndRetainMuscleMapping() {
        for (name in listOf("Triceps Pushdown", "Lat Pulldown", "Cable Row", "Face Pull", "Biceps Curl", "Overhead Triceps Extension")) {
            val options = requireNotNull(attachmentOptions(name)) { name }
            val keys = options.choices.map {
                val title = options.heading(it)
                val parsed = parse(title)
                assertEquals(title, it, parsed.exerciseIdentity.attachment)
                assertEquals(title, it, attachmentOptions(title)?.current)
                assertEquals(title, options.base, attachmentOptions(title)?.base)
                assertNotNull(title, GuideContext().movement(title).targets)
                setupKey(parsed, title)
            }
            assertEquals(name, keys.size, keys.distinct().size)
        }
    }

    @Test fun straightBarRowDoesNotBecomeATBarRow() {
        assertEquals("Row", parse("Cable Row Straight bar").exerciseIdentity.canonicalName)
        assertEquals("T-Bar Row", parse("T-Bar Row").exerciseIdentity.canonicalName)
        assertNull(parse("T-Bar Row").exerciseIdentity.attachment)
    }

    @Test fun matchingKeepsBrandsAndAttachmentsSeparate() {
        val title = "Cable Row Prime Rope"
        val options = attachmentOptions(title)!!
        assertEquals("Cable Row Prime V-bar", options.heading(V_BAR))
        val sessions = listOf(PastSession(10L, listOf(PastSet(8, 25.0, LoadUnit.KG))))
        val flag = ExerciseFlag.BILATERAL
        val history = SuggestionHistory(emptyMap(), listOf(Setup(title, flag, "Row", setupKey(parse(title), title), sessions)))
        assertEquals(sessions, history.matching("Rope Cable Row Prime", flag))
        assertTrue(history.matching(options.heading(V_BAR), flag).isEmpty())
        assertTrue(history.matching("Cable Row Rope", flag).isEmpty())
        assertTrue(history.matching(title, ExerciseFlag.UNILATERAL).isEmpty())
        for (other in listOf("Dumbbell Biceps Curl", "Barbell Row", "Leg Press", "Machine Row")) assertNull(attachmentOptions(other))
    }

    @Test fun switchingAfterLoggingPreservesTheFirstAttachmentOnReopen() {
        val d = NoteEditorDriver()
        val options = attachmentOptions("Triceps Pushdown")!!
        d.state.chooseMovement(options.heading(ROPE))
        d.typeAndEnter(1, "8x 25")
        assertTrue(d.state.chooseMovement(options.heading(STRAIGHT_BAR)))
        d.typeAndEnter(d.texts.lastIndex, "10x 30")
        val again = NoteEditorDriver(d.lastSave.toNoteLine(), d.now)
        assertEquals(listOf(ROPE, STRAIGHT_BAR), WorkoutParser().parseWorkout(again.texts.joinToString("\n")).map { it.exerciseIdentity.attachment })
    }
}
