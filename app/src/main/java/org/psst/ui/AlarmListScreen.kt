package org.psst.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.psst.domain.*
import java.time.Instant
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun LocalDate.displayDate(): String = format(DateTimeFormatter.ofPattern("EEE, MMM d"))

internal fun LocalDateTime.displayRun(today: LocalDate): String {
    val day = when (toLocalDate()) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> toLocalDate().displayDate()
    }
    return "$day at ${formatTime(hour, minute)}"
}

internal fun Alarm.outputSummary(): String = when (devicePolicy) {
    DevicePolicy.NONE -> "No earphones required"
    else -> {
        val device = when (devicePolicy) {
            DevicePolicy.WIRED_ONLY -> "Wired earphones"
            DevicePolicy.BLUETOOTH_ONLY -> "Bluetooth earphones"
            else -> "Earphones"
        }
        when (noDeviceBehavior) {
            NoDeviceBehavior.SKIP -> "$device only"
            NoDeviceBehavior.SPEAKER -> "$device or phone speaker"
            NoDeviceBehavior.VIBRATE -> "$device or vibration only"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(
    state: PsstUiState,
    onAdd: () -> Unit,
    onEdit: (Alarm) -> Unit,
    onRules: () -> Unit,
    onSettings: () -> Unit,
    onToggle: (Alarm, Boolean) -> Unit,
    onSkipNext: (Alarm, LocalDate) -> Unit,
    onDelete: (Alarm) -> Unit,
    ringingAlarmId: Long?,
    onStopRinging: () -> Unit,
    exactAlarmsAllowed: Boolean,
    onAllowExactAlarms: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    var currentInstant by remember { mutableStateOf(Instant.now()) }
    val zone = ZoneId.systemDefault()
    val now = LocalDateTime.ofInstant(currentInstant, zone)
    LaunchedEffect(Unit) {
        while (true) {
            currentInstant = Instant.now()
            delay(1_000)
        }
    }
    val upcoming = remember(state.alarms, state.rules, state.skipDates, state.quickSkips, now.withSecond(0).withNano(0)) {
        state.alarms.associateWith { alarm ->
            nextOccurrence(alarm, now) { date ->
                evaluateSkip(alarm, date, state.rules.filter { it.alarmId == null },
                    state.rules.filter { it.alarmId == alarm.id }, state.skipDates, state.quickSkips).skipped
            }
        }
    }
    val next = upcoming.entries.filter { it.value != null }.minByOrNull { requireNotNull(it.value) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Psst") }, actions = {
                IconButton(onClick = onRules) { Icon(Icons.Filled.DateRange, "Skip rules") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings") }
            })
        },
        floatingActionButton = { ExtendedFloatingActionButton(text = { Text("Add alarm") }, icon = { Icon(Icons.Filled.Add, null) }, onClick = onAdd) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ringingAlarmId != null) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Alarm ringing", Modifier.weight(1f))
                        Button(onClick = onStopRinging) { Text("Stop alarm") }
                    }
                }
            }
            if (!exactAlarmsAllowed) item {
                Column {
                    Text("Exact alarm access is off. Android may delay alarms.")
                    TextButton(onClick = onAllowExactAlarms) { Text("Open alarm access settings") }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Next alarm", style = MaterialTheme.typography.labelLarge)
                        if (next == null) {
                            Text("No upcoming alarm", style = MaterialTheme.typography.titleLarge)
                        } else {
                            Text(requireNotNull(next.value).displayRun(now.toLocalDate()), style = MaterialTheme.typography.headlineSmall)
                            val remaining = Duration.between(currentInstant, requireNotNull(next.value).atZone(zone).toInstant())
                            val minutes = remaining.toMinutes().coerceAtLeast(0)
                            Text(when {
                                minutes == 0L -> "In less than 1 min"
                                minutes < 60 -> "In $minutes min"
                                else -> "In ${minutes / 60} hr ${minutes % 60} min"
                            }, style = MaterialTheme.typography.titleMedium)
                            val name = next.key.label.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                            Text(name + next.key.outputSummary(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (state.alarms.isEmpty()) item {
                Text("No alarms yet. Add one to choose when and where it rings.", Modifier.padding(8.dp))
            } else items(state.alarms, key = { it.id }) { alarm ->
                val nextRun = upcoming[alarm]
                val date = alarm.oneTimeDate ?: now.toLocalDate()
                val skip = evaluateSkip(alarm, date, state.rules.filter { it.alarmId == null },
                    state.rules.filter { it.alarmId == alarm.id }, state.skipDates, state.quickSkips)
                val canRearm = alarm.repeatDays == 0 && nextRun == null && ringingAlarmId != alarm.id &&
                    (alarm.finished || alarm.enabled)
                val status = when {
                    ringingAlarmId == alarm.id -> "Ringing"
                    alarm.finished -> "Finished"
                    !alarm.enabled -> "Off"
                    nextRun != null && alarm.snoozedUntilMillis != null -> "Snoozed · ${nextRun.displayRun(now.toLocalDate())}"
                    nextRun != null -> nextRun.displayRun(now.toLocalDate())
                    alarm.repeatDays == 0 && skip.skipped -> "Skipped · ${skip.reason ?: date.displayDate()}"
                    else -> "No upcoming alarm"
                }
                AlarmRow(alarm, status, canRearm, nextRun?.takeIf { alarm.snoozedUntilMillis == null }?.toLocalDate(), { onEdit(alarm) },
                    { onToggle(alarm, it) }, { onSkipNext(alarm, it) }, { onDelete(alarm) })
            }
        }
    }
}

@Composable
private fun AlarmRow(
    alarm: Alarm, status: String, canRearm: Boolean, nextDay: LocalDate?, onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit, onSkip: (LocalDate) -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val time = formatTime(alarm.hour, alarm.minute)
    val identity = if (alarm.label.isBlank()) "$time alarm" else "${alarm.label}, $time"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(onClickLabel = "Edit $identity", onClick = onEdit).padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(time, style = MaterialTheme.typography.headlineSmall)
                    Text(listOfNotNull(alarm.label.takeIf { it.isNotBlank() }, repeatLabel(alarm.repeatDays)).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    Text(alarm.outputSummary(), style = MaterialTheme.typography.bodySmall)
                    alarm.lastMissingDeviceAtMillis?.let {
                        val missed = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                        Text("${missed.toLocalDate().displayDate()} at ${formatTime(missed.hour, missed.minute)} · Earphone playback unavailable", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!canRearm) Switch(checked = alarm.enabled, onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = identity })
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More actions for $identity") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (nextDay != null) DropdownMenuItem(
                            text = { Text("Skip ${nextDay.displayDate()}") },
                            onClick = { menu = false; onSkip(nextDay) },
                        )
                        DropdownMenuItem(text = { Text("Delete alarm") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            if (canRearm) TextButton(onClick = { onToggle(true) }) { Text("Set again") }
        }
    }
}
