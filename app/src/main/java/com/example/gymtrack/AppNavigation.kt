package com.example.gymtrack

import com.example.gymtrack.core.data.Settings
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.gymtrack.core.ui.components.ActiveWorkoutBar
import com.example.gymtrack.core.ui.components.AppIcon
import com.example.gymtrack.core.ui.components.BottomNavBar
import com.example.gymtrack.core.ui.components.NavItem
import com.example.gymtrack.core.ui.theme.GymTrackTheme
import com.example.gymtrack.feature.home.ActiveWorkoutInfo
import com.example.gymtrack.core.time.AppClock
import com.example.gymtrack.core.timer.NoteTimerState
import com.example.gymtrack.feature.home.categoryLook
import com.example.gymtrack.feature.home.formatElapsedClock
import com.example.gymtrack.feature.home.shortName

/** The four main destinations share the active workout bar. The editor stays full screen. */
object AppRoutes {
    const val TODAY = "today"
    const val HISTORY = "history"

    const val PROGRESS = "progress"
    const val EDITOR = "editor?noteId={noteId}"
    const val SETTINGS = "settings"

    /** Kept for old links; Progress shows the same screen. */
    const val STATS = "stats"

    val TABS = listOf(TODAY, HISTORY, PROGRESS, SETTINGS)

    fun editor(noteId: Long): String = "editor?noteId=$noteId"
}

const val APP_BOTTOM_NAV_TEST_TAG = "app-bottom-nav"
const val ACTIVE_WORKOUT_BAR_TEST_TAG = "active-workout-bar"

internal val TAB_ITEMS = listOf(
    NavItem("Today", AppIcon.TODAY),
    NavItem("History", AppIcon.HISTORY),
    NavItem("Progress", AppIcon.PROGRESS),
    NavItem("Settings", AppIcon.SETTINGS),
)

/**
 * The bottom of every tab, in the thumb zone: the active-workout bar (#293) while a workout runs,
 * then the bottom navigation.
 */
@Composable
internal fun TabChrome(
    selectedRoute: String?,
    active: ActiveWorkoutInfo?,
    timer: NoteTimerState,
    settings: Settings,
    onResume: (Long) -> Unit,
    onSelectTab: (String) -> Unit,
) {
    val tokens = GymTrackTheme.tokens
    Column(Modifier.fillMaxWidth()) {
        if (active != null) {
            // Ticks here only, so the once-a-second redraw stays inside the bar.
            var nowMillis by remember { mutableLongStateOf(AppClock.nowMillis()) }
            LaunchedEffect(active.timestamp, active.isRunning) {
                nowMillis = AppClock.nowMillis()
                while (active.isRunning) {
                    delay(1_000L)
                    nowMillis = AppClock.nowMillis()
                }
            }
            val elapsed = formatElapsedClock(timer.elapsedSeconds(nowMillis))
            val (kind, custom) = active.note.categoryLook(settings)
            ActiveWorkoutBar(
                category = kind,
                title = active.note.shortName(),
                elapsed = elapsed,
                onResume = { onResume(active.timestamp) },
                customColor = custom,
                modifier = Modifier
                    .padding(horizontal = tokens.spacing.xs, vertical = tokens.spacing.xxs)
                    .testTag(ACTIVE_WORKOUT_BAR_TEST_TAG),
            )
        }
        BottomNavBar(
            items = TAB_ITEMS,
            selectedIndex = AppRoutes.TABS.indexOf(selectedRoute).coerceAtLeast(0),
            onSelect = { index -> onSelectTab(AppRoutes.TABS[index]) },
            modifier = Modifier.testTag(APP_BOTTOM_NAV_TEST_TAG),
        )
    }
}
