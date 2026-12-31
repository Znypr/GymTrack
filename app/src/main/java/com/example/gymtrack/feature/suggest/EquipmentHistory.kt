package com.example.gymtrack.feature.suggest

import com.example.gymtrack.core.data.*
import com.example.gymtrack.core.util.*

internal data class Setup(
    val title: String, val flag: ExerciseFlag, val base: String, val key: String,
    val sessions: List<PastSession>,
    val recordedNames: Set<String> = setOf(title),
) {
    val label: String get() = title + if (flag == ExerciseFlag.UNILATERAL) " · L/R" else ""
    fun affinity(category: String?, slot: Int): Int {
        if (category.isNullOrBlank()) return 0
        return sessions.take(6).filter { it.category.equals(category, true) }.sumOf {
            4 + (6 - kotlin.math.abs(slot - it.order) * 2).coerceAtLeast(0)
        }
    }
}

internal fun setupKey(set: ParsedSetDTO, title: String): String {
    val angle = Regex("""\b(incline|decline|flat|seated|standing|lying|wide|narrow|close|reverse|medium|og|ug|neutral)\b""")
        .findAll(title.withoutGear().lowercase()).map { it.value }.distinct().sorted().joinToString("-")
    val identity = set.exerciseIdentity
    val qualifier = when (identity.canonicalName) {
        "Seated Leg Curl", "Kneeling Leg Curl", "Lying Leg Curl" -> ""
        else -> angle
    }
    return identity.strictComparisonKey + ":" + qualifier
}

/** Use the exact note heading and the stored load unit, even if the user's default has changed. */
internal class EquipmentHistoryBuilder(rows: List<SetEntity>) {
    private val byWorkout = rows.groupBy { it.workoutId }
    private val setups = linkedMapOf<String, Setup>()
    fun add(note: NoteLine, parsed: List<ParsedSetDTO>) {
        val stored = byWorkout[note.timestamp] ?: return
        if (parsed.size != stored.size || parsed.indices.any {
                val row = stored[it]
                row.reps != parsed[it].reps || row.weight != parsed[it].weight
            }) return
        val titles = parseNoteText(note.text, note.rowMetadata).first
        parsed.indices.groupBy { parsed[it].headerIndex to parsed[it].exerciseIdentity.strictComparisonKey }
            .entries.forEachIndexed { order, (block, indices) ->
            val header = block.first
            if (header == null) return@forEachIndexed
            val title = titles.getOrNull(header)?.trim()?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            val first = parsed[indices.first()]
            val key = setupKey(first, title)
            val work = indices.mapNotNull { i ->
                val row = stored[i]
                if (row.setType != "WORKING" || row.reps <= 0 || parsed[i].durationSeconds != null) return@mapNotNull null
                PastSet(parsed[i].firstRepSegment ?: row.reps, row.weight.toString().toDouble(), LoadUnit.fromLabel(row.weightUnit) ?: return@mapNotNull null, parsed[i].effort)
            }
            if (work.isEmpty()) return@forEachIndexed
            val side = if (first.exerciseIdentity.sideMode == ExerciseSideMode.UNILATERAL) ExerciseFlag.UNILATERAL else ExerciseFlag.BILATERAL
            val old = setups[key] ?: Setup(title, side, first.exerciseIdentity.canonicalName, key, emptyList())
            if (old.sessions.size >= 8 || old.sessions.lastOrNull()?.workoutId == note.timestamp) return@forEachIndexed
            setups[key] = old.copy(recordedNames = old.recordedNames + title, sessions = old.sessions + PastSession(note.timestamp, work, note.categoryName, order))
        }
    }
    fun build() = SuggestionHistory(emptyMap(), setups.values.toList())
}

internal fun comparableSessions(history: List<PastSession>, slot: Int): List<PastSession> {
    val nearby = history.filter { kotlin.math.abs(it.order - slot) <= 1 }
    return nearby.ifEmpty { history }
}

