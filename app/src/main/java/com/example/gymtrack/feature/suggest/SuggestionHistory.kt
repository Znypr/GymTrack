package com.example.gymtrack.feature.suggest

import com.example.gymtrack.core.data.ExerciseFlag
import com.example.gymtrack.core.util.WorkoutParser
import com.example.gymtrack.core.util.buildNoteRowMetadata

/*
 * The editor's in-memory history snapshot for suggestions (#308). Built once when the editor
 * opens, off the main thread; lookups are map reads (cached per typed name). Pure Kotlin: the
 * Room rows are converted by the caller through [parseSetsSummary].
 */

private val SUMMARY_SET = Regex("""^(\d+)x(?:\s+(\d+(?:\.\d+)?))?(?:\s+(kg|lb))?$""", RegexOption.IGNORE_CASE)

/**
 * `8x 80 · 8x 80 · 6x 80 lb` (the `exercise_recent.sets_summary` grammar) → working sets.
 * A set without a unit is in [defaultUnitOfRow] (the row's top-weight unit; the writer only
 * spells out `lb`). Any unreadable part makes the whole session empty: low confidence, no pill.
 */
fun parseSetsSummary(summary: String, defaultUnitOfRow: LoadUnit): List<PastSet> {
    if (summary.isBlank()) return emptyList()
    val parts = summary.split('·').map(String::trim).filter(String::isNotEmpty)
    val sets = parts.map { part ->
        val m = SUMMARY_SET.matchEntire(part) ?: return emptyList()
        PastSet(
            reps = m.groupValues[1].toInt(),
            load = m.groupValues[2].toDoubleOrNull() ?: 0.0,
            unit = LoadUnit.fromLabel(m.groupValues[3]) ?: if (m.groupValues[2].isEmpty()) defaultUnitOfRow else LoadUnit.KG,
        )
    }
    return sets
}

/**
 * Sessions per stored exercise name, newest first. [candidateNames] maps a typed name to the
 * stored names to try, in order (canonical name first, then the name as typed).
 */
class SuggestionHistory(
    private val byName: Map<String, List<PastSession>>,
    private val candidateNames: (String) -> List<String> = { listOf(it.trim()) },
) {
    private val byLowerName = byName.entries.associate { it.key.lowercase() to it.value }
    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<PastSession>>()

    internal var setups = emptyList<Setup>()
        private set
    internal constructor(names: Map<String, List<PastSession>>, variants: List<Setup>) : this(names) {
        setups = variants
    }
    internal val exerciseNames: Set<String> get() = byName.keys + setups.map { it.title }
    internal fun matching(title: String, flag: ExerciseFlag): List<PastSession> {
        if (setups.isEmpty()) return forExercise(title)
        val side = flag == ExerciseFlag.UNILATERAL
        return cache.getOrPut("$side:$title") {
            val exact = setups.firstOrNull { it.title.equals(title.trim(), true) && (it.flag == ExerciseFlag.UNILATERAL) == side }
            if (exact != null) return@getOrPut exact.sessions
            val meta = buildNoteRowMetadata(listOf("", ""), listOf(flag, flag))
            val parsed = WorkoutParser().parseWorkout("$title\n      1x 1", rowMetadata = meta).firstOrNull()
            parsed?.let { p -> setups.firstOrNull { it.key == setupKey(p, title) }?.sessions }.orEmpty()
        }
    }

    val exerciseCount: Int get() = byName.size + setups.size

    /** Sessions of the exercise typed as [typedName]; empty when there is no history. */
    fun forExercise(typedName: String): List<PastSession> {
        if (setups.isNotEmpty()) return matching(typedName, ExerciseFlag.BILATERAL)
        val key = typedName.trim()
        if (key.isEmpty()) return emptyList()
        return cache.getOrPut(key) {
            runCatching { candidateNames(key) }.getOrDefault(listOf(key))
                .firstNotNullOfOrNull { name -> byName[name] ?: byLowerName[name.lowercase()] }
                .orEmpty()
        }
    }

    companion object {
        val EMPTY = SuggestionHistory(emptyMap())
    }
}
