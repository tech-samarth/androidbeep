package dev.afterbeep.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.afterbeep.ui.MainViewModel
import dev.afterbeep.ui.components.BeepButton
import dev.afterbeep.ui.components.Card
import dev.afterbeep.ui.components.GhostButton
import dev.afterbeep.ui.components.PlayButton
import dev.afterbeep.ui.components.SectionLabel
import dev.afterbeep.ui.components.Waveform
import dev.afterbeep.ui.components.formatDuration
import dev.afterbeep.ui.theme.Ab

@Composable
fun UnknownCallerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val info by vm.unknownGreetingInfo.collectAsStateWithLifecycle()
    val playback by vm.player.state.collectAsStateWithLifecycle()
    val recording by vm.greeting.recording.collectAsStateWithLifecycle()
    val elapsed by vm.greeting.elapsedMs.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var text by rememberSaveable(settings.unknownGreetingText) { mutableStateOf(settings.unknownGreetingText) }
    val ctx = LocalContext.current
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) vm.recordUnknownGreeting() }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { vm.uploadUnknownGreeting(it) } }
    val mine = playback.key == "unknown"

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ArrowBack, null, tint = Ab.Muted, modifier = Modifier.size(22.dp).clickableNoRipple(onBack))
            Spacer(Modifier.width(10.dp))
            Text("Unknown callers", style = MaterialTheme.typography.headlineMedium, color = Ab.Text)
        }
        Text(
            "For a number that isn't in this phone's contacts and has no greeting of its own — everyone else still hears the usual greeting.",
            style = MaterialTheme.typography.bodyMedium, color = Ab.Muted,
        )

        Card {
            SectionLabel("Now playing to unknown callers", Modifier.padding(start = 0.dp))
            if (info.exists) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(mine && playback.playing, 54.dp) { vm.playUnknownGreeting() }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Waveform(info.wave, if (mine) playback.progress else 0f, height = 44.dp)
                        Spacer(Modifier.height(4.dp))
                        Text(formatDuration(info.durationMs) + "  ·  then a beep", style = MaterialTheme.typography.labelMedium, color = Ab.Muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                GhostButton("Remove — use the default greeting instead", color = Ab.Red) { vm.removeUnknownGreeting() }
            } else {
                Text("No separate greeting set — unknown callers currently hear the default greeting too.", style = MaterialTheme.typography.bodyMedium, color = Ab.Amber)
            }
        }

        Card {
            SectionLabel("Record or upload", Modifier.padding(start = 0.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallAction(if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic, if (recording) "Stop" else "Record", Ab.Text, Modifier.weight(1f)) {
                    when {
                        recording -> vm.stopRecording()
                        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> vm.recordUnknownGreeting()
                        else -> micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                Spacer(Modifier.width(10.dp))
                SmallAction(Icons.Rounded.UploadFile, "Upload", Ab.Text, Modifier.weight(1f), enabled = !recording) { pickAudio.launch("audio/*") }
            }
            if (recording) {
                Spacer(Modifier.height(10.dp))
                Text("Recording · ${formatDuration(elapsed)}", style = MaterialTheme.typography.labelLarge, color = Ab.Coral)
            }
        }

        Card {
            SectionLabel("Or generate it", Modifier.padding(start = 0.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(), minLines = 3,
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Ab.Orange, unfocusedBorderColor = Ab.Outline,
                    focusedContainerColor = Ab.Surface2, unfocusedContainerColor = Ab.Surface2, cursorColor = Ab.Orange,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BeepButton(
                    if (info.generating) "Creating…" else "Create with voice", enabled = !info.generating && text.isNotBlank(),
                    leading = {
                        if (info.generating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Ab.Ink)
                        else Icon(Icons.Rounded.AutoAwesome, null, tint = Ab.Ink, modifier = Modifier.size(18.dp))
                    },
                ) { vm.generateUnknownGreeting(text) }
            }
        }

        Card(padding = 6.dp) {
            var secs by remember(settings.unknownMaxSeconds) { mutableFloatStateOf(if (settings.unknownMaxSeconds > 0) settings.unknownMaxSeconds.toFloat() else 0f) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Time to speak", style = MaterialTheme.typography.titleMedium, color = Ab.Text, modifier = Modifier.weight(1f))
                    Text(
                        if (secs <= 0) "Same as default" else "${secs.toInt() / 60}:%02d".format(secs.toInt() % 60),
                        style = MaterialTheme.typography.labelLarge, color = Ab.Orange,
                    )
                }
                Slider(
                    value = secs, onValueChange = { secs = it; vm.updateSettings { s -> s.copy(unknownMaxSeconds = (it / 10).toInt() * 10) } },
                    valueRange = 0f..300f,
                    colors = SliderDefaults.colors(thumbColor = Ab.Amber, activeTrackColor = Ab.Orange, inactiveTrackColor = Ab.Surface3),
                )
                Text("Drag to 0 to use the same limit as everyone else.", style = MaterialTheme.typography.bodySmall, color = Ab.Faint)
            }
        }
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

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick,
)
