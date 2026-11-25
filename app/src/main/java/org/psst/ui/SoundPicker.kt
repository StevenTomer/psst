package org.psst.ui

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.psst.appContainer
import org.psst.audio.AlarmAudioPlayer
import org.psst.audio.SpokenAlarmPlayer
import org.psst.domain.SpokenRepeatMode
import org.psst.domain.DevicePolicy
import org.psst.domain.SoundKind
import org.psst.domain.SoundSpec
import org.psst.domain.StorageMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPicker(
    spec: SoundSpec,
    devicePolicy: DevicePolicy,
    onSpecChange: (SoundSpec) -> Unit,
    modifier: Modifier = Modifier,
    spokenMessage: String = "This is your Psst alarm.",
) {
    val context = LocalContext.current
    val container = context.appContainer
    val scope = rememberCoroutineScope()
    val previewPlayer = remember { AlarmAudioPlayer(context) }
    val speech = remember { SpokenAlarmPlayer(context, container.soundLibrary, previewPlayer) }
    DisposableEffect(Unit) { onDispose { speech.stop() } }
    var playing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var choices by remember { mutableStateOf(false) }

    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var copyFile by remember { mutableStateOf(true) }
    var showImportDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            container.soundLibrary.persist(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            pendingUri = uri
            copyFile = true
            showImportDialog = true
        }
    }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = pickedRingtone(result.data)
            if (uri != null) {
                onSpecChange(SoundSpec(kind = SoundKind.SYSTEM, ref = uri.toString(), label = ringtoneTitle(context, uri)))
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text("Sound", style = MaterialTheme.typography.titleMedium)
        Box {
            Button(onClick = { choices = true }) { Text("Choose sound · ${spec.label}") }
            DropdownMenu(expanded = choices, onDismissRequest = { choices = false }) {
                fun choose(action: () -> Unit) {
                    choices = false; playing = false; message = null; speech.stop(); action()
                }
                DropdownMenuItem(text = { Text("Psst chime") }, onClick = { choose { onSpecChange(SoundSpec()) } })
                DropdownMenuItem(text = { Text("Soft chime") }, onClick = { choose { onSpecChange(SoundSpec(ref = "psst_soft_chime", label = "Soft chime")) } })
                listOf("Sunrise" to "sunrise", "Bell" to "bell", "Marimba" to "marimba", "Digital beeps" to "digital").forEach { (label, ref) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { choose { onSpecChange(SoundSpec(ref = "psst_$ref", label = label)) } })
                }
                DropdownMenuItem(text = { Text("Music file…") }, onClick = { choose { filePicker.launch(arrayOf("audio/*")) } })
                DropdownMenuItem(text = { Text("System ringtone…") }, onClick = {
                    choose {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose alarm sound")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(spec.ref))
                            }
                        runCatching { ringtonePicker.launch(intent) }.onFailure { message = "System ringtone picker is unavailable." }
                    }
                })
                DropdownMenuItem(text = { Text("Spoken message") }, onClick = {
                    choose { onSpecChange(SoundSpec(kind = SoundKind.SPOKEN, ref = "spoken", label = "Spoken message")) }
                })
            }
        }
        if (spec.kind == SoundKind.USER_FILE) Text(spec.storageMode.label(), style = MaterialTheme.typography.bodySmall)
        if (spec.kind != SoundKind.SPOKEN && !container.soundLibrary.isAvailable(spec)) {
            Text("Selected sound is unavailable. Choose a replacement.", color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = {
            if (playing) { speech.stop(); playing = false; return@TextButton }
            val output = container.audioDeviceMonitor.matchingOutput(devicePolicy)
            if (devicePolicy != DevicePolicy.NONE && output == null) {
                message = "Connect matching earphones to preview."; return@TextButton
            }
            playing = true
            message = null
            val failed: () -> Unit = { playing = false; message = "Couldn't play this sound through the selected output." }
            if (spec.kind == SoundKind.SPOKEN) {
                speech.start(spokenMessage, SpokenRepeatMode.ONCE, 0, false, output, failed, onComplete = { playing = false })
            } else {
                val uri = container.soundLibrary.uriFor(spec)
                if (uri == null) failed() else previewPlayer.playPreview(uri, output, failed) { playing = false }
            }
        }) { Text(if (playing) "Stop preview" else "Play preview") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }

    if (showImportDialog && pendingUri != null) {
        val uri = pendingUri!!
        val name = container.soundLibrary.displayName(uri)
        val size = container.soundLibrary.size(uri)
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Keep this sound") },
            text = {
                Column {
                    Text(name)
                    StorageMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = copyFile == (mode == StorageMode.COPY), onClick = { copyFile = mode == StorageMode.COPY }, role = Role.RadioButton)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = copyFile == (mode == StorageMode.COPY), onClick = null)
                            Text(mode.label())
                        }
                    }
                    if (copyFile && size > 25L * 1024 * 1024) {
                        Text("This file is large; copying duplicates its storage use.", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { container.soundLibrary.import(uri, name, copyFile) }
                            .onSuccess { message = null; onSpecChange(it) }
                            .onFailure { message = "Couldn't import this audio file. Try another file." }
                    }
                    showImportDialog = false
                }) { Text("Use sound") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } },
        )
    }
}

private fun SoundKind.label(): String = when (this) {
    SoundKind.BUNDLED -> "Bundled"
    SoundKind.SYSTEM -> "System"
    SoundKind.USER_FILE -> "Music file"
    SoundKind.SPOKEN -> "Spoken"
}

private fun StorageMode.label(): String = when (this) {
    StorageMode.COPY -> "Copy for reliability (default)"
    StorageMode.LINK -> "Link in place"
}

private fun ringtoneTitle(context: Context, uri: Uri): String =
    RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "System alarm"

private fun pickedRingtone(data: Intent?): Uri? {
    if (data == null) return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        @Suppress("DEPRECATION") data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }
}
