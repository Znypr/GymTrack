package com.example.gymtrack

import android.os.Bundle
import android.widget.Toast
import com.example.gymtrack.core.data.TargetedCompletion
import com.example.gymtrack.core.timer.NoteTimerStore
import kotlinx.coroutines.flow.first
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.example.gymtrack.core.backup.BackupRepository
import com.example.gymtrack.core.data.NoteDatabase
import com.example.gymtrack.core.data.SettingsSession
import com.example.gymtrack.core.data.SettingsStore
import com.example.gymtrack.core.data.WorkoutRepository
import com.example.gymtrack.core.data.repository.NoteRepository
import com.example.gymtrack.core.data.transition.CanonicalImportRunner
import com.example.gymtrack.core.ui.theme.GymTrackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private suspend fun repairReviewedSessions(db: NoteDatabase) {
        val prefs = getSharedPreferences("history_repair", MODE_PRIVATE)
        val message = try {
            if (TargetedCompletion.ASSET !in assets.list("").orEmpty()) return
            val keys = assets.open(TargetedCompletion.ASSET).bufferedReader().use { it.readLines().toSet() }
            val key = keys.sorted().joinToString().hashCode().toString()
            if (prefs.getBoolean(key, false)) return
            val active = NoteTimerStore.observe(applicationContext).first().activeNoteTimestamp
            val count = TargetedCompletion.apply(db, keys, active)
            if (active == null || db.noteDao().getById(active)?.let { TargetedCompletion.fingerprint(it) in keys } != true) {
                prefs.edit().putBoolean(key, true).apply()
            }
            "Finished $count of ${keys.size} reviewed workouts. Active, edited or already finished sessions were skipped."
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            Log.e("HistoryRepair", "Could not finish reviewed sessions", error)
            "History repair failed. It will retry next launch."
        }
        withContext(Dispatchers.Main) { Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show() }
    }

    override fun onResume() {
        super.onResume()
        com.example.gymtrack.core.data.AssistantFile.resumeIfFailed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = NoteDatabase.getDatabase(applicationContext)
        val noteRepository = NoteRepository(db.noteDao())
        val workoutRepository = WorkoutRepository(db)
        val backupRepository = BackupRepository(db)
        val canonicalImportRunner = CanonicalImportRunner(db)

        // #291: settings are loaded once before anything is rendered or saved. The session
        // never writes on load, so stored settings cannot be replaced by defaults.
        val settingsSession = SettingsSession(
            scope = lifecycleScope,
            load = { SettingsStore.load(applicationContext) },
            save = { settings -> SettingsStore.save(applicationContext, settings) },
            onLoadError = { error -> Log.e("Settings", "Could not read stored settings", error) },
        )
        settingsSession.start()
        lifecycleScope.launch(Dispatchers.IO) {
            com.example.gymtrack.core.data.AssistantFile.observe(applicationContext, db)
        }

        lifecycleScope.launch(Dispatchers.IO) {
            com.example.gymtrack.core.backup.RollingBackups.observe(applicationContext, db, backupRepository)
        }
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    runCatching { workoutRepository.checkAndMigrate() }
                        .onFailure { error ->
                            Log.e("LegacyStats", "Legacy workout statistics compatibility repair failed", error)
                        }

                    runCatching { canonicalImportRunner.run() }
                        .onFailure { error ->
                            Log.e("CanonicalImport", "Canonical workout import failed", error)
                        }
                    if (BuildConfig.BUILD_TYPE == "releaseCheck") repairReviewedSessions(db)
                }
            }

            val loadedSettings by settingsSession.settings.collectAsState()
            // Render nothing until stored settings are known: avoids the dark/light flash.
            val settings = loadedSettings ?: return@setContent

            GymTrackTheme(themeChoice = settings.themeChoice) {
                val navController = rememberNavController()

                NavigationHost(
                    navController = navController,
                    settings = settings,
                    onSettingsUpdate = { newSettings -> settingsSession.update(newSettings) },
                    noteRepository = noteRepository,
                    workoutRepository = workoutRepository,
                    backupRepository = backupRepository,
                )
            }
        }
    }
}
