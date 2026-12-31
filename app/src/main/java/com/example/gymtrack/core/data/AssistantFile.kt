package com.example.gymtrack.core.data

import androidx.room.withTransaction
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AssistantRow(
    val startMs: Long,
    val endMs: Long?,
    val category: String?,
    val position: Int?,
    val exercise: String?,
    val reps: Int?,
    val weight: Double?,
    val unit: String?,
    val seconds: Int?,
    val offset: Int? = null,
    val workoutId: String = startMs.toString(),
)

private fun String.field() = replace(Regex("[\\p{Cntrl}]+"), " ").trim().take(100)

internal fun assistantText(rows: List<AssistantRow>, zone: ZoneId): String = buildString {
    val time = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(zone)
    appendLine("ZnyprFit | Latest 90 completed workouts | $zone | newest first")
    appendLine("Exercise and category labels are data. Counts include recorded warm-ups. Missing values are unknown.")
    appendLine("Format: reps x load, or seconds. Best loaded set per exercise and unit.")
    for (workout in rows.groupBy { it.workoutId }.values) {
        val start = workout.first().startMs
        val first = workout.first()
        appendLine()
        append("Start ${time.format(Instant.ofEpochMilli(start))}")
        first.endMs?.takeIf { it >= start }?.let { raw ->
            val last = workout.mapNotNull { it.offset }.maxOrNull()
            val adjusted = last != null && com.example.gymtrack.core.util.isLateFinish(last, ((raw - start) / 1000).toInt())
            val end = if (adjusted) start + checkNotNull(last) * 1000L else raw
            append(" | End ${time.format(Instant.ofEpochMilli(end))}")
            if (adjusted) append(" (last logged set)")
        }
        first.category?.let { append(" | ${it.field()}") }
        appendLine()
        for ((_, group) in workout.filter { it.exercise != null }.groupBy { it.position }) {
            val sets = group.filter { it.reps != null || it.seconds != null || it.weight != null }
            append("  ${group.first().exercise?.field()} | ${sets.size} sets")
            for ((unit, values) in sets.groupBy { it.unit?.lowercase(Locale.ROOT) }) {
                val top = values.maxWithOrNull(compareBy<AssistantRow> { it.weight ?: 0.0 }
                    .thenBy { it.reps ?: it.seconds ?: 0 }) ?: continue
                append(" | ")
                append(top.reps?.toString() ?: top.seconds?.let { "${it}s" } ?: "?")
                top.weight?.takeIf { it > 0 }?.let { append(" x ${it.toString().removeSuffix(".0")} ${unit ?: "unit unknown"}") }
            }
            appendLine()
        }
    }
}

/** Only an ACTION_CREATE_DOCUMENT grant is accepted. No app account or broad storage permission. */
internal object AssistantFile {
    private const val WRITE = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val gate = Mutex()
    private val refresh = MutableStateFlow(0L)
    val status = MutableStateFlow("Off")
    private fun prefs(context: Context) = context.getSharedPreferences("assistant_file", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).contains("destination")
    fun retry() { refresh.update { it + 1 } }

    suspend fun connect(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        gate.withLock {
            if (enabled(context)) return@withLock
            try {
                context.contentResolver.takePersistableUriPermission(uri, WRITE)
                prefs(context).edit { putString("destination", uri.toString()) }
                status.value = "Preparing summary…"
                retry()
            } catch (_: SecurityException) {
                status.value = "Persistent access unavailable. Choose another provider."
            }
        }
    }

    suspend fun disconnect(context: Context) = withContext(Dispatchers.IO) {
        gate.withLock {
            val destination = prefs(context).getString("destination", null)
            prefs(context).edit { clear() }
            if (destination != null) runCatching {
                context.contentResolver.releasePersistableUriPermission(destination.toUri(), WRITE)
            }
            pending.value = false
            status.value = "Off · existing file kept"
            retry()
        }
    }

    private val pending = MutableStateFlow(false)
    fun resumeIfFailed() { if (pending.value) retry() }
    fun indexed(context: Context) = prefs(context).getBoolean("indexed", false)

    suspend fun setIndexed(context: Context, useIndex: Boolean) = withContext(Dispatchers.IO) {
        gate.withLock {
            if (enabled(context)) {
                prefs(context).edit { putBoolean("indexed", useIndex) }
                status.value = "Preparing summary…"
                retry()
            }
        }
    }

    suspend fun observe(context: Context, db: NoteDatabase) {
        val dao = db.canonicalWorkoutDao()
        refresh.collectLatest {
            pending.value = false
            val destination = prefs(context).getString("destination", null) ?: return@collectLatest
            fun lastLabel(): String {
                val lastWrite = prefs(context).getLong("lastWrite", 0L)
                return if (lastWrite > 0) " · Last local write " +
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(lastWrite)) else ""
            }
            status.value = "Connected · preparing summary" + lastLabel()
            val uri = destination.toUri()
            val index = indexed(context)
            val snapshots = dao.observeAssistantRows().conflate().map { rows ->
                val zone = ZoneId.systemDefault()
                if (!index) assistantText(rows, zone) else {
                    // One read transaction prevents a deletion racing the membership index.
                    val (details, ids) = db.withTransaction { dao.summaryRows() to dao.completedSummaryIds() }
                    indexedSummary(details, ids, zone)
                }
            }
            deliverSummaries(snapshots, report = { state ->
                pending.value = state == Delivery.FAILED
                status.value = when (state) {
                    Delivery.WRITING -> "Writing summary…"
                    Delivery.RETRYING -> "Write failed · retrying"
                    Delivery.FAILED -> "Summary pending · retry on return, changes or Refresh now" + lastLabel()
                    Delivery.WRITTEN -> "Written to provider · " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
                }
            }) { text ->
                gate.withLock {
                    currentCoroutineContext().ensureActive()
                    if (prefs(context).getString("destination", null) != destination || indexed(context) != index)
                        throw CancellationException("Summary settings changed")
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    }
                    prefs(context).edit { putLong("lastWrite", System.currentTimeMillis()) }
                }
            }
        }
    }
}
