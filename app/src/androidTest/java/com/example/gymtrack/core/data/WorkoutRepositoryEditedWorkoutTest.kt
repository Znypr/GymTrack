package com.example.gymtrack.core.data

import androidx.room.Room
import com.example.gymtrack.core.data.repository.toDomainModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.gymtrack.core.time.AppClock
import com.example.gymtrack.core.time.Clock
import com.example.gymtrack.core.time.SystemWallClock
import com.example.gymtrack.core.util.buildNoteRowMetadata
import com.example.gymtrack.domain.model.WorkoutStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** #325 and #323 on real Room: editing a finished workout refreshes Stats data and keeps Finish. */
@RunWith(AndroidJUnit4::class)
class WorkoutRepositoryEditedWorkoutTest {
    private lateinit var database: NoteDatabase
    private var now = START + 60L * 60_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, NoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        AppClock.current = Clock { now }
    }

    @After
    fun tearDown() {
        AppClock.current = SystemWallClock
        database.close()
    }

    @Test
    fun finish_storesFinishTime_andEditLaterRefreshesSetsWithoutMovingIt() = runBlocking<Unit> {
        val repository = WorkoutRepository(database)
        val finishedAt = START + 58L * 60_000L
        repository.saveCompletedWorkout(note(weight = "80"), WeightUnit.KG, finishedAtMillis = finishedAt)

        val completed = database.canonicalWorkoutDao().getByLegacyTimestamp(START)!!
        assertEquals(WorkoutStatus.COMPLETED.name, completed.status)
        assertEquals(finishedAt, completed.endedAt)
        assertEquals(mapOf(START to finishedAt), repository.observeFinishTimes().first())

        // Weeks later the user corrects the weight and leaves with Back.
        now += 14L * 24L * 3_600_000L
        repository.saveEditedWorkout(note(weight = "85"), WeightUnit.KG)

        val sets = database.setDao().getAllForBackup()
        assertEquals(listOf(85f, 85f), sets.filter { it.workoutId == START }.map { it.weight })
        val edited = database.canonicalWorkoutDao().getByLegacyTimestamp(START)!!
        assertEquals(WorkoutStatus.COMPLETED.name, edited.status)
        assertEquals(finishedAt, edited.endedAt)
        assertEquals(completed.createdAt, edited.createdAt)
        assertEquals(now, edited.updatedAt)
        assertEquals(1, database.trainingSummaryOutboxDao().getPending().size)
    }

    @Test
    fun editOfAnUnfinishedPastWorkout_staysUncountedAndPartial() = runBlocking<Unit> {
        // #322: editing a never-finished workout must not turn it into a counted (finished) one.
        val repository = WorkoutRepository(database)
        database.noteDao().insert(note(weight = "80"))

        repository.saveEditedWorkout(note(weight = "82.5"), WeightUnit.KG)

        assertEquals(emptyList<Float>(), database.setDao().getAllForBackup().map { it.weight })
        assertEquals(WorkoutStatus.PARTIAL.name, database.canonicalWorkoutDao().getByLegacyTimestamp(START)!!.status)
        assertEquals("82.5", database.noteDao().getAllForBackup().single().text.substringAfterLast("8x ").trim())
    }

    @Test
    fun editOfAnOldWorkoutThatAlreadyHasSets_refreshesThem() = runBlocking<Unit> {
        // Repaired pre-Finish databases: rows exist without a COMPLETED canonical row; edits still reach Stats.
        val repository = WorkoutRepository(database)
        database.noteDao().insert(note(weight = "80"))
        repository.syncNoteToWorkout(note(weight = "80"))

        repository.saveEditedWorkout(note(weight = "82.5"), WeightUnit.KG)

        assertEquals(listOf(82.5f, 82.5f), database.setDao().getAllForBackup().map { it.weight })
    }

    @Test
    fun assistantRowsFollowFinishEditAndDeleteAndOmitDrafts() = runBlocking<Unit> {
        val repository = WorkoutRepository(database)
        val rows = database.canonicalWorkoutDao().observeAssistantRows()
        repository.saveEditedWorkout(note("40"))
        assertEquals(0, rows.first().size)
        repository.saveCompletedWorkout(note("50"))
        assertEquals(listOf(50.0, 50.0), rows.first().map { it.weight })
        val dao = database.canonicalWorkoutDao()
        val id = dao.completedSummaryIds().single()
        assertEquals(listOf(id), dao.summaryRows().map { it.workoutId }.distinct())
        repository.saveEditedWorkout(note("55"))
        assertEquals(listOf(55.0, 55.0), rows.first().map { it.weight })
        assertEquals(listOf(id), dao.completedSummaryIds())
        repository.deleteWorkout(note("55"))
        assertEquals(emptyList<String>(), dao.completedSummaryIds())
        assertEquals(0, rows.first().size)
    }

    @Test
    fun assistantRowsRecogniseLegacyCompletionOnlyWhileDerivedSetsExist() = runBlocking<Unit> {
        WorkoutRepository(database).saveCompletedWorkout(note("50"))
        database.openHelper.writableDatabase.execSQL("UPDATE workouts SET status = 'PARTIAL'")
        val rows = database.canonicalWorkoutDao().observeAssistantRows()
        assertEquals(2, rows.first().size)
        database.setDao().deleteSetsForWorkout(START)
        assertEquals(0, rows.first().size)
    }

    @Test
    fun automaticEndRejectsStaleSnapshotsAndDoesNotIncludeIdleTime() = runBlocking<Unit> {
        val repo = WorkoutRepository(database)
        val current = note("55")
        database.noteDao().insert(current)
        now += 90 * 60_000L
        val lastSet = START + 3070_000L
        assertEquals(false, repo.completeIfUnchanged(note("50").toDomainModel(), WeightUnit.KG, lastSet))
        assertEquals(false, repo.isCompleted(START))
        assertEquals(true, repo.completeIfUnchanged(current.toDomainModel(), WeightUnit.KG, lastSet))
        assertEquals(mapOf(START to lastSet), repo.observeFinishTimes().first())
        assertEquals(listOf(55f, 55f), database.setDao().getAllForBackup().map { it.weight })
        assertEquals(true, repo.completeIfUnchanged(current.toDomainModel(), WeightUnit.KG, lastSet))
        assertEquals(1, database.trainingSummaryOutboxDao().getPending().size)
        repo.deleteWorkout(current)
        assertEquals(false, repo.completeIfUnchanged(current.toDomainModel(), WeightUnit.KG, lastSet))
    }

    @Test
    fun reviewedCompletionPreservesNewerDraftAndOnlyRunsOnce() = runBlocking<Unit> {
        val repo = WorkoutRepository(database)
        val old = note("55")
        val newer = old.copy(timestamp = START + 86_400_000)
        repo.saveEditedWorkout(old)
        repo.saveEditedWorkout(newer)
        val reviewed = setOf(TargetedCompletion.fingerprint(old))
        assertEquals(0, TargetedCompletion.apply(database, reviewed, START))
        assertEquals(0, TargetedCompletion.apply(database, setOf(TargetedCompletion.fingerprint(note("70"))), null))
        assertEquals(1, TargetedCompletion.apply(database, reviewed, null))
        assertEquals(0, TargetedCompletion.apply(database, reviewed, null))
        assertEquals(newer, database.noteDao().getById(newer.timestamp))
        assertEquals(false, repo.isCompleted(newer.timestamp))
        assertEquals(listOf(55f, 55f), database.setDao().getAllForBackup().map { it.weight })
        assertEquals(mapOf(START to START + 3070_000L), repo.observeFinishTimes().first())
    }

    private fun note(weight: String) = NoteEntity(
        timestamp = START,
        title = "Push",
        text = "Bench Press\n      8x $weight\n      8x $weight",
        categoryName = "Push",
        categoryColor = 55L,
        learnings = null,
        rowMetadata = buildNoteRowMetadata(
            times = listOf("0'00''", "20'00''", "51'10''"),
            flags = List(3) { ExerciseFlag.BILATERAL },
        ),
    )

    private companion object {
        const val START = 1_800_000_000_000L
    }
}
