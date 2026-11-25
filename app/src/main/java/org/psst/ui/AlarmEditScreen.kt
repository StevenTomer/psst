package org.psst.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.psst.domain.Alarm
import org.psst.domain.DAY_LABELS
import org.psst.domain.DAY_MASKS
import org.psst.domain.DAILY_MASK
import org.psst.domain.WEEKDAY_MASK
import org.psst.domain.WEEKEND_MASK
import org.psst.domain.DevicePolicy
import org.psst.domain.NoDeviceBehavior
import org.psst.domain.SpokenRepeatMode
import org.psst.domain.armOneTime
import org.psst.domain.nextOccurrence
import org.psst.domain.displayLabel
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddAlarmDialog(
    initial: Alarm,
    onSave: (Alarm) -> Unit,
    onMoreOptions: (Alarm) -> Unit,
    onDismiss: () -> Unit,
    isSkipped: (Alarm, LocalDate) -> Boolean,
) {
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = false,
    )
    var repeatDays by remember { mutableStateOf(initial.repeatDays) }
    var route by remember { mutableStateOf(initial) }
    var editRoute by rememberSaveable { mutableStateOf(false) }
    val draft = route.copy(hour = timeState.hour, minute = timeState.minute, repeatDays = repeatDays)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New alarm", style = MaterialTheme.typography.headlineSmall)
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RunPreview(draft, isSkipped)
                TextButton(onClick = { editRoute = !editRoute }) { Text("Where it rings: ${draft.outputSummary()}") }
                if (editRoute) RoutingFields(route) { route = it }
                AlarmClockInput(timeState)
                RepeatFields(repeatDays) { repeatDays = it }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                FilledTonalButton(
                    onClick = { onMoreOptions(draft) },
                    modifier = Modifier.weight(1.3f),
                ) { Text("More options") }
                Button(
                    onClick = { onSave(draft) },
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }
            }
        }
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(initial: Alarm, onSave: (Alarm) -> Unit, onCancel: () -> Unit, isSkipped: (Alarm, LocalDate) -> Boolean) {
    var draft by remember { mutableStateOf(initial) }
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = false,
    )
    val scroll = rememberScrollState()
    var advanced by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(if (initial.id == 0L) "New alarm" else "Edit alarm") },
                        navigationIcon = {
                            IconButton(onClick = onCancel) { Icon(Icons.Filled.ArrowBack, "Cancel") }
                        },
                        actions = {
                            androidx.compose.material3.TextButton(
                                onClick = { onSave(draft.copy(hour = timeState.hour, minute = timeState.minute)) },
                            ) { Text("Save") }
                        },
                    )
                },
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(scroll)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionHeader("Time")
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            RunPreview(draft.copy(hour = timeState.hour, minute = timeState.minute), isSkipped)
                            AlarmClockInput(timeState)
                        }
                    }

                    SectionHeader("Repeat")
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp)) {
                            RepeatFields(draft.repeatDays) { draft = draft.copy(repeatDays = it) }
                        }
                    }

                    SectionHeader("Where it rings")
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            RoutingFields(draft) { draft = it }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            SoundPicker(spec = draft.sound, devicePolicy = draft.devicePolicy, onSpecChange = { draft = draft.copy(sound = it) },
                                spokenMessage = draft.spokenMessage.ifBlank { draft.displayLabel })
                            SwitchRow("Gradually increase volume", draft.gradualVolume) { draft = draft.copy(gradualVolume = it) }
                            Text("Starts quietly and rises over 30 seconds.", style = MaterialTheme.typography.bodySmall)
                            if (draft.sound.kind == org.psst.domain.SoundKind.SPOKEN) OutlinedTextField(
                                value = draft.spokenMessage,
                                onValueChange = { draft = draft.copy(spokenMessage = it) },
                                label = { Text("Spoken message") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    OutlinedTextField(value = draft.label, onValueChange = { draft = draft.copy(label = it) },
                        label = { Text("Alarm name (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced options" else "Advanced options") }
                    if (advanced) {
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(16.dp)) {
                            Text("Repeat speech", style = MaterialTheme.typography.bodyMedium)
                            EnumChips(SpokenRepeatMode.entries, draft.spokenRepeatMode, { it.label() }) { draft = draft.copy(spokenRepeatMode = it) }
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                NumericField("Ring seconds", draft.ringDurationSeconds, 10, 3600, Modifier.weight(1f)) { draft = draft.copy(ringDurationSeconds = it) }
                                Spacer(Modifier.padding(8.dp))
                                NumericField("Speech gap", draft.spokenGapSeconds, 0, 600, Modifier.weight(1f)) { draft = draft.copy(spokenGapSeconds = it) }
                            }
                            Spacer(Modifier.height(12.dp))
                            SwitchRow("Play a chime with speech", draft.chimeEnabled) { draft = draft.copy(chimeEnabled = it) }
                            SwitchRow("Vibrate", draft.vibrationEnabled) { draft = draft.copy(vibrationEnabled = it) }
                        }
                    }

                    SectionHeader("Skipping")
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            SwitchRow("Apply global skip rules", draft.respectGlobalRules) { draft = draft.copy(respectGlobalRules = it) }
                            Spacer(Modifier.height(12.dp))
                            NumericField(
                                "Snooze minutes (0 uses default)",
                                (draft.snoozeSeconds ?: 0) / 60,
                                0,
                                120,
                                Modifier.fillMaxWidth(),
                            ) { draft = draft.copy(snoozeSeconds = if (it == 0) null else it * 60) }
                        }
                    }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmClockInput(state: TimePickerState) {
    var keyboard by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = { keyboard = !keyboard }) { Text(if (keyboard) "Use clock dial" else "Enter time with keyboard") }
        if (keyboard) TimeInput(state = state) else TimePicker(state = state)
    }
}

