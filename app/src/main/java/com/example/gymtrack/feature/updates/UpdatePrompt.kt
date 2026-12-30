package com.example.gymtrack.feature.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.gymtrack.BuildConfig
import com.example.gymtrack.feature.settings.NavRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun Context.updatePrefs() = getSharedPreferences("tester_updates", Context.MODE_PRIVATE)
private const val DAY = 86_400_000L
private var manualCheck by mutableIntStateOf(0)

@Composable
internal fun UpdateSettings() {
    val context = LocalContext.current
    val prefs = remember(context) { context.updatePrefs() }
    var auto by remember { mutableStateOf(prefs.getBoolean("automatic", true)) }
    NavRow("Check for updates", subtitle = "Tester build ${BuildConfig.VERSION_CODE}", onClick = { manualCheck++ })
    NavRow("Automatic checks", subtitle = if (auto) "Daily via GitHub · Tap to turn off" else "Off · Tap to enable",
        showChevron = false, onClick = {
            auto = !auto
            prefs.edit().putBoolean("automatic", auto).apply()
        })
}

@Composable
internal fun UpdatePrompt(canPrompt: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { context.updatePrefs() }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<TesterUpdate?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var ready by remember { mutableStateOf<Intent?>(null) }
    var asked by remember { mutableIntStateOf(manualCheck) }
    var manual by remember { mutableStateOf(false) }

    fun openInstaller() {
        val intent = ready ?: return
        try {
            context.startActivity(intent)
            update = null
            message = null
            ready = null
        } catch (_: Exception) { message = "Could not open the Android installer." }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) openInstaller()
        else message = "Installation was not allowed. Your current version is unchanged."
    }
    fun install() {
        if (context.packageManager.canRequestPackageInstalls()) openInstaller()
        else try {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
        } catch (_: Exception) { message = "Android prevented opening installation settings." }
    }

    LaunchedEffect(owner, manualCheck) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val requested = manualCheck != asked
            if (requested && update != null && !busy) {
                asked = manualCheck
                manual = true
                return@repeatOnLifecycle
            }
            if (busy || update != null || message != null) return@repeatOnLifecycle
            val now = System.currentTimeMillis()
            if (!requested && (!prefs.getBoolean("automatic", true) ||
                    now - prefs.getLong("checked", 0) in 0 until DAY)) return@repeatOnLifecycle
            asked = manualCheck
            manual = requested
            if (requested) message = "Checking for updates…"
            busy = true
            prefs.edit().putLong("checked", now).apply()
            try {
                update = TesterUpdates.check()
                message = if (requested && update == null) "No newer tester build is available." else null
            } catch (cancelled: CancellationException) {
                message = null
                throw cancelled
            } catch (_: Exception) {
                if (requested) message = "Could not check for updates. Try again when online."
            } finally { busy = false }
        }
    }

    if ((!manual && !canPrompt) || (message == null && update == null)) return
    fun dismiss() {
        if (!busy) { update = null; message = null; ready = null; progress = -1 }
    }
    val next = update
    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text(if (next == null) "App updates" else "Update available") },
        text = { Text(when {
            progress >= 0 -> "Downloading and verifying… $progress%"
            message != null -> message.orEmpty()
            else -> "Build ${next?.code} · ${((next?.size ?: 0) + 999999) / 1000000} MB\n\nAndroid will ask you to confirm the update. The first time, allow installs from this app. Your workout database stays in place."
        }) },
        confirmButton = {
            if (next != null) TextButton(enabled = !busy, onClick = {
                if (ready != null) install() else scope.launch {
                    busy = true
                    progress = 0
                    try {
                        ready = TesterUpdates.installer(context, next) { progress = it }
                        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) install()
                        else message = "Update verified. Tap Install to continue."
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { message = "Download or verification failed. Nothing was installed." }
                    finally { busy = false; progress = -1 }
                }
            }) { Text(if (ready == null) "Update" else "Install") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = ::dismiss) { Text(if (next == null) "Close" else "Later") } },
    )
}
