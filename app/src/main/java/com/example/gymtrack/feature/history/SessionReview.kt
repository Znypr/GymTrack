package com.example.gymtrack.feature.history

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.example.gymtrack.core.data.NoteLine
import com.example.gymtrack.core.util.WorkoutParser
import com.example.gymtrack.feature.home.WorkoutRowFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun nearbySessions(first: NoteLine, second: NoteLine, minutes: Int?): Boolean {
    if (first.categoryName.isNullOrBlank() || !first.categoryName.equals(second.categoryName, true)) return false
    val gap = second.timestamp - first.timestamp
    return gap in 1..(240 * 60_000L) && gap - (minutes ?: 0) * 60_000L in -60_000L..(60 * 60_000L)
}

internal data class Review(val counts: List<Int>, val overlap: Int, val blocks: List<String>)

internal fun reviewPair(pair: List<NoteLine>): Review {
    val parsed = pair.map { WorkoutParser().parseWorkout(it.text, rowMetadata = it.rowMetadata) }
    val keys = parsed.map { sets -> sets.map { listOf(it.reps, it.firstRepSegment, it.weight, it.weightUnit, it.durationSeconds, it.isUnilateral) } }
    val overlap = (minOf(keys.first().size, keys.last().size) downTo 2).firstOrNull {
        keys.first().takeLast(it) == keys.last().take(it)
    } ?: 0
    return Review(parsed.map { it.size }, overlap, parsed.flatMapIndexed { index, sets ->
        val lines = pair[index].text.lines()
        sets.groupBy { it.headerIndex }.values.map { group ->
            val heading = group.first().headerIndex?.let { lines.getOrNull(it) }?.trim()
            val loads = group.joinToString(" · ") { set ->
                val work = set.durationSeconds?.let { "${it}s" } ?: set.reps.toString()
                if (set.weight > 0) "$work × ${set.weight.toString().removeSuffix(".0")} ${set.weightUnit.lowercase()}" else work
            }
            "Part ${index + 1} · ${heading ?: group.first().exerciseName}\n$loads"
        }
    })
}

@Composable
internal fun SessionReview(pair: List<NoteLine>, facts: Map<Long, WorkoutRowFacts>, open: (NoteLine) -> Unit) {
    var show by remember(pair) { mutableStateOf(false) }
    TextButton(onClick = { show = true }) { Text("Two nearby ${pair.first().categoryName} sessions · Review together") }
    if (!show) return
    val review by produceState<Review?>(null, pair) {
        value = withContext(Dispatchers.Default) { reviewPair(pair) }
    }
    AlertDialog(onDismissRequest = { show = false }, title = { Text("Combined view") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                review?.let { report ->
                    Text("${report.counts.sum()} logged sets · ${pair.joinToString(" + ") { facts[it.timestamp]?.minutes?.toString() ?: "?" }} min")
                    if (report.overlap > 0) Text("${report.overlap} sets match across the split. Check the exercise and load before treating them as duplicates.")
                    Text("Grouped reps are totaled. Both records remain unchanged.")
                    report.blocks.forEach { Text(it) }
                    pair.forEachIndexed { index, note ->
                        TextButton(onClick = { show = false; open(note) }) { Text("Open part ${index + 1}") }
                    }
                } ?: Text("Reading sets…")
            }
        }, confirmButton = { TextButton(onClick = { show = false }) { Text("Close") } })
}
