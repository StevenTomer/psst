package org.psst.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.psst.domain.DevicePolicy
import org.psst.domain.NoDeviceBehavior
import org.psst.domain.Settings
import org.psst.domain.SpokenRepeatMode
import org.psst.appContainer
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    onBack: () -> Unit,
    onUpdate: ((Settings) -> Settings) -> Unit,
    onReschedule: () -> Unit,
    exactAlarmsAllowed: Boolean,
    onAllowExactAlarms: () -> Unit,
    onTestAlarm: () -> Unit,
) {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var connected by remember { mutableStateOf(false) }
    LaunchedEffect(settings.devicePolicy) {
        while (true) {
            connected = context.appContainer.audioDeviceMonitor.isSatisfied(settings.devicePolicy)
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
            delay(1_000)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
            PreferenceCard(title = "Alarm readiness") {
                Text(if (exactAlarmsAllowed) "Exact alarms: allowed" else "Exact alarms: off · Android may delay alarms")
                if (!exactAlarmsAllowed) OutlinedButton(onClick = onAllowExactAlarms) { Text("Allow exact alarms") }
                Text(if (notifications) "Notifications: allowed" else "Notifications: off · Stop and snooze controls may be hidden")
                if (!notifications) OutlinedButton(onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text("Open notification settings") }
                Text(when {
                    settings.devicePolicy == DevicePolicy.NONE -> "Default output: no earphones required"
                    connected -> "Matching earphones detected · Test to verify playback"
                    else -> "No matching earphones detected"
                })
                FilledTonalButton(onClick = onTestAlarm, enabled = exactAlarmsAllowed) { Text("Test alarm in about 1 minute") }
                Text("Uses your defaults below. You can cancel the test from the alarm list.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onReschedule) { Text("Reschedule alarms") }
            }
            Text("Defaults for new alarms", style = MaterialTheme.typography.titleLarge)

            PreferenceCard(title = "Default sound") {
                SoundPicker(
                    spec = settings.defaultSound,
                    devicePolicy = settings.devicePolicy,
                    onSpecChange = { spec -> onUpdate { it.copy(defaultSound = spec) } },
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Gradually increase volume", modifier = Modifier.weight(1f))
                    Switch(checked = settings.gradualVolume, onCheckedChange = { checked -> onUpdate { it.copy(gradualVolume = checked) } })
                }
                Text("Starts quietly and rises over 30 seconds.", style = MaterialTheme.typography.bodySmall)
            }

            PreferenceCard(title = "Earphones") {
                Text("Default earphone policy", style = MaterialTheme.typography.bodyMedium)
                DevicePolicyDropdown(settings.devicePolicy) { value -> onUpdate { it.copy(devicePolicy = value) } }
                Spacer(Modifier.height(12.dp))
                if (settings.devicePolicy != DevicePolicy.NONE) {
                    Text("If matching earphones aren't connected", style = MaterialTheme.typography.bodyMedium)
                    MissingDeviceOptions(settings.noDeviceBehavior) { value -> onUpdate { it.copy(noDeviceBehavior = value) } }
                }
            }

            PreferenceCard(title = "Timing") {
                Row(modifier = Modifier.fillMaxWidth()) {
                    IntField("Ring seconds", settings.ringDurationSeconds, 10, 3600, Modifier.weight(1f)) { value -> onUpdate { it.copy(ringDurationSeconds = value) } }
                    Spacer(Modifier.padding(4.dp))
                    IntField("Snooze minutes", settings.snoozeSeconds / 60, 1, 120, Modifier.weight(1f)) { value -> onUpdate { it.copy(snoozeSeconds = value * 60) } }
                }
                Spacer(Modifier.height(12.dp))
                IntField("Speech gap seconds", settings.spokenGapSeconds, 0, 600, Modifier.fillMaxWidth()) { value -> onUpdate { it.copy(spokenGapSeconds = value) } }
            }

            PreferenceCard(title = "Speech") {
                Text("Speech repeat", style = MaterialTheme.typography.bodyMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    SpokenRepeatMode.entries.forEach { value ->
                        FilterChip(
                            selected = settings.spokenRepeatMode == value,
                            onClick = { onUpdate { it.copy(spokenRepeatMode = value) } },
                            label = { Text(value.label()) },
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Chime with speech", modifier = Modifier.weight(1f))
                    Switch(checked = settings.chimeEnabled, onCheckedChange = { checked -> onUpdate { it.copy(chimeEnabled = checked) } })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Vibration", modifier = Modifier.weight(1f))
                    Switch(checked = settings.vibrationEnabled, onCheckedChange = { checked -> onUpdate { it.copy(vibrationEnabled = checked) } })
                }
            }

        }
    }
}

@Composable
private fun PreferenceCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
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

private fun DevicePolicy.label(): String = when (this) {
    DevicePolicy.WIRED_ONLY -> "Wired only"
    DevicePolicy.BLUETOOTH_ONLY -> "Bluetooth only"
    DevicePolicy.ANY_PERSONAL -> "Any personal audio"
    DevicePolicy.NONE -> "No device required"
}

private fun SpokenRepeatMode.label(): String = when (this) {
    SpokenRepeatMode.ONCE -> "Once"
    SpokenRepeatMode.UNTIL_DISMISSED -> "Until dismissed"
}
