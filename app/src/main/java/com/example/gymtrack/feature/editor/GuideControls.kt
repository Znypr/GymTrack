package com.example.gymtrack.feature.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.gymtrack.core.data.WeightUnit
import com.example.gymtrack.core.muscle.*
import com.example.gymtrack.core.time.AppClock
import com.example.gymtrack.core.ui.components.AppBottomSheet
import com.example.gymtrack.core.ui.components.BodyMap
import com.example.gymtrack.core.ui.theme.GymTrackTheme
import com.example.gymtrack.feature.suggest.GoalPolicy
import com.example.gymtrack.feature.suggest.stalled
import com.example.gymtrack.feature.suggest.comparableSessions
import com.example.gymtrack.core.util.Effort
import com.example.gymtrack.core.data.ExerciseFlag
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

private fun Float.setCount() = toString().removeSuffix(".0")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideControls(state: NoteEditorState, model: EditorViewModel, category: String?, unit: WeightUnit) {
    var open by remember { mutableStateOf(false) }
    val data by produceState(GuideContext(), model) {
        try {
            value = model.guideContext()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The exercise library also works if a derived index cannot be read.
        }
    }
    val live by produceState(LiveLoad(emptyMap(), emptyList(), emptySet()), state, data, unit) {
        snapshotFlow { state.guideBlocks() }.collectLatest { blocks ->
            value = withContext(Dispatchers.Default) { countWorkingSets(blocks, unit, data) }
        }
    }
    val history = state.suggestionHistory
    val goal = state.trainingGoal
    val between = state.lines.lastOrNull()?.text?.value?.text.isNullOrBlank() &&
        (state.lines.size <= 1 || state.lines[state.lines.lastIndex - 1].text.value.text.isBlank())
    val options by produceState<List<Movement>>(emptyList(), category, data, history, goal, live, between) {
        value = if (between) withContext(Dispatchers.Default) {
            rankMovements(category, data, live, history, goal, null).take(6)
        } else emptyList()
    }
    val t = GymTrackTheme.tokens
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { open = true }, modifier = Modifier.testTag("workout-guide")) {
            Text("Coach", style = t.type.body, color = t.colors.action)
        }
        val totals = live.counts.entries.sortedByDescending { it.value }.take(3)
            .joinToString(" · ") { "${it.key.label} ${it.value.setCount()}" }
        val canSuggest = options.isNotEmpty() && between && state.canChooseMovement
        val last = state.lines.lastIndex
        val header = state.exerciseIndexOf(last)
        val title = if (header != last && !between && state.pendingTiming == null)
            state.lines[header].text.value.text else ""
        val attachments = remember(title) { attachmentOptions(title) }
        if (attachments != null) AttachmentControl(state, header, title, attachments, Modifier.weight(1f))
        else if (canSuggest) key(options) {
            val pages = rememberPagerState(pageCount = { options.size })
            HorizontalPager(pages, Modifier.weight(1f)) { index ->
                val suggested = options[index]
                TextButton(onClick = {
                    state.chooseMovement(suggested.name, suggested.setup?.flag ?: defaultMachineFlag(suggested.name))
                }) {
                    Text("‹ ${suggested.label} ›", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = t.type.small, color = t.colors.ink)
                }
            }
        }
        else TextButton(onClick = { open = true }, modifier = Modifier.weight(1f)) {
            Text(totals.ifEmpty { "Muscle map" },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = t.type.small, color = t.colors.ink)
        }
        SetClock(state)
    }
    if (open) AppBottomSheet(onDismissRequest = { open = false }) {
        GuideSheet(state, category, data, live) { open = false }
    }
}

@Composable
private fun SetClock(state: NoteEditorState) {
    val timing = state.pendingTiming
    val anchor = timing?.endMillis ?: timing?.startMillis ?: state.lastSetEnd
    val latest by remember(state) { derivedStateOf { state.latestSetId } }
    val seconds by produceState(0, anchor) {
        if (anchor != null) while (true) {
            value = ((AppClock.nowMillis() - anchor).coerceAtLeast(0L) / 1000).toInt()
            delay(1000)
        }
    }
    val t = GymTrackTheme.tokens
    val waiting = timing?.endMillis != null
    if (anchor != null) {
        val label = when {
            timing != null && !waiting -> "Set "
            waiting -> "Rest "
            latest?.let { state.indexOfRow(it) }?.let {
                state.exerciseIndexOf(it) != state.exerciseIndexOf(state.lines.lastIndex)
            } == true -> "Change "
            latest?.let { state.timing(it)?.endMillis } == anchor -> "Rest "
            else -> "Since log "
        }
        Text(label + formatRest(seconds),
            color = t.colors.inkMuted, style = t.type.small)
    }
    if (timing != null || state.canTimeSet) {
        TextButton(enabled = !waiting || !state.canTimeSet || state.lines.last().text.value.text.isNotBlank(), onClick = {
            if (!state.canTimeSet) state.openKeypad(state.lines.last().id)
            else if (!waiting) state.toggleSetClock()
            else if (state.lines.last().text.value.text.isNotBlank()) state.onKeypadNext()
        }, modifier = Modifier.testTag("set-clock")) {
            Text(when {
                !state.canTimeSet -> "Resume"
                waiting -> if (state.lines.last().text.value.text.isBlank()) "Enter reps" else "Log →"
                timing == null -> "Start set"
                else -> "End"
            }, style = t.type.body, color = t.colors.action)
        }
    }
    if (timing != null) {
        TextButton(onClick = state::cancelSetClock, contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(48.dp)) { Text("Cancel", style = t.type.small) }
    }
}

