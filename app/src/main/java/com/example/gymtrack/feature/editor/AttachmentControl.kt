package com.example.gymtrack.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.gymtrack.R
import androidx.compose.ui.unit.dp
import com.example.gymtrack.core.ui.components.AppBottomSheet
import com.example.gymtrack.core.ui.theme.GymTrackTheme
import com.example.gymtrack.core.util.ExerciseAttachment
import com.example.gymtrack.core.util.ExerciseAttachment.*
import com.example.gymtrack.core.util.displayLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttachmentControl(
    state: NoteEditorState, header: Int, title: String, options: AttachmentOptions, modifier: Modifier,
) {
    val t = GymTrackTheme.tokens
    val flag = state.lines[header].flag.value
    val pullGrip = options.choices == listOf(NARROW_NEUTRAL)
    val prompt = if (options.choices.isEmpty() || pullGrip) "Grips" else "Attachment"
    var open by remember(header, title) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier.testTag("choose-attachment"),
        contentPadding = PaddingValues(horizontal = 2.dp)) {
        Text((options.nickname ?: options.current?.displayLabel() ?: if (options.versa) "Versa Gripps" else prompt) + " ›", style = t.type.small, color = t.colors.action)
    }
    if (!open) return
    AppBottomSheet(onDismissRequest = { open = false }) {
        val personal = ImageBitmap.imageResource(R.drawable.personal_attachments)
        var versa by remember { mutableStateOf(options.versa) }

        val history = state.suggestionHistory
        val choices = options.choices + UNKNOWN
        val pager = rememberPagerState(initialPage = choices.indexOf(options.current).coerceAtLeast(0)) { choices.size }
        val scope = rememberCoroutineScope()
        val choice = choices[pager.settledPage.coerceIn(choices.indices)]
        var nickname by remember(choice) { mutableStateOf(if (choice == options.current) options.nickname.orEmpty() else "") }
        var naming by remember(choice) { mutableStateOf(false) }
        val name = if (choice == UNKNOWN) "" else nickname
        val heading = options.heading(choice, versa, name)
        val same = heading == title
        val saved = remember(history, choice) {
            history.setups.mapNotNull { setup ->
                if ("[My: " !in setup.title) null else
                    attachmentOptions(setup.title)?.takeIf { it.current == choice }?.nickname
            }.distinct()
        }
        val lastSet by key(history, heading, flag) {
            produceState("Checking history…") {
                value = withContext(Dispatchers.Default) {
                    val first = history.matching(heading, flag).firstOrNull()?.sets?.firstOrNull()
                    if (first == null) "No matching working set yet"
                    else "Last first set · ${first.reps} × ${first.load.toString().removeSuffix(".0")} ${first.unit.label}"
                }
            }
        }
        val ready = state.canChooseMovement
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(options.base, style = t.type.title)
            if (options.choices.isNotEmpty()) {
                Text("$prompt · ${pager.currentPage + 1} of ${choices.size}", style = t.type.small)
                if (pullGrip) Text("Only use narrow neutral if the machine offers this grip.", style = t.type.small)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    fun slide(delta: Int) { scope.launch { pager.animateScrollToPage((pager.currentPage + delta).mod(choices.size)) } }
                    TextButton(onClick = { slide(-1) }) { Text("‹ Prev") }
                    HorizontalPager(pager, Modifier.weight(1f).testTag("attachments")) { i ->
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (choices[i] != UNKNOWN) {
                                AttachmentSketch(choices[i], personal)
                                Text(choices[i].displayLabel(), style = t.type.body)
                            } else Text(if (pullGrip) "Default grip" else "No attachment specified", style = t.type.body)
                        }
                    }
                    TextButton(onClick = { slide(1) }) { Text("Next ›") }
                }
            }
            if (options.allowVersa) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(BitmapPainter(personal, IntOffset(580, 532), IntSize(350, 468)),
                        null, Modifier.size(48.dp))
                    Text("Versa Gripps", modifier = Modifier.padding(horizontal = 12.dp))
                    Switch(checked = versa, onCheckedChange = { versa = it })
                }
            }
            if (choice != UNKNOWN) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { naming = !naming }) { Text(name.ifBlank { "Name my gear" }) }
                    saved.filterNot { it == name }.forEach { label ->
                        TextButton(onClick = { nickname = label }) { Text(label) }
                    }
                    if (name.isNotBlank()) TextButton(onClick = { nickname = "" }) { Text("Clear name") }
                }
                if (naming) OutlinedTextField(nickname, {
                    nickname = it.filter { c -> c.isLetter() || c == ' ' || c == '-' }.take(24)
                }, label = { Text("Gear name · letters only") }, singleLine = true)
            }
            Text(lastSet, style = t.type.body)
            if (!ready) Text("Finish or clear the current entry first.", style = t.type.small)
            else if (!same && state.lines.lastIndex > header + 1)
                Text("Starts a new block. Earlier sets keep their attachment.", style = t.type.small)
            Button(onClick = {
                if (same || state.chooseMovement(heading, flag)) open = false
            }, enabled = ready && !pager.isScrollInProgress, modifier = Modifier.fillMaxWidth().testTag("use-attachment")) {
                Text(if (same) "Keep current setup" else "Use this setup")
            }
            TextButton(onClick = { open = false }) { Text("Cancel") }
        }
    }
}

@Composable
private fun AttachmentSketch(choice: ExerciseAttachment, personal: ImageBitmap) {
    val artwork = if (choice in com.example.gymtrack.core.util.personalAttachments) personal
        else ImageBitmap.imageResource(R.drawable.cable_attachments)
    // One unscaled 1536 × 1024 sheet shared by all pages. Trim the padding around each grip.
    val painter = remember(choice, artwork) {
        fun region(x: Int, y: Int, width: Int, height: Int) =
            BitmapPainter(artwork, IntOffset(x, y), IntSize(width, height))
        when (choice) {
            ROPE -> region(120, 55, 278, 435)
            STRAIGHT_BAR -> region(530, 165, 476, 168)
            V_BAR -> region(1056, 116, 447, 312)
            EZ_BAR -> region(10, 680, 492, 150)
            HANDLE -> region(598, 558, 340, 394)
            NARROW_NEUTRAL -> region(66, 27, 382, 460)
            WRIST_CUFF -> region(578, 98, 384, 306)
            ANKLE_CUFF -> region(1080, 25, 398, 466)
            LOOP_STRAP -> region(106, 521, 299, 491)
            LAT_BAR -> region(1028, 659, 500, 167)
            UNKNOWN -> null
        }
    } ?: return
    Image(
        painter = painter,
        contentDescription = choice.displayLabel(),
        modifier = Modifier.widthIn(max = 180.dp).fillMaxWidth().height(104.dp),
    )
}