@Composable
private fun RunPreview(alarm: Alarm, isSkipped: (Alarm, LocalDate) -> Boolean) {
    val now = LocalDateTime.now()
    val armed = alarm.copy(enabled = true).armOneTime(now)
    val next = nextOccurrence(armed, now) { isSkipped(armed, it) }
    val summary = next?.let { "Runs ${it.displayRun(now.toLocalDate())}" }
        ?: "No upcoming run with the current skip rules"
    Text(summary, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun RepeatFields(mask: Int, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Once" to 0, "Daily" to DAILY_MASK, "Weekdays" to WEEKDAY_MASK, "Weekends" to WEEKEND_MASK)
            .chunked(2).forEach { presets ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (label, value) ->
                        FilterChip(selected = mask == value, onClick = { onChange(value) }, label = { Text(label) },
                            modifier = Modifier.weight(1f))
                    }
                }
            }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 360.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f) 7 else 4
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.chunked(columns).forEach { days ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEach { day ->
                            val bit = DAY_MASKS.getValue(day)
                            val selected = mask and bit != 0
                            val name = day.getDisplayName(java.time.format.TextStyle.FULL, androidx.compose.ui.platform.LocalLocale.current.platformLocale)
                            Surface(selected = selected, onClick = { onChange(mask xor bit) },
                                modifier = Modifier.weight(1f).semantics { contentDescription = name },
                                shape = MaterialTheme.shapes.small,
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                androidx.compose.foundation.layout.Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                    Text(DAY_LABELS.getValue(day).let { if (columns == 7) it.take(2) else it }, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        repeat(columns - days.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RoutingFields(alarm: Alarm, onChange: (Alarm) -> Unit) {
    DevicePolicyDropdown(alarm.devicePolicy) { onChange(alarm.copy(devicePolicy = it)) }
    if (alarm.devicePolicy != DevicePolicy.NONE) {
        Text("If matching earphones aren't connected", style = MaterialTheme.typography.bodyMedium)
        MissingDeviceOptions(alarm.noDeviceBehavior) { onChange(alarm.copy(noDeviceBehavior = it)) }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicePolicyDropdown(value: DevicePolicy, onChange: (DevicePolicy) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value.label(),
            onValueChange = {},
            readOnly = true,
            label = { Text("Where this alarm should ring") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DevicePolicy.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label()) },
                    onClick = {
                        onChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NumericField(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            next.toIntOrNull()?.coerceIn(min, max)?.let(onChange)
        },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Enum<T>> EnumChips(
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        values.forEach { value ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label(value)) },
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

private fun DevicePolicy.label(): String = when (this) {
    DevicePolicy.WIRED_ONLY -> "Wired only"
    DevicePolicy.BLUETOOTH_ONLY -> "Bluetooth only"
    DevicePolicy.ANY_PERSONAL -> "Any personal audio"
    DevicePolicy.NONE -> "No device required"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissingDeviceOptions(selected: NoDeviceBehavior, onSelect: (NoDeviceBehavior) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NoDeviceBehavior.entries.forEach { option ->
            FilterChip(selected = selected == option, onClick = { onSelect(option) }, label = {
                Text(when (option) {
                    NoDeviceBehavior.SPEAKER -> "Speaker"
                    NoDeviceBehavior.VIBRATE -> "Vibrate only"
                    NoDeviceBehavior.SKIP -> "Skip alarm"
                })
            })
        }
    }
}

private fun SpokenRepeatMode.label(): String = when (this) {
    SpokenRepeatMode.ONCE -> "Once"
    SpokenRepeatMode.UNTIL_DISMISSED -> "Until dismissed"
}
