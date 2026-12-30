package com.example.gymtrack.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.gymtrack.R
import com.example.gymtrack.core.data.ExerciseFlag
import com.example.gymtrack.core.util.ExerciseIdentityResolver
import com.example.gymtrack.feature.suggest.PastSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Machine(val brand: String, val movement: String, val tile: Int? = null) {
    val title = "$movement $brand"
    val example = when (tile) {
        0 -> "MTS example · independent stacks and a knee support"
        1 -> "Prone position · check whether the arms move independently"
        2 -> "Seated position · check the thigh restraint and ankle roller"
        3 -> "Hybrid H-128 example · adjustable chest pad and two grip positions"
        4 -> "Hybrid H-127 example · rotating grips and adjustable thigh pads"
        5 -> "Hybrid H-101 example · adjustable seat and pivot alignment mark"
        else -> null
    }
    val search = buildString {
        append(title)
        example?.let { append(" " + it.substringBefore(" ·")) }
        if ("Leg Curl" in movement) append(" hamstrings")
        if ("Lying" in movement) append(" laying prone")
        if ("Seated" in movement) append(" sitted")
        if ("Row" in movement) append(" rowing")
        if ("Pulldown" in movement) append(" latpull latpulldown")
        if ("Pec Deck" in movement) append(" butterfly")
        if (brand == "Gym80") append(" sygnum")
        append(" " + ExerciseIdentityResolver.brandWords(brand).joinToString(" "))
    }.lowercase()
}

internal val machineCatalog = buildList {
    fun group(brand: String, vararg names: String) {
        names.forEach { add(Machine(brand, it)) }
    }
    add(Machine("Hammer Strength", "Kneeling Leg Curl", 0))
    add(Machine("Hammer Strength", "Lying Leg Curl", 1))
    add(Machine("Cybex", "Seated Leg Curl", 2))
    add(Machine("Prime", "Row", 3))
    add(Machine("Prime", "Lat Pulldown", 4))
    add(Machine("Prime", "Preacher Curl", 5))
    group("Hammer Strength", "Standing Leg Curl", "Chest Press", "Incline Chest Press", "Pec Deck", "Rear Delt Fly",
        "Leg Extension", "Standing Calf Raise", "Preacher Curl", "Assisted Pull-Up", "Diagonal Row")
    group("Cybex", "Row", "Leg Extension", "Lying Leg Curl", "Leg Press", "Pec Deck", "Rear Delt Fly", "Calf Raise", "Chest Press", "Hip Adduction")
    group("Prime", "Chest Press", "Lying Leg Curl", "T-Bar Row", "Leg Extension", "Abdominal Crunch", "Triceps Extension")
    group("Gym80", "Hip Adduction", "Hip Abduction", "Lateral Raise", "Dip Machine", "Lat Pulldown", "Hack Squat")
    group("Realleader", "Leg Extension", "Lat Pulldown", "Pec Deck", "Incline Bench Press")
    group("Atlantis", "Hack Squat", "Pendulum Squat", "Overhead Triceps Extension", "Triceps Extension")
    group("Star Trac", "Pec Deck")
    group("Matrix", "Rear Delt Fly")
    group("BootyBuilder", "Reverse Hack Squat", "Back Extension")
    group("Realleader", "Leg Press")

}

private val machineByName = machineCatalog.associateBy { it.title }
internal fun machineMatches(title: String, query: String): Boolean {
    val machine = machineByName[title] ?: return false
    return query.trim().lowercase().split(" ").all { it in machine.search }
}

@Composable
internal fun MachineLibrary(state: NoteEditorState, data: GuideContext, back: () -> Unit, close: () -> Unit) {
    var brand by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Machine?>(null) }
    val history = state.suggestionHistory
    val machines = remember(brand, query) {
        machineCatalog.filter { (brand == "All" || it.brand == brand) && machineMatches(it.title, query) }
    }
    val sheet = ImageBitmap.imageResource(R.drawable.machine_studies)
    LazyColumn(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TextButton(onClick = back) { Text("‹ Coach") }
            OutlinedTextField(query, { query = it; selected = null }, singleLine = true,
                label = { Text("Machine or brand") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("All") + machineCatalog.map { it.brand }.distinct()).forEach { label ->
                    FilterChip(brand == label, { brand = label; selected = null }, { Text(label) })
                }
            }
            Text(if (machines.isEmpty()) "No match. Try another brand." else
                "${machines.size} machines · Illustrations are examples. Check your model.")
        }
        items(machines, key = { it.title }) { machine ->
            val expanded = machine == selected
            Row(Modifier.fillMaxWidth().clickable { selected = if (expanded) null else machine }
                .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                machine.tile?.let { tile ->
                    Image(remember(sheet, tile) {
                        BitmapPainter(sheet, IntOffset(tile % 3 * 512, tile / 3 * 512), IntSize(512, 512))
                    }, null, Modifier.size(if (expanded) 100.dp else 60.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(machine.movement, style = MaterialTheme.typography.titleMedium)
                    Text(machine.brand, style = MaterialTheme.typography.bodySmall)
                }
                Text(if (expanded) "−" else "+")
            }
            if (expanded) {
                machine.example?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                val matched by key(history, machine) {
                    produceState<Map<ExerciseFlag, PastSession?>>(emptyMap()) {
                        value = withContext(Dispatchers.Default) {
                            listOf(ExerciseFlag.BILATERAL, ExerciseFlag.UNILATERAL).associateWith {
                                history.matching(machine.title, it).firstOrNull()
                            }
                        }
                    }
                }
                val defaultFlag = if (machine.movement == "Kneeling Leg Curl") ExerciseFlag.UNILATERAL else ExerciseFlag.BILATERAL
                var flag by remember(machine) { mutableStateOf<ExerciseFlag?>(null) }
                val mode = flag ?: matched.filterValues { it != null }.maxByOrNull {
                    it.value?.workoutId ?: 0L
                }?.key ?: defaultFlag
                val set = matched[mode]?.sets?.firstOrNull()
                val last = when {
                    matched.isEmpty() -> "Checking history…"
                    set == null -> "No matching working set yet"
                    else -> "Last first set · ${set.reps} × ${set.load.toString().removeSuffix(".0")} ${set.unit.label}"
                }
                Text(data.movement(machine.title).targets?.primary?.joinToString { it.label } ?: "Unmapped")
                Text(last)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(mode == ExerciseFlag.UNILATERAL, {
                        flag = if (it) ExerciseFlag.UNILATERAL else ExerciseFlag.BILATERAL
                    })
                    Text("Log left and right separately")
                }
                Button(onClick = { if (state.chooseMovement(machine.title, mode)) close() },
                    enabled = state.canChooseMovement && matched.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Use machine") }
                if (!state.canChooseMovement) Text("Finish or clear the current entry first.")
            }
            HorizontalDivider()
        }
    }
}
