package com.example.gymtrack.core.data

import java.security.MessageDigest
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal enum class Delivery { WRITING, RETRYING, WRITTEN, FAILED }

// Retry the write, never the long-lived Room subscription. A newer snapshot
// supersedes a pending backoff. A failed write may have truncated the file.
internal suspend fun deliverSummaries(
    snapshots: Flow<String>,
    pause: suspend (Long) -> Unit = { delay(it) },
    report: (Delivery) -> Unit,
    write: suspend (String) -> Unit,
) {
    val source: Flow<String?> = snapshots
    source.distinctUntilChanged().catch { error ->
        if (error is CancellationException || error !is Exception) throw error
        emit(null)
    }.collectLatest { text ->
        if (text == null) {
            report(Delivery.FAILED)
            return@collectLatest
        }
        for (attempt in 0..3) {
            report(Delivery.WRITING)
            try {
                write(text)
                currentCoroutineContext().ensureActive()
                report(Delivery.WRITTEN)
                return@collectLatest
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                if (attempt == 3) {
                    report(Delivery.FAILED)
                    return@collectLatest
                }
                report(Delivery.RETRYING)
                pause(5000L * (attempt + 1))
            }
        }
    }
}

private fun fingerprint(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
    return hexString(digest)
}

private fun hexString(bytes: ByteArray) = buildString {
    val hex = "0123456789abcdef"
    for (byte in bytes) {
        append(hex[(byte.toInt() and 255) shr 4])
        append(hex[byte.toInt() and 15])
    }
}

internal fun indexedSummary(rows: List<AssistantRow>, completed: List<String>, zone: ZoneId): String {
    val groups = rows.groupBy { it.workoutId }
    val ids = completed.associateWith { fingerprint("workout/$it") }
    require(groups.size <= 90 && groups.keys.all { it in ids })
    val body = buildString {
        append(assistantText(rows, zone))
        appendLine("# ZnyprFit index v2")
        groups.entries.forEachIndexed { index, (id, sets) ->
            // Length framing disambiguates nulls, separators and arbitrary labels.
            val revision = buildString {
                appendLine(zone.id)
                for (row in sets) {
                    for (value in listOf(row.startMs, row.endMs, row.category, row.position,
                        row.exercise, row.reps, row.weight, row.unit, row.seconds, row.offset)) {
                        val field = value?.toString()
                        append(field?.length ?: -1).append(':').append(field.orEmpty())
                    }
                }
            }
            appendLine("# entry ${index + 1} ${ids.getValue(id)} ${fingerprint(revision)}")
        }
        for ((key, token) in ids) if (key !in groups) appendLine("# retained $token")
    }
    return body + "# end ${groups.size} ${ids.size} ${fingerprint(body)}\n"
}
