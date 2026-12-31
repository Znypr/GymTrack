package com.example.gymtrack.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val SUMMARY_COMPLETE = """status = 'COMPLETED'
              OR EXISTS (SELECT 1 FROM sets WHERE sets.workoutId = workouts.legacy_timestamp)"""
private const val SUMMARY_ROWS = """
        SELECT w.id AS workoutId, w.started_at AS startMs, w.ended_at AS endMs, c.name AS category,
               we.position AS position, e.canonical_name AS exercise,
               s.repetitions AS reps, s.weight AS weight, s.weight_unit AS unit,
               s.duration_seconds AS seconds, s.performed_at_offset_seconds AS `offset`
        FROM (SELECT * FROM workouts WHERE $SUMMARY_COMPLETE
              ORDER BY started_at DESC, id LIMIT 90) AS w
        LEFT JOIN categories c ON c.id = w.category_id
        LEFT JOIN workout_exercises we ON we.workout_id = w.id
        LEFT JOIN canonical_exercises e ON e.id = we.exercise_id
        LEFT JOIN workout_sets s ON s.workout_exercise_id = we.id
        ORDER BY w.started_at DESC, w.id, we.position, s.position
    """

data class BackupRevision(val stamp: Long, val changed: Long)

@Dao
interface CanonicalWorkoutDao {
    /** Match History and Stats for older finished workouts with derived sets. Omit raw notes. */
    @Query(SUMMARY_ROWS)
    suspend fun summaryRows(): List<AssistantRow>

    @Query("SELECT id FROM workouts WHERE " + SUMMARY_COMPLETE + " ORDER BY id")
    suspend fun completedSummaryIds(): List<String>

    @Query(SUMMARY_ROWS)
    fun observeAssistantRows(): Flow<List<AssistantRow>>

    @Query("""SELECT legacy_timestamp AS stamp, updated_at AS changed FROM workouts
              WHERE legacy_timestamp IS NOT NULL AND (status = 'COMPLETED' OR EXISTS (
                  SELECT 1 FROM sets WHERE sets.workoutId = workouts.legacy_timestamp))
              ORDER BY legacy_timestamp""")
    fun backupRevisions(): Flow<List<BackupRevision>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(workout: CanonicalWorkoutEntity): Long

    @Update
    suspend fun update(workout: CanonicalWorkoutEntity)

    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CanonicalWorkoutEntity?

    @Query("SELECT * FROM workouts WHERE legacy_timestamp = :legacyTimestamp LIMIT 1")
    suspend fun getByLegacyTimestamp(legacyTimestamp: Long): CanonicalWorkoutEntity?

    @Query("SELECT * FROM workouts WHERE legacy_timestamp IS NOT NULL")
    suspend fun getLegacyBacked(): List<CanonicalWorkoutEntity>

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT id FROM workouts WHERE legacy_timestamp IS NOT NULL ORDER BY started_at, id")
    suspend fun getLegacyBackedWorkoutIds(): List<String>

    @Query("SELECT COUNT(*) FROM workouts")
    suspend fun getCount(): Int

    /** Finish time (`ended_at`) of every completed legacy-backed workout, for the Home cards. */
    @Query(
        "SELECT legacy_timestamp AS legacyTimestamp, ended_at AS endedAt FROM workouts " +
            "WHERE status = 'COMPLETED' AND legacy_timestamp IS NOT NULL AND ended_at IS NOT NULL",
    )
    fun observeCompletedEndTimes(): Flow<List<CompletedWorkoutEndTime>>
}

data class CompletedWorkoutEndTime(
    val legacyTimestamp: Long,
    val endedAt: Long,
)

@Dao
interface CanonicalWorkoutExerciseDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(workoutExercises: List<CanonicalWorkoutExerciseEntity>)

    @Query("DELETE FROM workout_exercises WHERE workout_id = :workoutId")
    suspend fun deleteForWorkout(workoutId: String)

    @Query("SELECT * FROM workout_exercises WHERE workout_id = :workoutId ORDER BY position, id")
    suspend fun getForWorkout(workoutId: String): List<CanonicalWorkoutExerciseEntity>

    @Query("SELECT COUNT(*) FROM workout_exercises")
    suspend fun getCount(): Int
}

@Dao
interface CanonicalWorkoutSetDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(workoutSets: List<CanonicalWorkoutSetEntity>)

    @Query(
        """
        SELECT workout_sets.*
        FROM workout_sets
        INNER JOIN workout_exercises
            ON workout_exercises.id = workout_sets.workout_exercise_id
        WHERE workout_exercises.workout_id = :workoutId
        ORDER BY workout_exercises.position, workout_sets.position, workout_sets.id
        """,
    )
    suspend fun getForWorkout(workoutId: String): List<CanonicalWorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE workout_exercise_id IN (:workoutExerciseIds) ORDER BY workout_exercise_id, position")
    suspend fun getForWorkoutExercises(workoutExerciseIds: List<String>): List<CanonicalWorkoutSetEntity>

    @Query("SELECT COUNT(*) FROM workout_sets")
    suspend fun getCount(): Int
}