@Composable
private fun GuideSheet(
    state: NoteEditorState, category: String?, data: GuideContext, live: LiveLoad, close: () -> Unit,
) {
    val t = GymTrackTheme.tokens
    val scope = rememberCoroutineScope()
    val history = state.suggestionHistory
    val current = state.currentExerciseIndex?.let { state.lines[it].text.value.text }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    var selected by remember { mutableStateOf<Muscle?>(null) }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var preview by remember { mutableIntStateOf(3) }
    var rotate by remember { mutableStateOf(false) }
    var machines by remember { mutableStateOf(false) }
    if (machines) {
        MachineLibrary(state, data, { machines = false }, close)
        return
    }
    val guide by produceState<List<Movement>>(emptyList(), data, live, history, category, current) {
        val goal = state.trainingGoal
        value = withContext(Dispatchers.Default) {
            rankMovements(category, data, live, history, goal, current)
        }
    }
    if (guide.isEmpty()) {
        CircularProgressIndicator(Modifier.padding(24.dp))
        return
    }
    val pager = rememberPagerState(pageCount = { guide.size })
    val move = guide[pager.currentPage.coerceIn(guide.indices)]
    val mapping = move.targets
    val shares = mapping?.shares.orEmpty()
    val target = selected ?: mapping?.primary?.firstOrNull()
    val range = GoalPolicy.of(state.trainingGoal)?.weeklySetsPerMuscle
    val values = Muscle.entries.associateWith { m ->
        val workout = live.counts.getOrDefault(m, 0f)
        val week = (data.week?.muscles?.get(m)?.effectiveSets ?: 0f) + workout
        when (tab) {
            0 -> shares.getOrDefault(m, 0f)
            1 -> workout
            2 -> week
            else -> week + preview * shares.getOrDefault(m, 0f)
        }
    }
    val partial = live.unknown.isNotEmpty() || (tab >= 2 && data.week?.unmapped?.isNotEmpty() == true)
    val levels = values.mapValues { (_, v) -> when {
        tab == 0 && v == 1f -> MuscleLevel.HIGH
        tab == 0 && v > 0f -> MuscleLevel.MODERATE
        tab > 0 && partial && v == 0f -> MuscleLevel.UNMAPPED
        else -> MuscleLevel.forWeeklySets(v)
    } }
    fun pick(item: Movement) {
        val flag = item.setup?.flag ?: defaultMachineFlag(item.name)
        if (state.chooseMovement(item.name, flag)) close()
    }
    fun slide(index: Int) { scope.launch { pager.animateScrollToPage(index.mod(guide.size)) } }
    val filtered = remember(query, guide, data) {
        val searchable = if (query.isBlank()) guide else
            guide + machineCatalog.filterNot { m -> guide.any { it.name.equals(m.title, true) } }.map { data.movement(it.title) }
        searchable.filter { item -> item.name.contains(query, true) || item.setup?.recordedNames?.any { it.contains(query, true) } == true || machineMatches(item.name, query) || item.setup?.base?.contains(query, true) == true ||
            item.targets?.primary?.any { it.label.contains(query, true) } == true }
    }
    LazyColumn(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp), state = list,
        verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selected = null; slide(pager.currentPage - 1) }) { Text("‹ Prev") }
                HorizontalPager(pager, Modifier.weight(1f)) { index ->
                    Text(guide[index].label, style = t.type.title, color = t.colors.ink)
                }
                TextButton(onClick = { selected = null; slide(pager.currentPage + 1) }) { Text("Next ›") }
            }
            TextButton(onClick = { machines = true }, modifier = Modifier.testTag("machine-library")) {
                Text("Browse machines by brand ›")
            }
            Text(mapping?.let { "Primary · " + it.primary.joinToString { m -> m.label } } ?: "Muscles not mapped", style = t.type.body)
            if (!mapping?.secondary.isNullOrEmpty()) Text("Secondary · " + mapping!!.secondary.joinToString { it.label }, style = t.type.small)
            val sessions = comparableSessions(move.setup?.sessions ?: history.forExercise(move.name), live.exercises.size)
            if (move.setup != null) Text("Based on ${sessions.size} recent sessions with this setup", style = t.type.small)
            else if (sessions.isEmpty()) Text("No matching setup yet. Log your usual set to establish a baseline.", style = t.type.small)
            sessions.firstOrNull()?.sets?.firstOrNull()?.let { first ->
                val load = if (first.load > 0) " × ${first.load.toString().removeSuffix(".0")} ${first.unit.label}" else " reps"
                Text("Last first set · ${first.reps}$load", style = t.type.body)
            }
            val forecast = remember(sessions, state.trainingGoal, live.exercises.size, move.name) {
                com.example.gymtrack.feature.suggest.adaptiveSuggestion(sessions, emptyList(), state.trainingGoal,
                    com.example.gymtrack.feature.suggest.ExerciseKind.guess(move.name), null, null, slot = live.exercises.size)
            }
            forecast.next?.let { next ->
                Text("First working set · " + next.label(next.unit) + " " + next.unit.label, style = t.type.body, color = t.colors.action)
                if (!stalled(sessions)) Text(forecast.coachingReason ?: forecast.whyLines(next.unit).getOrNull(1)?.text.orEmpty(), style = t.type.small)
            }
            if (stalled(sessions)) Text("No increase in total reps across three matched sessions. Try another variation below.", style = t.type.small)
            val similar = (1 until guide.size).map { (pager.currentPage + it) % guide.size }
                .firstOrNull { index -> !guide[index].name.equals(move.name, true) && live.exercises.none { it.equals(guide[index].name, true) } && guide[index].targets?.primary?.any { it in mapping?.primary.orEmpty() } == true }
            if (similar != null && stalled(sessions)) {
                TextButton(onClick = { selected = null; slide(similar) }) { Text("Try ${guide[similar].label} →") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { pick(move) }, enabled = state.canChooseMovement, modifier = Modifier.weight(1f)) {
                    Text("Use exercise")
                }
                if (similar != null) TextButton(onClick = { selected = null; slide(similar) }) { Text("Machine busy") }
            }
            if (!state.canChooseMovement) Text("Finish or clear the current entry first.", style = t.type.small)
        }
        state.latestSetId?.let { id ->
            item {
                Text("Last set effort · optional", style = t.type.small)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Effort.entries.forEach { effort ->
                        FilterChip(selected = state.effort(id) == effort, onClick = { state.rate(id, effort) },
                            label = { Text(effort.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("Exercise", "Workout", "Week", "Plan").forEachIndexed { index, label ->
                    FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(label) })
                    Spacer(Modifier.width(6.dp))
                }
            }
            if (tab == 3) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { preview = (preview - 1).coerceAtLeast(1) }) { Text("−") }
                Text("Preview +$preview sets", style = t.type.body)
                TextButton(onClick = { preview = (preview + 1).coerceAtMost(12) }) { Text("+") }
            }
            if (tab >= 2 && data.week == null) Text("Week unavailable. Showing current session only.")
            if (rotate) RotatingMuscles(levels, target) { selected = it }
            else BodyMap(levels, highlight = target, onRegionTap = { selected = it })
            TextButton(onClick = { rotate = !rotate }) { Text(if (rotate) "Front and back" else "Rotate in 3D") }
            target?.let { m ->
                val count = values.getValue(m)
                val status = when {
                    tab == 0 -> if (count == 1f) "primary" else if (count > 0) "secondary" else "not targeted"
                    partial && count == 0f -> "incomplete mapping"
                    tab < 2 || data.week == null || range == null -> "working sets"
                    count < range.first -> "below goal · ${range.first}–${range.last}"
                    count > range.last -> "above goal · ${range.first}–${range.last}"
                    else -> "within goal · ${range.first}–${range.last}"
                }
                Text("${m.label} · ${count.setCount()} · $status", style = t.type.body)
                TextButton(onClick = {
                    query = m.label
                    guide.indexOfFirst { m in it.targets?.primary.orEmpty() }.takeIf { it >= 0 }?.let { slide(it) }
                    scope.launch { list.animateScrollToItem(2) }
                }) { Text("Find exercises for ${m.label}") }
            }
            if (tab > 0) {
                val rows = values.filterValues { it > 0 }.entries.sortedByDescending { it.value }
                if (rows.isNotEmpty()) Text(rows.joinToString(" · ") { "${it.key.label} ${it.value.setCount()}" }, style = t.type.small)
            }
            Text("Estimates · 1 primary, ½ secondary. Warm-ups inferred. Volume alone does not measure effort.", style = t.type.small)
            if (partial) Text("Some exercises have no mapping. Totals may be low.", style = t.type.small)
            if (range == null) Text("Choose a goal in Progress for weekly ranges.", style = t.type.small)
            else Text("Not medical advice; stop if pain.", style = t.type.small)
        }
        item {
            OutlinedTextField(query, { query = it }, label = { Text("Exercise or muscle") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
        }
        items(filtered, key = { it.setup?.let { s -> "setup:" + s.key } ?: "exercise:" + it.name }) { item ->
            TextButton(onClick = { pick(item) }, enabled = state.canChooseMovement, modifier = Modifier.fillMaxWidth()) {
                Text(item.label, style = t.type.body)
            }
        }
    }
}
