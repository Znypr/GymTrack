package com.example.gymtrack.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val timestamp: Long,
    val title: String,
    val text: String,
    val categoryName: String?,
    val categoryColor: Long?,
    val learnings: String?,
    val rowMetadata: String? = null,
)

data class ExerciseWithCount(
    val exerciseId: Long,
    val name: String,
    val setTotalCount: Int,
)

data class ExerciseProgressOptionRow(
    val exerciseId: Long,
    val name: String,
    val modifier: String?,
    val brand: String?,
    val isUnilateral: Boolean,
    val setTotalCount: Int,
)

data class ExerciseProgressVariant(
    val key: String,
    val label: String,
    val labels: List<String>,
    val setTotalCount: Int,
)

data class ExerciseGroupWithCount(
    val exerciseIds: List<Long>,
    val name: String,
    val setTotalCount: Int,
    val variants: List<ExerciseProgressVariant> = emptyList(),
)

data class ExerciseProgressHistoryRow(
    val originTimestamp: Long,
    val exerciseName: String,
    val modifier: String?,
    val brand: String?,
    val isUnilateral: Boolean,
    /** Sum of weight × reps in kilograms; rows stored in lb are converted per set by the query. */
    val totalVolume: Float,
    val totalReps: Int,
)

data class ExerciseProgressSeries(
    val key: String,
    val label: String,
    val labels: List<String>,
    val points: List<GraphPoint>,
)

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val exerciseId: Long = 0,
    val name: String,
    val parentId: Long? = null,
    /** Free text from early versions. Kept for backups only; muscle stats use `core/muscle` (#309). */
    @Deprecated("Free text, never read for muscle stats; use MuscleResolver / WorkoutRepository.exerciseMuscleMapping (#309)")
    val muscleGroup: String?,
    val aliases: String,
)

@Entity(
    tableName = "sets",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["exerciseId"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["exerciseId"]), Index(value = ["workoutId"])],
)
data class SetEntity(
    @PrimaryKey(autoGenerate = true) val setId: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val weight: Float,
    val reps: Int,
    val isUnilateral: Boolean,
    val modifier: String? = null,
    val brand: String? = null,
    val relativeTime: String? = null,
    val absoluteTime: String? = null,
    val weightUnit: String = WeightUnit.KG.storageValue,
    /** [SetType] storage value (#306); stats, PRs and volume count WORKING rows only. */
    val setType: String = SetType.WORKING.storageValue,
    /** [SetTypeSource] storage value: INFERRED by [SetTypeInference] or set by the USER. */
    val setTypeSource: String = SetTypeSource.INFERRED.storageValue,
    /** Seconds since the previous set of the same exercise block; null when unknown (#306). */
    val restSeconds: Int? = null,
)

data class GraphPoint(val originTimestamp: Long, val avgVal: Float)

/**
 * One legacy `sets` row's unit and set type, for Stats unit resolution and user set-type
 * overrides (docs/STATS_RULES.md).
 */
