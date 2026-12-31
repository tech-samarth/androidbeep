package dev.afterbeep.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.afterbeep.ui.GreetingInfo
import dev.afterbeep.ui.MainViewModel
import dev.afterbeep.ui.components.BeepButton
import dev.afterbeep.ui.components.Card
import dev.afterbeep.ui.components.PlayButton
import dev.afterbeep.ui.components.SectionLabel
import dev.afterbeep.ui.components.Waveform
import dev.afterbeep.ui.components.formatDuration
import dev.afterbeep.ui.theme.Ab

@Composable
fun DndScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val infoMap by vm.taskInfo.collectAsStateWithLifecycle()
    val playback by vm.player.state.collectAsStateWithLifecycle()
    val recording by vm.greeting.recording.collectAsStateWithLifecycle()
    val elapsed by vm.greeting.elapsedMs.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var activeRecording by remember { mutableStateOf<String?>(null) }
    var pendingRecordId by remember { mutableStateOf<String?>(null) }
    var pendingUploadId by remember { mutableStateOf<String?>(null) }
    var newTaskName by remember { mutableStateOf("") }
    LaunchedEffect(recording) { if (!recording) activeRecording = null }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val id = pendingRecordId; pendingRecordId = null
        if (granted && id != null) { activeRecording = id; vm.recordTask(id) }
    }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = pendingUploadId; pendingUploadId = null
        if (uri != null && id != null) vm.uploadTask(id, uri)
    }
    fun startRecording(id: String) {
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            activeRecording = id; vm.recordTask(id)
        } else { pendingRecordId = id; micPerm.launch(Manifest.permission.RECORD_AUDIO) }
    }
    fun startUpload(id: String) { pendingUploadId = id; pickAudio.launch("audio/*") }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.ArrowBack, null, tint = Ab.Muted,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onBack),
            )
            Spacer(Modifier.width(10.dp))
            Text("Do Not Disturb", style = MaterialTheme.typography.headlineMedium, color = Ab.Text)
        }
        Text(
            "While on, every call is answered the instant it comes in — no ringing — plays the task you pick below, then the beep, then records.",
            style = MaterialTheme.typography.bodyMedium, color = Ab.Muted,
        )

        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Do Not Disturb", style = MaterialTheme.typography.titleMedium, color = Ab.Text)
                    Text(
                        if (settings.dndTaskId == null) "Pick a task below first" else "Answering instantly with the selected task",
                        style = MaterialTheme.typography.bodySmall, color = Ab.Muted,
                    )
                }
                Switch(
                    checked = settings.dndEnabled && settings.dndTaskId != null,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(dndEnabled = v && it.dndTaskId != null) } },
                    enabled = settings.dndTaskId != null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Ab.Ink, checkedTrackColor = Ab.Orange, checkedBorderColor = Ab.Orange,
                        uncheckedThumbColor = Ab.Muted, uncheckedTrackColor = Ab.Surface3, uncheckedBorderColor = Ab.Outline,
                    ),
                )
            }
        }

        SectionLabel("Tasks")
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newTaskName, onValueChange = { newTaskName = it },
                    placeholder = { Text("e.g. In a meeting", color = Ab.Faint) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Ab.Orange, unfocusedBorderColor = Ab.Outline,
                        focusedContainerColor = Ab.Surface2, unfocusedContainerColor = Ab.Surface2, cursorColor = Ab.Orange,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                BeepButton("Add", enabled = newTaskName.isNotBlank()) { vm.addTask(newTaskName); newTaskName = "" }
            }
        }

        if (tasks.isEmpty()) {
            Card { Text("No tasks yet — add one above, then record or upload its announcement.", style = MaterialTheme.typography.bodyMedium, color = Ab.Muted) }
        }

        tasks.forEach { task ->
            val info = infoMap[task.id] ?: GreetingInfo()
            val isRecording = recording && activeRecording == task.id
            val mine = playback.key == "task:${task.id}"
            val selected = settings.dndTaskId == task.id

            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { vm.selectDndTask(task.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectDot(selected)
                        Spacer(Modifier.width(10.dp))
                        Text(task.name, style = MaterialTheme.typography.titleMedium, color = Ab.Text)
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline, null, tint = Ab.Red.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable { vm.removeTask(task.id) },
                    )
                }

                Spacer(Modifier.height(10.dp))
                when {
                    info.generating -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Ab.Orange)
                        Spacer(Modifier.width(10.dp))
                        Text("Processing…", style = MaterialTheme.typography.bodySmall, color = Ab.Muted)
                    }
                    info.exists -> Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayButton(mine && playback.playing, 40.dp) { vm.playTask(task.id) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Waveform(info.wave, if (mine) playback.progress else 0f, height = 34.dp)
                            Text(formatDuration(info.durationMs), style = MaterialTheme.typography.labelMedium, color = Ab.Muted)
                        }
                    }
                    isRecording -> Text("Recording · ${formatDuration(elapsed)}", style = MaterialTheme.typography.bodySmall, color = Ab.Coral)
                    else -> Text("No audio yet — record or upload one.", style = MaterialTheme.typography.bodySmall, color = Ab.Amber)
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isRecording) {
                        SmallAction(Icons.Rounded.Stop, "Stop", Ab.Coral, Modifier.weight(1f)) { vm.stopRecording() }
                    } else {
                        SmallAction(Icons.Rounded.Mic, "Record", Ab.Text, Modifier.weight(1f), enabled = !recording) { startRecording(task.id) }
                    }
                    SmallAction(Icons.Rounded.UploadFile, "Upload", Ab.Text, Modifier.weight(1f), enabled = !isRecording) { startUpload(task.id) }
                }
            }
        }
    }
}

@Composable
private fun SelectDot(selected: Boolean) {
    Box(
        Modifier.size(22.dp).clip(CircleShape).then(
            if (selected) Modifier.background(Ab.Beep)
            else Modifier.background(Ab.Surface3)
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = Ab.Ink, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Ab.Surface3.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint.copy(alpha = if (enabled) 1f else 0.4f))
    }
}
