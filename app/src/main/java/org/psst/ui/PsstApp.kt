package org.psst.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import org.psst.domain.Alarm
import org.psst.domain.Settings
import org.psst.domain.evaluateSkip
import org.psst.service.RingingState
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface Screen {
    data object AlarmList : Screen
    data object QuickAdd : Screen
    data object AlarmEdit : Screen
    data object Rules : Screen
    data object Settings : Screen
}

private val PsstDarkColors = darkColorScheme(
    primary = Color(0xFF9CC5FF),
    onPrimary = Color(0xFF07111F),
    primaryContainer = Color(0xFF223B57),
    onPrimaryContainer = Color(0xFFD6E7FF),
    secondary = Color(0xFF7EE0C1),
    onSecondary = Color(0xFF06251D),
    secondaryContainer = Color(0xFF164237),
    onSecondaryContainer = Color(0xFFC2F5E6),
    tertiary = Color(0xFFD4BBFF),
    error = Color(0xFFFFB4AB),
    background = Color(0xFF0B1016),
    onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF0F1620),
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF1A2430),
    onSurfaceVariant = Color(0xFFB7C4D2),
    outline = Color(0xFF46586B),
)

@Composable
fun PsstTheme(content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        if (activity != null) {
            WindowCompat.setDecorFitsSystemWindows(activity.window, true)
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                show(WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        onDispose { }
    }
    MaterialTheme(colorScheme = PsstDarkColors) {
        Surface(modifier = Modifier.fillMaxSize(), color = PsstDarkColors.background, content = content)
    }
}

@Composable
fun PsstApp(
    exactAlarmsAllowed: Boolean,
    onAllowExactAlarms: () -> Unit,
    viewModel: PsstViewModel = viewModel(),
) {
    PsstTheme {
        val state by viewModel.state.collectAsState()
        val ringingAlarmId by RingingState.activeAlarmId.collectAsState()
        var screen by remember { mutableStateOf<Screen>(Screen.AlarmList) }
        var editingAlarm by remember { mutableStateOf<Alarm?>(null) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val isSkipped: (Alarm, LocalDate) -> Boolean = { alarm, date ->
            evaluateSkip(alarm, date, state.rules.filter { it.alarmId == null },
                state.rules.filter { it.alarmId == alarm.id }, state.skipDates, state.quickSkips).skipped
        }

        BackHandler(enabled = screen != Screen.AlarmList) { screen = Screen.AlarmList }

        when (screen) {
            Screen.AlarmList -> AlarmListScreen(
                state = state,
                onAdd = {
                    editingAlarm = newAlarm(state.settings)
                    screen = Screen.QuickAdd
                },
                onEdit = { alarm ->
                    editingAlarm = alarm
                    screen = Screen.AlarmEdit
                },
                onRules = { screen = Screen.Rules },
                onSettings = { screen = Screen.Settings },
                onToggle = { alarm, enabled -> viewModel.setEnabled(alarm, enabled) },
                onSkipNext = { alarm, date -> viewModel.skipNext(alarm, date) {
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        if (snackbar.showSnackbar("Skipped ${date.displayDate()}", "Undo") == SnackbarResult.ActionPerformed) {
                            viewModel.undoSkip(alarm.id, date)
                        }
                    }
                } },
                onDelete = { alarm -> viewModel.deleteAlarm(alarm) { deleted ->
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        if (snackbar.showSnackbar("Alarm deleted", "Undo") == SnackbarResult.ActionPerformed) {
                            viewModel.restoreAlarm(deleted)
                        }
                    }
                } },
                ringingAlarmId = ringingAlarmId,
                onStopRinging = { viewModel.stopRinging() },
                exactAlarmsAllowed = exactAlarmsAllowed,
                onAllowExactAlarms = onAllowExactAlarms,
                snackbarHostState = snackbar,
            )

            Screen.QuickAdd -> QuickAddAlarmDialog(
                initial = editingAlarm ?: newAlarm(state.settings),
                onSave = { alarm ->
                    viewModel.saveAlarm(alarm) { screen = Screen.AlarmList }
                },
                onMoreOptions = { alarm ->
                    editingAlarm = alarm
                    screen = Screen.AlarmEdit
                },
                onDismiss = { screen = Screen.AlarmList },
                isSkipped = isSkipped,
            )

            Screen.AlarmEdit -> AlarmEditScreen(
                initial = editingAlarm ?: newAlarm(state.settings),
                onSave = { alarm ->
                    viewModel.saveAlarm(alarm) { screen = Screen.AlarmList }
                },
                onCancel = {
                    screen = if (editingAlarm?.id == 0L) Screen.QuickAdd else Screen.AlarmList
                },
                isSkipped = isSkipped,
            )

            Screen.Rules -> RulesScreen(
                state = state,
                onBack = { screen = Screen.AlarmList },
                onSaveRule = { viewModel.saveRule(it) },
                onDeleteRule = { viewModel.deleteRule(it) },
                onAddDate = { alarmId, date -> viewModel.addSkipDate(alarmId, date) },
                onDeleteDate = { viewModel.deleteSkipDate(it) },
            )

            Screen.Settings -> SettingsScreen(
                settings = state.settings,
                onBack = { screen = Screen.AlarmList },
                onUpdate = { viewModel.updateSettings(it) },
                onReschedule = { viewModel.rescheduleAll() },
                exactAlarmsAllowed = exactAlarmsAllowed,
                onAllowExactAlarms = onAllowExactAlarms,
                onTestAlarm = {
                    viewModel.scheduleTestAlarm { time ->
                        screen = Screen.AlarmList
                        scope.launch { snackbar.showSnackbar("Test alarm: ${time.displayRun(LocalDate.now())}. You can lock your phone now.") }
                    }
                },
            )
        }
    }
}

private fun newAlarm(settings: Settings): Alarm = Alarm(
    sound = settings.defaultSound,
    devicePolicy = settings.devicePolicy,
    noDeviceBehavior = settings.noDeviceBehavior,
    ringDurationSeconds = settings.ringDurationSeconds,
    snoozeSeconds = settings.snoozeSeconds,
    spokenGapSeconds = settings.spokenGapSeconds,
    spokenRepeatMode = settings.spokenRepeatMode,
    chimeEnabled = settings.chimeEnabled,
    vibrationEnabled = settings.vibrationEnabled,
    gradualVolume = settings.gradualVolume,
)
