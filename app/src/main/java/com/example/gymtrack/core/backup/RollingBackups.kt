package com.example.gymtrack.core.backup

import android.content.Context
import com.example.gymtrack.BuildConfig
import com.example.gymtrack.core.data.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Private recovery points, independent of the assistant file and Android cloud backup. */
internal object RollingBackups {
    private val gate = Mutex()
    val copies = MutableStateFlow<List<File>>(emptyList())
    val status = MutableStateFlow("Checking recovery copies…")
    private val refresh = MutableStateFlow(0)
    private fun prefs(c: Context) = c.getSharedPreferences("recovery", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun switch(c: Context, enabled: Boolean) {
        prefs(c).edit().putBoolean("enabled", enabled).apply()
        refresh.value++
    }

    internal fun points(dir: File) = dir.listFiles().orEmpty().filter {
        it.isFile && it.name.matches(Regex("""recovery-[0-9]+\.gymtrack-backup"""))
    }.sortedByDescending { it.name }

    internal fun write(dir: File, data: GymTrackBackupPayload, now: Long) {
        dir.mkdirs()
        val tmp = File.createTempFile("writing-", ".tmp", dir)
        try {
            val manifest = tmp.outputStream().use {
                BackupArchive.write(it, data, BuildConfig.VERSION_NAME, NOTE_DATABASE_VERSION, now)
            }
            check(tmp.inputStream().use { BackupArchive.read(it) }.manifest == manifest)
            val file = File(dir, "recovery-$now.gymtrack-backup")
            check(!file.exists() && tmp.renameTo(file))
            points(dir).drop(7).forEach { check(it.delete()) }
        } finally { tmp.delete() }
    }

    @OptIn(FlowPreview::class)
    suspend fun observe(c: Context, db: NoteDatabase, repo: BackupRepository) {
        val dir = File(c.noBackupFilesDir, "recovery")
        val store = prefs(c)
        copies.value = points(dir)
        combine(db.canonicalWorkoutDao().backupRevisions().distinctUntilChanged(), refresh) { revisions, _ -> revisions }
            .debounce(1800).conflate().onEach { revisions ->
                gate.withLock {
                    if (!enabled(c)) { status.value = "Paused"; return@withLock }
                    if (revisions.isEmpty()) { status.value = "Waiting for a finished workout"; return@withLock }
                    val token = revisions.joinToString { "${it.stamp}:${it.changed}" }
                    if (copies.value.isEmpty() || store.getString("revision", null) != token) {
                        val data = repo.snapshot(SettingsStore.load(c))
                        if (data.legacyNotes.isEmpty() || !enabled(c)) return@withLock
                        write(dir, data, System.currentTimeMillis())
                        store.edit().putString("revision", token).apply()
                    }
                    copies.value = points(dir)
                    status.value = "On · ${copies.value.size} of 7 copies on this phone"
                }
            }.retryWhen { _, attempt ->
                status.value = "Backup failed · check free space"
                if (attempt < 2) { delay(15_000); true } else false
            }.catch { status.value = "Backup unavailable · reopen to retry" }.collect()
    }
}
