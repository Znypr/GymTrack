package com.example.gymtrack.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.gymtrack.core.data.AssistantFile
import kotlinx.coroutines.launch

@Composable
internal fun AssistantFileSettings() {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val status by AssistantFile.status.collectAsState()
    var open by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) owner.lifecycleScope.launch { AssistantFile.connect(context, uri) }
    }
    NavRow("Assistant summary", onClick = { open = true }, subtitle = if (status.startsWith("Off")) "Off · no automatic Drive updates" else status)
    if (!open) return
    val connected = AssistantFile.enabled(context)
    var indexed by remember(connected) { mutableStateOf(AssistantFile.indexed(context)) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Automatic workout summary") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Choose a private Google Drive folder in the Android file picker. The app rewrites one new text file with your latest 90 finished workouts when it opens and when history changes. This includes older sessions counted as finished in History.\n\nIncludes dates, times, categories, exercise names, set counts and top sets. Excludes free-text notes and backups. Anyone with file access can read it. Connect your assistant to Drive separately.\n\nDrive handles uploads. Check the file in Drive. Turning off updates leaves the file there.\n\n$status")
                if (connected) {
                    Text("Optional v2 adds stable IDs for all finished workouts and revision codes for the latest 90. Older exercise details stay private. Use only with a compatible reader.")
                    TextButton(onClick = {
                        owner.lifecycleScope.launch {
                            AssistantFile.setIndexed(context, !indexed)
                            indexed = AssistantFile.indexed(context)
                        }
                    }) { Text(if (indexed) "Switch to original format" else "Enable v2 history index") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                open = false
                if (connected) AssistantFile.retry() else create.launch("ZnyprFit-training.txt")
            }) { Text(if (connected) "Refresh now" else "Choose file location") }
        },
        dismissButton = {
            TextButton(onClick = {
                open = false
                if (connected) owner.lifecycleScope.launch { AssistantFile.disconnect(context) }
            }) { Text(if (connected) "Turn off" else "Cancel") }
        },
    )
}
