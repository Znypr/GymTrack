package com.example.gymtrack.core.data

import androidx.room.withTransaction
import com.example.gymtrack.core.time.AppClock
import com.example.gymtrack.core.util.ParsedSetDTO
import com.example.gymtrack.core.util.WorkoutParser
import java.security.MessageDigest

/** Only a private build carries a list of reviewed note fingerprints. No workout text is bundled. */
internal object TargetedCompletion {
    const val ASSET = "reviewed-workouts.txt"

    fun fingerprint(n: NoteEntity): String {
        val fields = listOf(n.timestamp.toString(), n.title, n.text, n.rowMetadata.orEmpty(),
            n.categoryName.orEmpty(), n.categoryColor?.toString().orEmpty(), n.learnings.orEmpty())
        val content = fields.joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(content.toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 255) }
    }

    fun endOffset(parsed: List<ParsedSetDTO>, stored: List<CanonicalWorkoutSetEntity>): Int? {
        if (parsed.isEmpty() || parsed.size != stored.size) return null
        if (parsed.indices.any { i ->
                val a = parsed[i]
                val b = stored[i]
                a.reps != b.repetitions || a.weight != (b.weight ?: 0.0).toFloat() ||
                    a.durationSeconds != b.durationSeconds
            }) return null
        val last = stored.mapNotNull { it.performedAtOffsetSeconds }.maxOrNull() ?: return null
        return last.takeIf { it > 0 && it == parsed.mapNotNull { set -> set.rowOffsetSeconds }.maxOrNull() }
    }

    suspend fun apply(db: NoteDatabase, reviewed: Set<String>, active: Long?): Int {
        if (reviewed.isEmpty()) return 0
        val workouts = db.canonicalWorkoutDao()
        val parser = WorkoutParser()
        val repo = WorkoutRepository(db)
        val candidates = db.noteDao().getAllForBackup().filter {
            it.timestamp != active && fingerprint(it) in reviewed
        }
        // Keep parsing outside the write lock. Recheck the snapshot, completion and set history inside it.
        val plans = candidates.associateWith { n ->
            parser.parseWorkout(n.text, defaultWeightUnit = WeightUnit.KG.storageValue, rowMetadata = n.rowMetadata)
        }
        return db.withTransaction {
            var changed = 0
            for ((note, parsed) in plans) {
                val id = note.timestamp
                if (db.noteDao().getById(id) != note || db.setDao().countForWorkout(id) != 0) continue
                val w = workouts.getByLegacyTimestamp(id) ?: continue
                if (w.status != "PARTIAL" || w.startedAt != id) continue
                val stored = db.canonicalWorkoutSetDao().getForWorkout(w.id)
                val end = endOffset(parsed, stored) ?: continue
                repo.saveParsedSets(parsed, id)
                workouts.update(w.copy(status = "COMPLETED", endedAt = id + end * 1000L,
                    updatedAt = maxOf(w.updatedAt, AppClock.nowMillis())))
                changed++
            }
            changed
        }
    }
}
