package com.example.gymtrack.feature.editor

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.gymtrack.MainActivity
import com.example.gymtrack.R
import com.example.gymtrack.core.data.WeightUnit
import com.example.gymtrack.feature.editor.components.WorkoutTimerUi
import com.example.gymtrack.feature.settings.NavRow
import com.example.gymtrack.feature.suggest.LoadUnit
import kotlinx.coroutines.launch

private const val CHANNEL = "workout_clock"
private const val ID = 4701
private fun Context.options() = getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
private fun Context.allowed() = NotificationManagerCompat.from(this).areNotificationsEnabled() &&
    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

@Composable
internal fun NotificationSwitch(closeMenu: (() -> Unit)? = null) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(context.options().getBoolean("enabled", false) && context.allowed()) }
    fun set(value: Boolean) {
        enabled = value
        context.options().edit().putBoolean("enabled", value).apply()
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        set(granted)
        closeMenu?.invoke()
    }
    fun toggle() {
        when {
            enabled -> set(false)
            context.allowed() -> set(true)
            Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> {
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            else -> context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        closeMenu?.invoke()
    }
    val label = "Lock screen timer · " + if (enabled) "On" else "Off"
    if (closeMenu == null) NavRow(label, onClick = ::toggle, subtitle = "Start and end sets while the editor is open", showChevron = false)
    else DropdownMenuItem(text = { Text(label) }, onClick = ::toggle)
}

private data class ClockView(val row: Long, val anchor: Long?, val action: String, val suggestion: String?, val measured: Boolean)

private fun NoteEditorState.clockView(unit: LoadUnit): ClockView? {
    if (!canTimeSet) return null
    val timing = pendingTiming
    val waiting = timing?.endMillis != null
    val empty = lines.last().text.value.text.isBlank()
    return ClockView(lines.last().id, timing?.endMillis ?: timing?.startMillis ?: lastSetEnd,
        when { timing == null -> "Start set"; !waiting -> "End set"; empty -> "Enter reps"; else -> "Log set" },
        if (waiting && empty) ghostSuggestion(lines.lastIndex)?.next?.entry(unit) else null,
        timing != null || latestSetId?.let { this.timing(it)?.endMillis } != null)
}

/** The live editor owns the action targets. A stale action cannot log against a newer row. */
@SuppressLint("MissingPermission")
@Composable
internal fun SetNotification(state: NoteEditorState, timer: WorkoutTimerUi, unit: WeightUnit) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val loadUnit = if (unit == WeightUnit.LB) LoadUnit.LB else LoadUnit.KG
    DisposableEffect(state, timer, owner, loadUnit) {
        val prefs = context.options()
        val manager = context.getSystemService(NotificationManager::class.java)
        val enabled = mutableStateOf(prefs.getBoolean("enabled", false))
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ -> enabled.value = p.getBoolean("enabled", false) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        val action = context.packageName + ".SET_CLOCK." + java.util.UUID.randomUUID()
        var issued: ClockView? = null
        var token = 0
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val shown = issued ?: return
                if (!enabled.value || !timer.isRunning || intent.getIntExtra("token", -1) != token ||
                    state.clockView(loadUnit) != shown) return
                issued = null
                when (shown.action) {
                    "Start set", "End set" -> state.toggleSetClock(commitFilled = false)
                    "Log set" -> state.onKeypadNext()
                    "Enter reps" -> shown.suggestion?.let { if (state.applySuggestion(shown.row, it)) state.onKeypadNext() }
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        val job = owner.lifecycleScope.launch {
            snapshotFlow { if (enabled.value && timer.isRunning) state.clockView(loadUnit) else null }.collect { view ->
                issued = view
                if (view == null || !context.allowed()) {
                    manager.cancel(ID)
                    return@collect
                }
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "Workout timer", NotificationManager.IMPORTANCE_LOW))
                val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                val open = PendingIntent.getActivity(context, ID, Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags)
                val title = when (view.action) {
                    "End set" -> "Set in progress"
                    "Log set", "Enter reps" -> "Rest · record your set"
                    else -> if (view.anchor == null) "Ready for your first set" else if (view.measured) "Rest" else "Since last log"
                }
                val builder = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_set_clock).setContentTitle(title).setContentIntent(open)
                    .setContentText("Tap to return to your workout").setOnlyAlertOnce(true)
                    .setSilent(true).setOngoing(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setShowWhen(view.anchor != null).setUsesChronometer(view.anchor != null)
                    .setTimeoutAfter(3600000L)
                view.anchor?.let { builder.setWhen(it) }
                if (view.action != "Enter reps" || view.suggestion != null) {
                    token++
                    val command = Intent(action).setPackage(context.packageName).putExtra("token", token)
                    val tap = PendingIntent.getBroadcast(context, token, command, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
                    builder.addAction(0, view.suggestion?.let { "Log $it" } ?: view.action, tap)
                }
                runCatching { manager.notify(ID, builder.build()) }
            }
        }
        onDispose {
            job.cancel()
            context.unregisterReceiver(receiver)
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            manager.cancel(ID)
        }
    }
}
