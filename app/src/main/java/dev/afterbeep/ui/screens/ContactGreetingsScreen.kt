package dev.afterbeep.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAddAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import dev.afterbeep.ui.GreetingInfo
import dev.afterbeep.ui.MainViewModel
import dev.afterbeep.ui.components.Avatar
import dev.afterbeep.ui.components.BeepButton
import dev.afterbeep.ui.components.Card
import dev.afterbeep.ui.components.PlayButton
import dev.afterbeep.ui.components.SectionLabel
import dev.afterbeep.ui.components.Waveform
import dev.afterbeep.ui.components.formatDuration
import dev.afterbeep.ui.theme.Ab

@Composable
fun ContactGreetingsScreen(vm: MainViewModel) {
    val contacts by vm.contactGreetings.collectAsStateWithLifecycle()
    val infoMap by vm.contactGreetingInfo.collectAsStateWithLifecycle()
    val playback by vm.player.state.collectAsStateWithLifecycle()
    val recording by vm.greeting.recording.collectAsStateWithLifecycle()
    val elapsed by vm.greeting.elapsedMs.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    // Which row a tap on "Record" / "Upload" applies to — the actual record/upload calls are on
    // the shared GreetingManager/Player, so we track locally which contact "owns" the in-flight one.
    var activeRecording by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRecordDigits by remember { mutableStateOf<String?>(null) }
    var pendingUploadDigits by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recording) { if (!recording) activeRecording = null }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val d = pendingRecordDigits; pendingRecordDigits = null
        if (granted && d != null) { activeRecording = d; vm.recordContactGreeting(d) }
    }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val d = pendingUploadDigits; pendingUploadDigits = null
        if (uri != null && d != null) vm.uploadContactGreeting(d, uri)
    }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) vm.addContactGreeting(c.getString(0) ?: "", c.getString(1)) }
        }
    }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
    }

    fun startRecording(digits: String) {
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            activeRecording = digits; vm.recordContactGreeting(digits)
        } else {
            pendingRecordDigits = digits
            micPerm.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    fun startUpload(digits: String) { pendingUploadDigits = digits; pickAudio.launch("audio/*") }
    fun pickNewContact() {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
            pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        else contactsPerm.launch(Manifest.permission.READ_CONTACTS)
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Contacts", style = MaterialTheme.typography.headlineMedium, color = Ab.Text)
        Text(
            "Give specific callers their own greeting — everyone else still hears the default one from the Greeting tab.",
            style = MaterialTheme.typography.bodyMedium, color = Ab.Muted,
        )

        BeepButton(
            "Choose a contact", modifier = Modifier.fillMaxWidth(),
            leading = { Icon(Icons.Rounded.PersonAddAlt, null, tint = Ab.Ink, modifier = Modifier.size(18.dp)) },
        ) { pickNewContact() }

        if (contacts.isEmpty()) {
            Card {
                SectionLabel("No contact greetings yet", Modifier.padding(start = 0.dp))
                Text(
                    "Pick a contact above, then record or upload a greeting just for them.",
                    style = MaterialTheme.typography.bodyMedium, color = Ab.Muted,
                )
            }
        }

        contacts.forEach { contact ->
            val info = infoMap[contact.digits] ?: GreetingInfo()
            val isRecording = recording && activeRecording == contact.digits
            val mine = playback.key == "contact:${contact.digits}"

            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(contact.name, contact.digits, 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(contact.name ?: contact.number, style = MaterialTheme.typography.titleMedium, color = Ab.Text)
                        if (contact.name != null) Text(contact.number, style = MaterialTheme.typography.bodySmall, color = Ab.Muted)
                    }
                }

                Spacer(Modifier.height(12.dp))

                when {
                    info.generating -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Ab.Orange)
                        Spacer(Modifier.width(10.dp))
                        Text("Processing…", style = MaterialTheme.typography.bodySmall, color = Ab.Muted)
                    }
                    info.exists -> Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayButton(mine && playback.playing, 40.dp) { vm.playContactGreeting(contact.digits) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Waveform(info.wave, if (mine) playback.progress else 0f, height = 34.dp)
                            Spacer(Modifier.height(2.dp))
                            Text(formatDuration(info.durationMs), style = MaterialTheme.typography.labelMedium, color = Ab.Muted)
                        }
                    }
                    isRecording -> Text(
                        "Recording · ${formatDuration(elapsed)} — tap Stop to save",
                        style = MaterialTheme.typography.bodySmall, color = Ab.Coral,
                    )
                    else -> Text(
                        "No greeting yet — this caller hears the default one.",
                        style = MaterialTheme.typography.bodySmall, color = Ab.Amber,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isRecording) {
                        RowAction(Icons.Rounded.Stop, "Stop", Ab.Coral, Modifier.weight(1f)) { vm.stopRecording() }
                    } else {
                        RowAction(Icons.Rounded.Mic, "Record", Ab.Text, Modifier.weight(1f), enabled = !recording) { startRecording(contact.digits) }
                    }
                    RowAction(Icons.Rounded.UploadFile, "Upload", Ab.Text, Modifier.weight(1f), enabled = !isRecording) { startUpload(contact.digits) }
                    RowAction(Icons.Rounded.DeleteOutline, "Remove", Ab.Red, Modifier.weight(1f), enabled = !isRecording) { vm.removeContactGreeting(contact.digits) }
                }
            }
        }
    }
}

@Composable
private fun RowAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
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
