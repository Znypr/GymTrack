package com.example.gymtrack.feature.home

import com.example.gymtrack.core.data.NoteLine
import com.example.gymtrack.core.timer.NoteTimerState
import com.example.gymtrack.core.util.parseDurationSeconds
import com.example.gymtrack.core.util.parseNoteRowMetadata
import com.example.gymtrack.core.util.parseNoteText

internal const val IDLE_FINISH_MS = 60 * 60 * 1000L

/** Only the running workout can expire. A resume gives the lifter a fresh hour. */
internal fun idleDeadline(lastSet: Long?, runningSince: Long?, lastEdit: Long = 0L): Long? {
    if (lastSet == null || runningSince == null) return null
    return maxOf(lastSet, runningSince, lastEdit) + IDLE_FINISH_MS
}

internal data class AutoFinish(val lastSet: Long, val deadline: Long)

internal fun NoteLine.autoFinish(timer: NoteTimerState): AutoFinish? {
    if (!timer.isRunning || timer.activeNoteTimestamp != timestamp) return null
    val (lines, times) = parseNoteText(text, rowMetadata)
    val metadata = parseNoteRowMetadata(rowMetadata)
    var last: Long? = null
    var lastActivity = timestamp
    for (i in lines.indices) {
        val timing = metadata.getOrNull(i)?.timing
        if (timing != null && (timing.endMillis == null || lines[i].isBlank())) return null
        if (lines[i].isBlank()) continue
        val isSet = i > 0 && lines[i - 1].isNotBlank()
        if (times[i].isBlank()) {
            if (isSet) return null // unfinished keypad input
            continue
        }
        val offset = times[i].let { runCatching { parseDurationSeconds(it) }.getOrNull() } ?: return null
        val at = timing?.endMillis ?: (timestamp + offset * 1000L)
        lastActivity = maxOf(lastActivity, at)
        if (isSet) last = maxOf(last ?: timestamp, at)
    }
    val end = last ?: return null
    return AutoFinish(end, idleDeadline(end, timer.startedAtEpochMillis, lastActivity) ?: return null)
}