internal fun stalled(sessions: List<PastSession>): Boolean {
    val recent = sessions.take(3)
    if (recent.size < 3 || recent.distinctBy { it.workoutId }.size < 3 ||
        recent.maxOf { it.order } - recent.minOf { it.order } > 1) return false
    val n = recent.minOf { it.sets.size }
    if (n < 2) return false
    val work = recent.map { it.sets.take(n) }
    val first = work[0][0]
    if (first.load <= 0 || work.flatten().any { it.load != first.load || it.unit != first.unit }) return false
    val totals = work.map { group -> group.sumOf { it.reps } }
    return totals[0] <= totals[1] && totals[1] <= totals[2]
}

/** Keep the engine's unit, outlier and warm-up checks. Only adapt a supported suggestion. */
internal fun adaptiveSuggestion(
    sessions: List<PastSession>, today: List<TodaySet>, goal: TrainingGoal, kind: ExerciseKind,
    rest: Int?, feedback: Effort?, slot: Int? = null, measuredRest: Int? = null,
): ExerciseSuggestion {
    val original = SuggestionEngine.suggest(sessions, today, goal, kind, rest)
    val next = original.next ?: return original
    val prior = sessions.first().sets
    val basis = next.basis
    val same = sessions.take(3).mapNotNull { it.sets.getOrNull(next.setNumber - 1) }
        .filter { it.unit == basis.unit && it.load == basis.load }
    val previous = today.lastOrNull()
    val expected = prior.getOrNull(next.setNumber - 2)
    val lostReps = expected != null && previous != null && previous.unit == expected.unit &&
        previous.load == expected.load && (previous.reps ?: 0) <= expected.reps - 2
    val effort = feedback ?: basis.effort
    val hold = next.copy(load = basis.load, reps = basis.reps, kind = SetSuggestionKind.REPEAT)
    fun explain(set: SetSuggestion, text: String) = original.copy(next = set,
        warmUp = if (set.load == next.load) original.warmUp else emptyList(), coachingReason = text)
    if (lostReps || effort == Effort.HARD) {
        return explain(hold.copy(reps = if (lostReps) (basis.reps - 1).coerceAtLeast(1) else basis.reps),
            if (lostReps) "Reps dropped at the same load today. Keep the weight and allow an easier target."
            else "You marked this effort hard. Hold the load.")
    }
    if (slot != null && kotlin.math.abs(slot - sessions.first().order) > 1) {
        return explain(hold, "Different exercise order today. Use the previous load as a reference without increasing it.")
    }
    if (rest != null && measuredRest != null && rest >= 30 && measuredRest < rest / 2) {
        return explain(hold, "Shorter measured rest than usual. Hold the load and take your time.")
    }
    if (next.kind == SetSuggestionKind.PROGRESS && slot != null) {
        val loads = sessions.flatMap { it.sets }.filter { it.unit == basis.unit && it.load > 0 }
            .map { it.load }.distinct().sorted()
        val supported = loads.zipWithNext().any { (lo, hi) -> kotlin.math.abs(hi - lo - next.step) < 0.001 }
        if (!supported && next.load !in loads) {
            return explain(hold, "No matching weight step recorded on this setup. Repeat before increasing.")
        }
    }
    if (next.kind == SetSuggestionKind.PROGRESS && (sessions.distinctBy { it.workoutId }.size < 2 || prior.size < 2 ||
        next.step > basis.load * 0.1 || previous?.let { it.unit != basis.unit || it.load != next.load } == true)) {
        return explain(hold, "Repeat this load until there is more consistent evidence for an increase.")
    }
    if (next.kind == SetSuggestionKind.PROGRESS) return original
    if (next.setNumber == 1 && same.size >= 2 && basis.reps in 2..18 &&
        (effort == Effort.EASY || (!stalled(sessions) && same.first().reps >= same[1].reps && basis.reps < next.repTop))) {
        return explain(hold.copy(reps = basis.reps + 1), "Try one more rep at the same load if it feels comfortable.")
    }
    return explain(hold, if (stalled(sessions)) "Total reps have not risen in three comparable sessions. Coach has alternatives."
        else "Repeat the matching working set on this setup.")
}