data class StoredSetUnitRow(
    val workoutId: Long,
    val weightUnit: String,
    val setType: String = SetType.WORKING.storageValue,
    val setTypeSource: String = SetTypeSource.INFERRED.storageValue,
)

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY timestamp ASC")
    fun getAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY timestamp ASC")
    suspend fun getAllForBackup(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllForRestore(notes: List<NoteEntity>)

    @Delete
    suspend fun delete(note: NoteEntity)

    @Query("DELETE FROM notes")
    suspend fun deleteAllForRestore()

    @Query("SELECT * FROM notes WHERE timestamp = :id LIMIT 1")
    suspend fun getById(id: Long): NoteEntity?

    @Query("SELECT COUNT(*) FROM notes")
    suspend fun getCount(): Int

    /** Legacy timestamps of workouts finished through the completion path (Stats rule #322). */
    @Query("SELECT legacy_timestamp FROM workouts WHERE status = 'COMPLETED' AND legacy_timestamp IS NOT NULL")
    fun observeCompletedWorkoutTimestamps(): Flow<List<Long>>

    /** Unit of every derived set row, in insertion order per workout (Stats unit rule #326). */
    @Query("SELECT workoutId, weightUnit, setType, setTypeSource FROM sets ORDER BY workoutId, setId")
    fun observeStoredSetUnits(): Flow<List<StoredSetUnitRow>>
}

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises")
    fun getAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY exerciseId")
    suspend fun getAllForBackup(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): ExerciseEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllForRestore(exercises: List<ExerciseEntity>)

    @Query("DELETE FROM exercises")
    suspend fun deleteAllForRestore()

    @Query("SELECT * FROM exercises WHERE aliases LIKE '%' || :query || '%'")
    suspend fun findByAlias(query: String): List<ExerciseEntity>

    @Query(
        """
        SELECT
            T1.exerciseId,
            T1.name,
            COUNT(T2.exerciseId) AS setTotalCount
        FROM exercises AS T1
        LEFT JOIN sets AS T2 ON T1.exerciseId = T2.exerciseId AND T2.setType = 'WORKING'
        GROUP BY T1.exerciseId, T1.name
        ORDER BY setTotalCount DESC, T1.name ASC
        """,
    )
    fun getExercisesSortedByCount(): Flow<List<ExerciseWithCount>>

    @Query(
        """
        SELECT
            T1.exerciseId,
            T1.name,
            COUNT(T2.exerciseId) AS setTotalCount
        FROM exercises AS T1
        JOIN sets AS T2 ON T1.exerciseId = T2.exerciseId
        WHERE T2.workoutId >= :minTimestamp AND T2.setType = 'WORKING'
        GROUP BY T1.exerciseId, T1.name
        ORDER BY setTotalCount DESC, T1.name ASC
        """,
    )
    fun getExercisesWithCountAfter(minTimestamp: Long): Flow<List<ExerciseWithCount>>

    @Query(
        """
        SELECT
            T1.exerciseId,
            T1.name,
            T2.modifier,
            T2.brand,
            T2.isUnilateral,
            COUNT(T2.setId) AS setTotalCount
        FROM exercises AS T1
        JOIN sets AS T2 ON T1.exerciseId = T2.exerciseId
        WHERE T2.setType = 'WORKING'
        GROUP BY T1.exerciseId, T1.name, T2.modifier, T2.brand, T2.isUnilateral
        ORDER BY setTotalCount DESC, T1.name ASC
        """,
    )
    fun getExerciseProgressOptions(): Flow<List<ExerciseProgressOptionRow>>

    @Query(
        """
        SELECT
            T1.exerciseId,
            T1.name,
            T2.modifier,
            T2.brand,
            T2.isUnilateral,
            COUNT(T2.setId) AS setTotalCount
        FROM exercises AS T1
        JOIN sets AS T2 ON T1.exerciseId = T2.exerciseId
        WHERE T2.workoutId >= :minTimestamp AND T2.setType = 'WORKING'
        GROUP BY T1.exerciseId, T1.name, T2.modifier, T2.brand, T2.isUnilateral
        ORDER BY setTotalCount DESC, T1.name ASC
        """,
    )
    fun getExerciseProgressOptionsAfter(minTimestamp: Long): Flow<List<ExerciseProgressOptionRow>>
}

