package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.data.SetType
import com.example.gymtrack.core.data.SetTypeInference
import com.example.gymtrack.core.data.SetTypeInput
import com.example.gymtrack.core.data.WeightUnit
import com.example.gymtrack.core.muscle.*
import com.example.gymtrack.feature.suggest.*

internal data class Movement(val name: String, val targets: MuscleMapping?, val setup: Setup? = null) {
    val label: String get() = setup?.label ?: name
}
internal data class GuideContext(
    val week: WeeklyMuscleSummary? = null,
    val mappings: Map<String, MuscleMapping> = emptyMap(),
) {
    fun movement(name: String): Movement = Movement(
        name, mappings[name.lowercase()] ?: MuscleMappingSeed.lookup(name)?.let { MuscleMapping.fromSeed(it) },
    )
}

// Stable input names for the parser. Longer seed descriptions also contain aliases and citations.
internal val movementNames = listOf(
    "Bench Press", "Dumbbell Bench Press", "Incline Bench Press", "Decline Bench Press",
    "Overhead Press", "Push-up", "Dip", "Chest Fly", "Lateral Raise", "Reverse Fly", "Face Pull",
    "Shrug", "Lat Pulldown", "Pull-up", "Chin-up", "Barbell Row", "Cable Row", "Deadlift",
    "Romanian Deadlift", "Back Extension", "Squat", "Front Squat", "Leg Press", "Hack Squat",
    "Bulgarian Split Squat", "Lunge", "Leg Extension", "Lying Leg Curl", "Seated Leg Curl",
    "Hip Thrust", "Glute Bridge", "Hip Abduction", "Hip Adduction", "Standing Calf Raise",
    "Seated Calf Raise", "Tibialis Raise", "Biceps Curl", "Hammer Curl", "Preacher Curl",
    "Triceps Pushdown", "Overhead Triceps Extension", "Skull Crusher", "Wrist Curl",
    "Wrist Extension", "Crunch", "Hanging Leg Raise", "Plank", "Russian Twist",
    "Cable Hip Abduction", "Cable Hip Adduction", "Cable Leg Curl",
)

internal fun repeatedFirstSet(sessions: List<PastSession>): Boolean {
    val recent = sessions.distinctBy { it.workoutId }.take(3)
    val first = recent.firstOrNull()?.sets?.firstOrNull() ?: return false
    return first.reps > 0 && recent.size == 3 && recent.all { it.sets.firstOrNull() == first }
}

internal data class LiveLoad(
    val counts: Map<Muscle, Float>,
    val exercises: List<String>,
    val unknown: Set<String>,
)

internal fun countWorkingSets(blocks: List<Pair<String, List<String>>>, unit: WeightUnit, data: GuideContext): LiveLoad {
    val counts = mutableMapOf<Muscle, Float>()
    val unknown = mutableSetOf<String>()
    val names = mutableListOf<String>()
    for ((name, rows) in blocks) {
        if (rows.isEmpty()) continue
        val inputs = rows.mapIndexedNotNull { i, text ->
            val display = setRowDisplay(text, rows.subList(0, i), unit)
            if (display.freeText != null) return@mapIndexedNotNull null
            val load = display.weight?.replace(',', '.')?.toDoubleOrNull()
            val lb = display.unit?.equals("lb", true) ?: (unit == WeightUnit.LB)
            SetTypeInput(name, load?.times(if (lb) 0.45359237 else 1.0), display.reps?.substringBefore('+')?.toIntOrNull() ?: 0, display.seconds != null)
        }
        val working = SetTypeInference.classify(inputs).count { it.type == SetType.WORKING }
        if (working == 0) continue
        names.add(name)
        val shares = data.movement(name).targets?.shares
        if (shares == null) unknown.add(name)
        shares?.forEach { (m, fraction) -> counts[m] = counts.getOrDefault(m, 0f) + fraction * working }
    }
    return LiveLoad(counts, names, unknown)
}

internal fun rankMovements(
    category: String?, data: GuideContext, live: LiveLoad, history: SuggestionHistory, goal: TrainingGoal,
    current: String?,
): List<Movement> {
    val preferred = when (category?.lowercase()) {
        "push" -> listOf(1, 2, 3, 5, 6, 8, 9, 40, 41, 4, 7, 42)
        "pull" -> listOf(17, 16, 13, 14, 15, 10, 11, 12, 37, 38, 39)
        "legs", "leg", "lower", "lower body" -> listOf(23, 24, 21, 29, 34, 19, 30) + (18..36)
        "core", "abs" -> listOf(45, 46, 47, 48)
        else -> emptyList()
    }.map { movementNames[it - 1] }
    val range = GoalPolicy.of(goal)?.weeklySetsPerMuscle
    val custom = history.setups.map { setup ->
        val mapped = data.movement(setup.title)
        mapped.copy(targets = mapped.targets ?: data.movement(setup.base).targets, setup = setup)
    }
    val candidates = custom + (preferred + history.exerciseNames + movementNames).distinctBy { it.lowercase() }
        .filterNot { name -> custom.any { it.name.equals(name, true) } }.map { data.movement(it) }
    // Compute scores once per candidate, never on a keypad stroke or timer tick.
    return candidates.map { item ->
        val name = item.name
        val muscles = item.targets?.primary.orEmpty()
        val sessions = item.setup?.sessions ?: history.forExercise(name)
        val affinity = item.setup?.affinity(category, live.exercises.size) ?: 0
        var score = if (name in preferred || affinity > 0) 50 else 0
        score += affinity
        if (stalled(comparableSessions(sessions, live.exercises.size))) score -= 15
        if (muscles.isNotEmpty() && muscles.all { (live.counts[it] ?: 0f) >= 6f }) score -= 25
        if (sessions.isNotEmpty()) score += 12
        if (name.equals(current, true) && live.exercises.none { it.equals(name, true) }) score += 130
        if (live.exercises.any { done -> done.equals(name, true) || history.setups.any { setup ->
                setup.title.equals(done, true) && setup.base.equals(item.setup?.base ?: name, true)
            } }) score -= 150
        if (range != null && data.week != null) {
            val volumes = muscles.map { (data.week.muscles[it]?.effectiveSets ?: 0f) + live.counts.getOrDefault(it, 0f) }
            if (volumes.any { it >= range.last }) score -= 70
            else if (volumes.any { it < range.first } && live.exercises.isNotEmpty()) score += 9
        }
        item to score
    }.sortedByDescending { it.second }.map { it.first }
}
