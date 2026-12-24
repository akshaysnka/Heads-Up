package com.headsup.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.App
import com.headsup.app.BuildConfig
import com.headsup.app.BuildHooks
import com.headsup.app.core.CalendarLink
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceState
import com.headsup.app.core.SourceStatus

private val OFFSETS = listOf(7 * 24 * 60, 3 * 24 * 60, 24 * 60, 12 * 60, 3 * 60, 60)

@Composable
private fun Heading(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
)

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(home: HomeState?, syncing: Boolean, model: MainModel, modifier: Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val config by model.settings.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf<SourceId?>(null) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf("") }
    var unrestricted by rememberSaveable { mutableStateOf(true) }
    var canNotify by rememberSaveable { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        unrestricted = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        canNotify = app.notifier.allowed && !app.notifier.remindersMuted
        onPauseOrDispose { }
    }
    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun openSignIn(mode: SignInMode) = signIn.launch(Intent(context, SignInActivity::class.java).putExtra(SignInActivity.MODE, mode.name))
    if (home == null) return

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Heading("Sources")
        val states = home.sources.associateBy { it.source }
        SourceCard(SourceId.UB_LEARNS, states[SourceId.UB_LEARNS], "Assignments, quizzes, announcements and what you've submitted.", home.now, syncing,
            onConnect = { openSignIn(SignInMode.UB_LEARNS) }, onLeave = { leaving = SourceId.UB_LEARNS })
        SourceCard(SourceId.CALENDAR, states[SourceId.CALENDAR], "Keeps deadlines updating even when your UB sign-in has expired.", home.now, syncing,
            onConnect = { pasting = true }, onLeave = { leaving = SourceId.CALENDAR })
        SourceCard(SourceId.TOP_HAT, states[SourceId.TOP_HAT], "New content and what's left to answer. No due dates yet.", home.now, syncing,
            onConnect = { openSignIn(SignInMode.TOP_HAT) }, onLeave = { leaving = SourceId.TOP_HAT })
        if (home.connected.isNotEmpty()) FilledTonalButton(model::sync, Modifier.padding(top = 4.dp), enabled = !syncing) { Text(if (syncing) "Checking…" else "Check now") }

        Heading("Remind me before a deadline")
        if (config.offsetsMin.isEmpty()) Text("You won't get any deadline reminders.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OFFSETS.forEach { min ->
                val on = min in config.offsetsMin
                FilterChip(on, { model.change(config.copy(offsetsMin = if (on) config.offsetsMin - min else config.offsetsMin + min)) }, { Text(Format.offset(min)) })
            }
        }

        Heading("Quiet hours")
        val quiet = config.quiet
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hold alerts overnight. Reminders 3 hours or less before a deadline still sound.", Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
            Switch(quiet.on, { model.change(config.copy(quiet = quiet.copy(on = it))) })
        }
        if (quiet.on) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton({ picking = "start" }) { Text("From ${clock(context, quiet.startMin)}") }
            OutlinedButton({ picking = "end" }) { Text("To ${clock(context, quiet.endMin)}") }
        }
        if (quiet.on && quiet.startMin == quiet.endMin) Text("Both times are the same, so quiet hours are off.", style = MaterialTheme.typography.bodyMedium)

        Heading("Reliability")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ if (canNotify) app.notifier.test() else openNotificationSettings(context) }) { Text(if (canNotify) "Send test alert" else "Turn on notifications") }
        }
        if (!unrestricted) {
            Text("Android may delay hourly checks to save battery. Reminders already set are not affected.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            TextButton({ context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))) }) { Text("Allow background checks") }
        }

        Text(
            "Heads Up ${BuildConfig.VERSION_NAME}. Not affiliated with UB, D2L or Top Hat. Your password is never saved, and your data stays on this phone.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp),
        )
    }

    leaving?.let { source ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text("Disconnect ${source.label}?") },
            text = { Text("Its items and what you marked done will be removed from this phone. Deadlines you added stay.") },
            confirmButton = { TextButton({ model.disconnect(source); leaving = null }) { Text("Disconnect") } },
            dismissButton = { TextButton({ leaving = null }) { Text("Cancel") } },
        )
    }
    if (pasting) PasteLink(
        host = BuildHooks.endpoints(context).ubLearns.host, scheme = BuildHooks.endpoints(context).ubLearns.scheme, onClose = { pasting = false },
        onFind = { pasting = false; openSignIn(SignInMode.CALENDAR) }, onSave = { model.connectCalendar(it); pasting = false },
    )
    if (picking.isNotEmpty()) PickTime(if (picking == "start") config.quiet.startMin else config.quiet.endMin, { picking = "" }) { min ->
        val q = config.quiet
        model.change(config.copy(quiet = if (picking == "start") q.copy(startMin = min) else q.copy(endMin = min)))
        picking = ""
    }
}

private fun clock(context: android.content.Context, min: Int): String =
    android.text.format.DateFormat.getTimeFormat(context).format(java.util.GregorianCalendar(2026, 0, 1, min / 60, min % 60).time)

@Composable
private fun SourceCard(source: SourceId, state: SourceState?, about: String, now: Long, syncing: Boolean, onConnect: () -> Unit, onLeave: () -> Unit) {
    val connected = state?.connected == true
    val bad = connected && (state.status == SourceStatus.NEEDS_SIGN_IN || state.status == SourceStatus.FAILED)
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 8.dp)) {
            Text(source.label, style = MaterialTheme.typography.titleMedium)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (connected) {
                val last = state.lastSuccess?.let { "Updated ${Format.ago(it, now)}" }
                val text = if (bad) listOfNotNull(state.message, last).joinToString(" ") else last ?: if (syncing) "Checking…" else "Not checked yet"
                Text(text, style = MaterialTheme.typography.bodyMedium, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp))
            }
            Row(Modifier.align(Alignment.End)) {
                if (connected) TextButton(onLeave) { Text("Disconnect") }
                if (!connected || state.status == SourceStatus.NEEDS_SIGN_IN) TextButton(onConnect) {
                    Text(if (source == SourceId.CALENDAR) (if (connected) "Replace link" else "Add link") else if (connected) "Sign in again" else "Sign in")
                }
            }
        }
    }
}

@Composable
private fun PasteLink(host: String, scheme: String, onClose: () -> Unit, onFind: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    val link = CalendarLink.clean(text, host, scheme)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Add your calendar link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Easiest: open your UB Learns calendar here, tap Subscribe, then tap \"Use this link\".")
                FilledTonalButton(onFind) { Text("Open my calendar") }
                Text("Or paste the link. Treat it like a password: anyone who has it can see your calendar.")
                OutlinedTextField(
                    text, { text = it; tried = false }, label = { Text("Calendar link") }, singleLine = true, isError = tried && link == null,
                    supportingText = if (tried && link == null) { { Text("That isn't a UB Learns calendar link. It should end in feed.ics?token= and some letters.") } } else null,
                )
            }
        },
        confirmButton = { TextButton({ if (link != null) onSave(link) else tried = true }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}
