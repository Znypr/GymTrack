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
import androidx.compose.ui.res.painterResource
import com.example.gymtrack.core.util.STACKS
import com.example.gymtrack.core.util.PLATES
import androidx.compose.ui.unit.dp
import com.example.gymtrack.R
import com.example.gymtrack.core.data.ExerciseFlag
import com.example.gymtrack.core.util.ExerciseIdentityResolver
import com.example.gymtrack.feature.suggest.PastSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class Motion(val drawable: Int, val caption: String) {
    KNEELING(R.drawable.motion_kneeling, "MTS example. One knee rests on the pad. The other heel lifts a roller linked to its own stack."),
    LYING(R.drawable.motion_lying, "Plate-loaded example. Curling either heel lifts the plate on that leg’s lever."),
    SEATED(R.drawable.motion_seated, "The thigh pad stays fixed. The ankle roller swings down and back, turning the cam to lift the stack."),
    ROW(R.drawable.motion_row, "Hybrid H-128 example. Pulling the grips toward the chest turns the lower lever and tensions the stack cable."),
    LAT(R.drawable.motion_lat, "Hybrid H-127 example. Pulling down turns the overhead lever and lifts the stack via cable."),
    PREACHER(R.drawable.motion_preacher, "Hybrid H-101 example. The elbow rests on the pad. Curling the handle turns the cam and raises the stack."),
    EXTENSION(R.drawable.motion_extension, "MTS example. Each shin roller turns its own cam and lifts a separate stack."),
    PLATE_ROW(R.drawable.motion_row_plate, "Pulling one grip toward the chest raises the plate on the opposite end of that lever."),
    PLATE_LAT(R.drawable.motion_lat_plate, "Each grip pivots down independently, lifting its plate behind the pivot."),
}

internal data class Machine(val brand: String, val movement: String, val motion: Motion? = null, val drive: String? = null) {
    val title = "$movement $brand" + (drive?.let { " [$it]" } ?: "")
    val defaultFlag = if (drive != null || movement == "Kneeling Leg Curl") ExerciseFlag.UNILATERAL else ExerciseFlag.BILATERAL
    val search = buildString {
        append(title)
        motion?.let { append(" " + it.caption.substringBefore(" example.")) }
        if (drive != null) {
            append(" unilateral iso lateral iso-lateral")
            append(if ("Leg" in movement) " single leg" else " single arm")
        }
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
    add(Machine("Hammer Strength", "Kneeling Leg Curl", Motion.KNEELING))
    add(Machine("Hammer Strength", "Lying Leg Curl", Motion.LYING))
    add(Machine("Cybex", "Seated Leg Curl", Motion.SEATED))
    add(Machine("Prime", "Row", Motion.ROW))
    add(Machine("Prime", "Lat Pulldown", Motion.LAT))
    add(Machine("Prime", "Preacher Curl", Motion.PREACHER))
    add(Machine("Hammer Strength", "Leg Extension", Motion.EXTENSION, STACKS))
    add(Machine("Hammer Strength", "Kneeling Leg Curl", Motion.KNEELING, STACKS))
    add(Machine("Hammer Strength", "Lying Leg Curl", Motion.LYING, PLATES))
    add(Machine("Hammer Strength", "Row", Motion.PLATE_ROW, PLATES))
    add(Machine("Hammer Strength", "Lat Pulldown", Motion.PLATE_LAT, PLATES))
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
internal fun defaultMachineFlag(title: String) = machineByName[title]?.defaultFlag ?: ExerciseFlag.BILATERAL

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
        machineCatalog.filter { (brand == "All" || it.brand == brand || (brand == "Unilateral" && it.drive != null)) && machineMatches(it.title, query) }
    }
    LazyColumn(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TextButton(onClick = back) { Text("‹ Coach") }
            OutlinedTextField(query, { query = it; selected = null }, singleLine = true,
                label = { Text("Machine or brand") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("All", "Unilateral") + machineCatalog.map { it.brand }.distinct()).forEach { label ->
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
                machine.motion?.let {
                    Image(painterResource(it.drawable), null, Modifier.width(88.dp).aspectRatio(320f / 192f))
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(machine.movement, style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(machine.brand, machine.drive).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                Text(if (expanded) "−" else "+")
            }
            if (expanded) {
                machine.motion?.let {
                    Image(painterResource(it.drawable), null, Modifier.fillMaxWidth().aspectRatio(320f / 192f))
                    Text("Green: motion · Gold: pivot · Blue: cable or plate", style = MaterialTheme.typography.labelSmall)
                    Text(it.caption, style = MaterialTheme.typography.bodyMedium)
                }
                val matched by key(history, machine) {
                    produceState<Map<ExerciseFlag, PastSession?>>(emptyMap()) {
                        value = withContext(Dispatchers.Default) {
                            listOf(ExerciseFlag.BILATERAL, ExerciseFlag.UNILATERAL).associateWith {
                                history.matching(machine.title, it).firstOrNull()
                            }
                        }
                    }
                }
                var flag by remember(machine) { mutableStateOf<ExerciseFlag?>(null) }
                val mode = flag ?: matched.filterValues { it != null }.maxByOrNull {
                    it.value?.workoutId ?: 0L
                }?.key ?: machine.defaultFlag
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
                    Text("Log separately · weight per side")
                }
                Button(onClick = { if (state.chooseMovement(machine.title, mode)) close() },
                    enabled = state.canChooseMovement && matched.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Use machine") }
                if (!state.canChooseMovement) Text("Finish or clear the current entry first.")
            }
            HorizontalDivider()
        }
    }
}