@Dao
interface SetDao {
    @Query("""SELECT * FROM sets WHERE workoutId IN (
        SELECT DISTINCT workoutId FROM sets WHERE workoutId < :before ORDER BY workoutId DESC LIMIT 120
    ) ORDER BY workoutId DESC, setId""")
    suspend fun coachingSets(before: Long): List<SetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<SetEntity>)

    @Query("SELECT * FROM sets ORDER BY setId")
    suspend fun getAllForBackup(): List<SetEntity>

    @Query("DELETE FROM sets")
    suspend fun deleteAllForRestore()

    @Query("DELETE FROM sets WHERE workoutId = :workoutId")
    suspend fun deleteSetsForWorkout(workoutId: Long)

    @Query("DELETE FROM sets WHERE workoutId NOT IN (SELECT timestamp FROM notes)")
    suspend fun deleteOrphanedSets()

    @Query("SELECT COUNT(*) FROM sets")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM sets WHERE workoutId = :workoutId")
    suspend fun countForWorkout(workoutId: Long): Int

    @Query("SELECT * FROM sets WHERE workoutId = :workoutId ORDER BY setId")
    suspend fun getForWorkout(workoutId: Long): List<SetEntity>

    @Query("UPDATE sets SET setType = :setType, setTypeSource = :source, restSeconds = :restSeconds WHERE setId = :setId")
    suspend fun updateSetType(setId: Long, setType: String, source: String, restSeconds: Int?)

    /** Rep-weighted average weight per workout, in KILOGRAMS (lb rows converted per set). */
    @Query(
        """
        SELECT
            workoutId AS originTimestamp,
            CAST(SUM(weight * reps * (CASE WHEN UPPER(weightUnit) IN ('LB', 'LBS') THEN 0.45359237 ELSE 1.0 END)) AS REAL) / SUM(reps) AS avgVal
        FROM sets
        WHERE exerciseId = :exerciseId AND setType = 'WORKING'
        GROUP BY workoutId
        ORDER BY workoutId ASC
        """,
    )
    fun getAverageWeightHistory(exerciseId: Long): Flow<List<GraphPoint>>

    /** Rep-weighted average weight per workout, in KILOGRAMS (lb rows converted per set). */
    @Query(
        """
        SELECT
            workoutId AS originTimestamp,
            CAST(SUM(weight * reps * (CASE WHEN UPPER(weightUnit) IN ('LB', 'LBS') THEN 0.45359237 ELSE 1.0 END)) AS REAL) / SUM(reps) AS avgVal
        FROM sets
        WHERE exerciseId IN (:exerciseIds) AND setType = 'WORKING'
        GROUP BY workoutId
        ORDER BY workoutId ASC
        """,
    )
    fun getAverageWeightHistoryForExercises(exerciseIds: List<Long>): Flow<List<GraphPoint>>

    /** Per-workout volume in KILOGRAM-reps: each lb row is converted before summing (#326). */
    @Query(
        """
        SELECT
            T1.workoutId AS originTimestamp,
            T2.name AS exerciseName,
            T1.modifier AS modifier,
            T1.brand AS brand,
            T1.isUnilateral AS isUnilateral,
            CAST(SUM(T1.weight * T1.reps * (CASE WHEN UPPER(T1.weightUnit) IN ('LB', 'LBS') THEN 0.45359237 ELSE 1.0 END)) AS REAL) AS totalVolume,
            SUM(T1.reps) AS totalReps
        FROM sets AS T1
        JOIN exercises AS T2 ON T1.exerciseId = T2.exerciseId
        WHERE T1.exerciseId IN (:exerciseIds) AND T1.setType = 'WORKING'
        GROUP BY T1.workoutId, T2.name, T1.modifier, T1.brand, T1.isUnilateral
        ORDER BY T1.workoutId ASC
        """,
    )
    fun getProgressHistoryRowsForExercises(exerciseIds: List<Long>): Flow<List<ExerciseProgressHistoryRow>>

    @Transaction
    suspend fun replaceSetsForWorkout(workoutId: Long, sets: List<SetEntity>) {
        deleteSetsForWorkout(workoutId)
        if (sets.isNotEmpty()) {
            insertSets(sets)
        }
    }
}

const val NOTE_DATABASE_VERSION = 15

@Database(
    entities = [
        NoteEntity::class,
        ExerciseEntity::class,
        SetEntity::class,
        CanonicalCategoryEntity::class,
        CanonicalExerciseEntity::class,
        CanonicalExerciseAliasEntity::class,
        CanonicalWorkoutEntity::class,
        CanonicalWorkoutExerciseEntity::class,
        CanonicalWorkoutSetEntity::class,
        TrainingSummaryOutboxEntity::class,
        ExerciseRecentEntity::class,
        MuscleWeekEntity::class,
        DerivedIndexStateEntity::class,
        ExerciseMuscleEntity::class,
    ],
    version = NOTE_DATABASE_VERSION,
)
abstract class NoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun setDao(): SetDao
    abstract fun canonicalCategoryDao(): CanonicalCategoryDao
    abstract fun canonicalExerciseDao(): CanonicalExerciseDao
    abstract fun canonicalWorkoutDao(): CanonicalWorkoutDao
    abstract fun canonicalWorkoutExerciseDao(): CanonicalWorkoutExerciseDao
    abstract fun canonicalWorkoutSetDao(): CanonicalWorkoutSetDao
    abstract fun backupDao(): BackupDao
    abstract fun trainingSummaryOutboxDao(): TrainingSummaryOutboxDao
    abstract fun derivedIndexDao(): DerivedIndexDao
    abstract fun exerciseMuscleDao(): ExerciseMuscleDao

    companion object {
        @Volatile
        private var INSTANCE: NoteDatabase? = null

        fun getDatabase(context: Context): NoteDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    NoteDatabase::class.java,
                    "note_database",
                )
                    .addMigrations(*ALL_DATABASE_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
