package org.psst.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.psst.appContainer
import org.psst.domain.Alarm
import org.psst.domain.displayLabel
import org.psst.domain.formatTime
import org.psst.service.AlarmRingingService
import org.psst.service.RingingState

class RingingActivity : ComponentActivity() {
    private var alarmId by mutableStateOf(-1L)
    private var customSnoozeRequests by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiveIntent(intent)
        setContent {
            PsstTheme {
                RingingScreen(
                    alarmId = alarmId,
                    customSnoozeRequests = customSnoozeRequests,
                    onDone = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveIntent(intent)
    }

    private fun receiveIntent(intent: Intent) {
        alarmId = intent.getLongExtra(AlarmRingingService.EXTRA_ALARM_ID, -1)
        if (intent.action == ACTION_CUSTOM_SNOOZE) customSnoozeRequests++
    }

    companion object {
        const val ACTION_CUSTOM_SNOOZE = "org.psst.action.CUSTOM_SNOOZE"
        fun start(context: Context, alarmId: Long) {
            val intent = Intent(context, RingingActivity::class.java).apply {
                putExtra(AlarmRingingService.EXTRA_ALARM_ID, alarmId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RingingScreen(alarmId: Long, customSnoozeRequests: Int, onDone: () -> Unit) {
    val context = LocalContext.current
    var alarm by remember { mutableStateOf<Alarm?>(null) }
    var snoozeSeconds by remember { mutableStateOf<Int?>(null) }
    val ringingAlarmId by RingingState.activeAlarmId.collectAsState()
    var showCustom by rememberSaveable(alarmId, customSnoozeRequests) { mutableStateOf(customSnoozeRequests > 0) }
    var minutesText by rememberSaveable(alarmId) { mutableStateOf("") }
    LaunchedEffect(alarmId) {
        alarm = withContext(Dispatchers.IO) { context.appContainer.repository.getAlarm(alarmId) }
        snoozeSeconds = alarm?.snoozeSeconds ?: withContext(Dispatchers.IO) {
            context.appContainer.settings.settings.first().snoozeSeconds
        }
    }
    LaunchedEffect(ringingAlarmId, alarmId) {
        if (ringingAlarmId != alarmId) onDone()
    }
    BackHandler {
        sendAction(context, AlarmRingingService.ACTION_DISMISS, alarmId, onDone)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Psst alarm") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        alarm?.displayLabel ?: "Alarm",
                        style = MaterialTheme.typography.displaySmall,
                        textAlign = TextAlign.Center,
                    )
                    alarm?.let { current -> Text(
                        (current.snoozedUntilMillis?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()) }
                            ?.let { formatTime(it.hour, it.minute) }) ?: formatTime(current.hour, current.minute),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    ) }
                    val message = alarm?.spokenMessage
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            message,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Button(
                onClick = { sendAction(context, AlarmRingingService.ACTION_DISMISS, alarmId, onDone) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text("Stop alarm") }
            FilledTonalButton(
                onClick = { sendAction(context, AlarmRingingService.ACTION_SNOOZE, alarmId, onDone) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(AlarmRingingService.snoozeLabel(snoozeSeconds)) }
            OutlinedButton(
                onClick = { showCustom = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text("Snooze for…") }
        }
    }
    if (showCustom && ringingAlarmId == alarmId) {
        val minutes = minutesText.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text("Snooze for…") },
            text = {
                OutlinedTextField(value = minutesText, onValueChange = { minutesText = it.filter(Char::isDigit).take(10) },
                    label = { Text("Minutes") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = minutesText.isNotEmpty() && minutes == null, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(enabled = minutes != null, onClick = {
                    minutes?.let { sendAction(context, AlarmRingingService.ACTION_SNOOZE, alarmId, onDone, it) }
                }) { Text("Snooze") }
            },
            dismissButton = { TextButton(onClick = { showCustom = false }) { Text("Cancel") } },
        )
    }
}

private fun sendAction(context: Context, action: String, alarmId: Long, onDone: () -> Unit, minutes: Int? = null) {
    if (action == AlarmRingingService.ACTION_DISMISS) {
        AlarmRingingService.stop(context, alarmId)
    } else {
        val intent = Intent(context, AlarmRingingService::class.java).apply {
            this.action = action
            putExtra(AlarmRingingService.EXTRA_ALARM_ID, alarmId)
            minutes?.let { putExtra(AlarmRingingService.EXTRA_SNOOZE_MINUTES, it) }
        }
        ContextCompat.startForegroundService(context, intent)
    }
    onDone()
}
