package com.example.gymtrack.feature.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.gymtrack.core.backup.RollingBackups
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

@Composable
internal fun RecoverySettings() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val files by RollingBackups.copies.collectAsState()
    val status by RollingBackups.status.collectAsState()
    var open by remember { mutableStateOf(false) }
    var selected by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val file = files.find { it.name == selected }
        owner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(file).inputStream().use { src ->
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out -> src.copyTo(out) }
                    }
                }
            }
            Toast.makeText(context, if (result.isSuccess) "Copy exported" else "Could not export copy", Toast.LENGTH_LONG).show()
        }
    }
    NavRow("Automatic backups", subtitle = status, onClick = { open = true })
    if (!open) return
    var enabled by remember { mutableStateOf(RollingBackups.enabled(context)) }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("Recovery copies") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Keeps seven private copies as finished workouts change. Uninstalling removes them. Copies may include deleted workouts and notes. Pausing keeps existing copies.")
                TextButton(onClick = { enabled = !enabled; RollingBackups.switch(context, enabled) }) {
                    Text(if (enabled) "Pause automatic backups" else "Enable automatic backups")
                }
                Text("Export a copy to keep it outside the app. Use Restore from backup to recover it.")
                files.forEach { file ->
                    TextButton(onClick = { selected = file.name; export.launch(file.name) }) {
                        Text("Export · " + DateFormat.getDateTimeInstance().format(Date(file.lastModified())))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("Done") } })
}
