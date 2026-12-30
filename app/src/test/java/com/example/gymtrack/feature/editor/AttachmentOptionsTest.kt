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

    @Test fun personalGearIsIndependentOfTheMovementAndOtherGear() {
        for ((title, choice) in listOf("Lat Pulldown" to NARROW_NEUTRAL, "Cable Hip Abduction" to ANKLE_CUFF,
            "Lateral Raise" to WRIST_CUFF, "Triceps Pushdown" to LOOP_STRAP, "Cable Row" to LAT_BAR)) {
            val options = requireNotNull(attachmentOptions(title)) { title }
            assertTrue(choice in options.choices)
            val named = options.heading(choice, options.allowVersa, "Prime Bench Press")
            val set = parse(named)
            val plain = parse(options.heading(choice))
            assertEquals(choice, set.exerciseIdentity.attachment)
            assertEquals(options.allowVersa, set.exerciseIdentity.versaGrips)
            assertEquals("Prime Bench Press", set.exerciseIdentity.personalName)
            assertEquals(plain.exerciseIdentity.canonicalName, set.exerciseIdentity.canonicalName)
            assertEquals(plain.exerciseIdentity.brand, set.exerciseIdentity.brand)
            assertNotEquals(setupKey(set, named), setupKey(plain, title))
            assertEquals(named, attachmentOptions(named)!!.heading(choice))
        }
        for (title in listOf("Barbell Row", "Deadlift", "Machine Row")) {
            val options = requireNotNull(attachmentOptions(title)) { title }
            assertTrue(options.choices.isEmpty())
            assertTrue(options.allowVersa)
            assertNotEquals(parse(title).exerciseIdentity.strictComparisonKey,
                parse(options.heading(UNKNOWN, true)).exerciseIdentity.strictComparisonKey)
        }
    }

    @Test fun independentHardwareSurvivesGearChangesAndKeepsSeparateHistory() {
        val independent = machineCatalog.filter { it.drive != null }
        assertEquals(5, independent.size)
        for (m in independent) {
            assertTrue(machineMatches(m.title, "unilateral"))
            assertEquals(ExerciseFlag.UNILATERAL, defaultMachineFlag(m.title))
            val plain = m.title.substringBefore(" [")
            val set = parse(m.title)
            assertEquals(m.drive, set.exerciseIdentity.machineDrive)
            assertNotEquals(setupKey(set, m.title), setupKey(parse(plain), plain))
            if ("Leg" !in m.movement) {
                val options = requireNotNull(attachmentOptions(m.title))
                val next = options.heading(options.choices.firstOrNull() ?: UNKNOWN, true)
                assertEquals(m.drive, parse(next).exerciseIdentity.machineDrive)
                assertEquals(m.title, attachmentOptions(next)!!.heading(UNKNOWN, false))
            }
        }
    }

    @Test fun catalogCoversAliasesAndSeparatesHamstringPositions() {
        val missing = machineCatalog.filter { GuideContext().movement(it.title).targets == null }
        assertEquals(setOf("Chest Press"), missing.map { it.movement }.toSet())
        for (machine in machineCatalog) {
            assertEquals(machine.title, machine.brand, parse(machine.title).exerciseIdentity.brand)
        }
        assertEquals(machineCatalog.size, machineCatalog.distinctBy { it.title }.size)
        for ((old, index) in listOf("kneeling hamstrings hs", "laying hamstrings hs", "seated hamstrings cy", "rowing prime", "latpulldown prime").mapIndexed { i, n -> n to i }) {
            val current = machineCatalog[index].title
            assertEquals(old, setupKey(parse(old), old), setupKey(parse(current), current))
        }
        assertEquals(3, listOf("Kneeling", "Lying", "Seated").map { parse("$it Leg Curl Hammer Strength").exerciseIdentity.strictComparisonKey }.distinct().size)
        assertTrue(machineMatches(machineCatalog.first().title, "kneeling hamstrings hs"))
    }

    @Test fun fixedPulldownAllowsGripAndStrapsTogetherWithoutPretendingItIsACableTower() {
        val options = attachmentOptions("Lat Pulldown Prime")!!
        assertEquals(listOf(NARROW_NEUTRAL), options.choices)
        val name = options.heading(NARROW_NEUTRAL, true)
        val id = parse(name).exerciseIdentity
        assertEquals("Prime", id.brand)
        assertTrue(id.versaGrips)
        assertEquals(NARROW_NEUTRAL, id.attachment)
        assertEquals("Lat Pulldown Prime", attachmentOptions(name)!!.heading(UNKNOWN, false))
    }

    @Test fun straightBarRowDoesNotBecomeATBarRow() {
        assertEquals("Row", parse("Cable Row Straight bar").exerciseIdentity.canonicalName)
        assertEquals("T-Bar Row", parse("T-Bar Row").exerciseIdentity.canonicalName)
        assertNull(parse("T-Bar Row").exerciseIdentity.attachment)
    }

    @Test fun matchingKeepsBrandsAndAttachmentsSeparate() {
        val title = "Cable Row Prime Rope"
        val options = requireNotNull(attachmentOptions(title)) { title }
        assertEquals("Cable Row Prime V-bar", options.heading(V_BAR))
        val sessions = listOf(PastSession(10L, listOf(PastSet(8, 25.0, LoadUnit.KG))))
        val flag = ExerciseFlag.BILATERAL
        val history = SuggestionHistory(emptyMap(), listOf(Setup(title, flag, "Row", setupKey(parse(title), title), sessions)))
        assertEquals(sessions, history.matching("Rope Cable Row Prime", flag))
        assertTrue(history.matching(options.heading(V_BAR), flag).isEmpty())
        assertTrue(history.matching("Cable Row Rope", flag).isEmpty())
        assertTrue(history.matching(title, ExerciseFlag.UNILATERAL).isEmpty())
        for (other in listOf("Dumbbell Biceps Curl", "Leg Press")) assertNull(attachmentOptions(other))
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
