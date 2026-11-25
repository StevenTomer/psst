package org.psst.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.psst.domain.Alarm
import org.psst.domain.RuleType
import org.psst.domain.SkipDate
import org.psst.domain.SkipRule
import org.psst.domain.displayLabel
import org.psst.domain.ruleDescription
import org.psst.domain.nextOccurrence
import java.time.LocalDateTime
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    state: PsstUiState,
    onBack: () -> Unit,
    onSaveRule: (SkipRule) -> Unit,
    onDeleteRule: (SkipRule) -> Unit,
    onAddDate: (Long?, LocalDate) -> Unit,
    onDeleteDate: (SkipDate) -> Unit,
) {
    var label by remember { mutableStateOf("Holiday") }
    var type by remember { mutableStateOf(RuleType.NTH_WEEKDAY) }
    var target by remember { mutableStateOf<Long?>(null) }
    var nth by remember { mutableIntStateOf(4) }
    var weekday by remember { mutableIntStateOf(7) }
    var month by remember { mutableIntStateOf(11) }
    var day by remember { mutableIntStateOf(25) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var dateTarget by remember { mutableStateOf<Long?>(null) }
    var form by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    val locale = LocalLocale.current.platformLocale
    val monthOptions = remember(locale) {
        Month.entries.map { it.getDisplayName(TextStyle.FULL, locale) to it.value }
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Skip rules") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsCard(title = "Saved exceptions") {
                if (state.rules.isEmpty() && state.skipDates.isEmpty()) Text("No saved exceptions yet.")
                state.rules.forEach { rule ->
                    RuleRow("${ruleDescription(rule)} · ${scopeLabel(rule.alarmId, state.alarms)}") { onDeleteRule(rule) }
                }
                state.skipDates.forEach { saved ->
                    RuleRow("Skip ${scopeLabel(saved.alarmId, state.alarms)} on ${LocalDate.ofEpochDay(saved.epochDay).displayDate()}") { onDeleteDate(saved) }
                }
            }
            FilledTonalButton(onClick = { form = if (form == "date") null else "date" }) { Text("Skip a date") }
            FilledTonalButton(onClick = { form = if (form == "annual") null else "annual" }) { Text("Repeat every year") }

            if (form == "annual") SettingsCard(title = "Repeat every year") {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(12.dp))
                ScopePicker(target, state.alarms) { target = it }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    RuleType.entries.forEach { value ->
                        FilterChip(selected = type == value, onClick = { type = value }, label = { Text(value.label()) }, modifier = Modifier.padding(end = 4.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                IntDropdown("Month", month, monthOptions) { month = it }
                if (type == RuleType.FIXED_DATE) {
                    val days = Month.of(month).maxLength()
                    IntDropdown("Day", day.coerceAtMost(days), (1..days).map { "$it" to it }) { day = it }
                } else {
                    IntDropdown("Occurrence", nth, listOf("First", "Second", "Third", "Fourth", "Fifth (if present)").mapIndexed { i, name -> name to i + 1 }) { nth = it }
                    IntDropdown("Weekday", weekday, WEEKDAY_OPTIONS) { weekday = it }
                }
                Spacer(Modifier.height(12.dp))
                val draft = SkipRule(
                            alarmId = target,
                            type = type,
                            label = label,
                            nth = if (type == RuleType.NTH_WEEKDAY) nth else null,
                            weekday = if (type == RuleType.NTH_WEEKDAY) weekday else null,
                            month = month,
                            day = if (type == RuleType.FIXED_DATE) day.coerceAtMost(Month.of(month).maxLength()) else null,
                        )
                val annualWhen = if (type == RuleType.FIXED_DATE) "${monthOptions.first { it.second == month }.first} ${draft.day}"
                    else "the ${listOf("first", "second", "third", "fourth", "fifth")[nth - 1]} ${WEEKDAY_OPTIONS.first { it.second == weekday }.first} in ${monthOptions.first { it.second == month }.first}"
                Text("Skip ${scopeLabel(target, state.alarms)} on $annualWhen every year.")
                FilledTonalButton(onClick = { onSaveRule(draft); form = null }) { Text("Save yearly rule") }
                TextButton(onClick = { form = null }) { Text("Cancel") }
            }

            if (form == "date") SettingsCard(title = "Skip a date") {
                ScopePicker(dateTarget, state.alarms) { dateTarget = it }
                TextButton(onClick = { showDatePicker = true }) { Text("Choose date · ${date.displayDate()}") }
                Text("Skip ${scopeLabel(dateTarget, state.alarms)} on ${date.displayDate()}.")
                FilledTonalButton(onClick = {
                    onAddDate(dateTarget, date); form = null
                }, enabled = !date.isBefore(LocalDate.now())) { Text("Save skip date") }
                TextButton(onClick = { form = null }) { Text("Cancel") }
            }

            SettingsCard(title = "Next three occurrences") {
                if (state.alarms.isEmpty()) {
                    Text(
                        "Add an alarm to preview upcoming dates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.alarms.forEach { alarm -> UpcomingPreview(alarm, state) }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private fun scopeLabel(id: Long?, alarms: List<Alarm>): String = if (id == null) "all alarms" else
    alarms.firstOrNull { it.id == id }?.let { "${it.displayLabel} · ${org.psst.domain.formatTime(it.hour, it.minute)}" } ?: "deleted alarm"

@Composable
private fun ScopePicker(id: Long?, alarms: List<Alarm>, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        TextButton(onClick = { expanded = true }) { Text("Applies to: ${scopeLabel(id, alarms)}") }
        androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All alarms") }, onClick = { expanded = false; onSelect(null) })
            alarms.forEach { alarm -> DropdownMenuItem(text = { Text(scopeLabel(alarm.id, alarms)) },
                onClick = { expanded = false; onSelect(alarm.id) }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntDropdown(label: String, selected: Int, options: List<Pair<String, Int>>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.second == selected }?.first.orEmpty()
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.first) },
                    onClick = {
                        onSelect(option.second)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RuleRow(text: String, onDelete: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") }
    }
}

@Composable
private fun UpcomingPreview(alarm: Alarm, state: PsstUiState) {
    val data = org.psst.data.SkipData(state.rules, state.skipDates, state.quickSkips)
    val global = state.rules.filter { it.alarmId == null }
    val alarmRules = state.rules.filter { it.alarmId == alarm.id }
    val dates = buildList {
        var now = LocalDateTime.now()
        repeat(if (alarm.repeatDays == 0) 1 else 3) {
            val next = nextOccurrence(alarm, now) { date ->
                org.psst.domain.evaluateSkip(alarm, date, global, alarmRules, data.dates, data.quickSkips).skipped
            } ?: return@buildList
            add(next.toLocalDate().displayDate())
            now = next
        }
    }
    Text("${scopeLabel(alarm.id, state.alarms)}: ${dates.joinToString().ifEmpty { "No upcoming alarm" }}", style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun IntField(label: String, value: Int, min: Int, max: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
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

private val WEEKDAY_OPTIONS = listOf(
    "Sunday" to 7,
    "Monday" to 1,
    "Tuesday" to 2,
    "Wednesday" to 3,
    "Thursday" to 4,
    "Friday" to 5,
    "Saturday" to 6,
)

private fun RuleType.label(): String = when (this) {
    RuleType.NTH_WEEKDAY -> "Nth weekday"
    RuleType.FIXED_DATE -> "Fixed date"
}
