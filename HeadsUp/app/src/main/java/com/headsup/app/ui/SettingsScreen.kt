package com.headsup.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.App
import com.headsup.app.BuildHooks
import com.headsup.app.core.CalendarLink
import com.headsup.app.core.ReminderTimes
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceState
import com.headsup.app.core.SourceStatus
import com.headsup.app.data.ThemeChoice

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(home: HomeState?, syncing: Boolean, model: MainModel, modifier: Modifier, top: Int, active: Boolean) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val config by model.settings.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf<SourceId?>(null) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(active) { if (!active) { leaving = null; pasting = false; picking = ""; adding = false } }
    var unrestricted by rememberSaveable { mutableStateOf(true) }
    var canNotify by rememberSaveable { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        unrestricted = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        canNotify = app.notifier.allowed && !app.notifier.remindersMuted
        onPauseOrDispose { }
    }
    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun openSignIn(mode: SignInMode) = signIn.launch(Intent(context, SignInActivity::class.java).putExtra(SignInActivity.MODE, mode.name))
    val list = rememberLazyListState()
    val seen = remember { intArrayOf(top) }
    LaunchedEffect(top) { if (seen[0] != top) { seen[0] = top; list.animateScrollToItem(0) } }
    if (home == null) return
    val small = MaterialTheme.typography.bodyMedium

    // Only what is on screen gets built, which keeps switching to this tab quick.
    LazyColumn(modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
        item("sources") { Heading("Sources") }
        val states = home.sources.associateBy { it.source }
        item("ub") { SourceRow(0, SourceId.UB_LEARNS, Icons.Outlined.School, states[SourceId.UB_LEARNS], "Assignments, quizzes, discussions, announcements and what you've submitted.", home.now, syncing,
            onConnect = { openSignIn(SignInMode.UB_LEARNS) }, onLeave = { leaving = SourceId.UB_LEARNS }) }
        item("calendar") { SourceRow(1, SourceId.CALENDAR, Icons.Outlined.CalendarMonth, states[SourceId.CALENDAR], "Keeps deadlines updating even when your UB sign-in has expired.", home.now, syncing,
            onConnect = { pasting = true }, onLeave = { leaving = SourceId.CALENDAR }) }
        item("tophat") { SourceRow(2, SourceId.TOP_HAT, Icons.Outlined.TouchApp, states[SourceId.TOP_HAT], "New content and what's left to answer. No due dates yet.", home.now, syncing,
            onConnect = { openSignIn(SignInMode.TOP_HAT) }, onLeave = { leaving = SourceId.TOP_HAT }) }
        if (home.connected.isNotEmpty()) item("check") { FilledTonalButton({ model.sync() }, Modifier.padding(start = Edge, top = 8.dp), enabled = !syncing) { Text(if (syncing) "Checking…" else "Check now") } }

        item("reminders") { Column {
        Heading("Remind me before a deadline")
        Column(Modifier.padding(horizontal = Edge).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            if (config.offsetsMin.isEmpty()) Text("You won't get any deadline reminders.", Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error, style = small)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReminderTimes.shown(config.offsetsMin).forEach { min ->
                    val name = Format.offset(min)
                    if (min in ReminderTimes.PRESETS) {
                        val on = min in config.offsetsMin
                        FilterChip(on, { model.change { it.copy(offsetsMin = if (min in it.offsetsMin) it.offsetsMin - min else it.offsetsMin + min) } }, { Text(name) })
                    } else InputChip(
                        true, { model.change { it.copy(offsetsMin = it.offsetsMin - min) } }, { Text(name) },
                        modifier = Modifier.semantics { contentDescription = "Remove $name" },
                        trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(InputChipDefaults.IconSize)) },
                    )
                }
                AssistChip(
                    { adding = true }, { Text("Custom") }, enabled = config.offsetsMin.size < ReminderTimes.MOST,
                    leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
            if (config.offsetsMin.size >= ReminderTimes.MOST) Text("That's the most you can have. Remove one to add another.", style = small)
        }
        } }

        item("quiet") { Column {
        Heading("Quiet hours")
        val quiet = config.quiet
        SegmentedListItem(
            quiet.on, { on -> model.change { it.copy(quiet = it.quiet.copy(on = on)) } }, ListItemDefaults.segmentedShapes(0, if (quiet.on) 3 else 1), Modifier.inGroup(),
            colors = groupColors(), leadingContent = { Icon(Icons.Outlined.Bedtime, null) }, trailingContent = { Switch(quiet.on, null) },
            supportingContent = { Text("Reminders 3 hours or less before a deadline still sound.") },
        ) { Text("Hold alerts overnight") }
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            quiet.on, enter = androidx.compose.animation.expandVertically(motion.defaultSpatialSpec()) + androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()),
            exit = androidx.compose.animation.shrinkVertically(motion.defaultSpatialSpec()) + androidx.compose.animation.fadeOut(motion.fastEffectsSpec()),
        ) {
            Column {
                TimeRow(1, "From", clock(context, quiet.startMin)) { picking = "start" }
                TimeRow(2, "To", clock(context, quiet.endMin)) { picking = "end" }
                if (quiet.startMin == quiet.endMin) Text("Both times are the same, so quiet hours are off.", Modifier.padding(horizontal = Edge + 4.dp, vertical = 6.dp), style = small)
            }
        }
        } }

        item("look") { Column {
        Heading("Appearance")
        Choice(
            ThemeChoice.entries, theme, { it.label }, model::setTheme, Modifier.padding(horizontal = Edge),
            { when (it) { ThemeChoice.SYSTEM -> Icons.Outlined.SettingsSuggest; ThemeChoice.LIGHT -> Icons.Outlined.LightMode; ThemeChoice.DARK -> Icons.Outlined.DarkMode } },
        )
        } }

        item("reliability") { Column {
        Heading("Reliability")
        val rows = if (unrestricted) 1 else 2
        SegmentedListItem(
            { if (canNotify) app.notifier.test() else openNotificationSettings(context) }, ListItemDefaults.segmentedShapes(0, rows), Modifier.inGroup(),
            colors = groupColors(), leadingContent = { Icon(Icons.Outlined.NotificationsActive, null) },
            supportingContent = { Text(if (canNotify) "See and hear what a reminder is like." else "Alerts are off, so reminders can't reach you.") },
        ) { Text(if (canNotify) "Send test alert" else "Turn on notifications") }
        if (!unrestricted) SegmentedListItem(
            { context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))) },
            ListItemDefaults.segmentedShapes(1, rows), Modifier.inGroup(), colors = groupColors(), leadingContent = { Icon(Icons.Outlined.BatterySaver, null) },
            supportingContent = { Text("Android may delay hourly checks to save battery. Reminders already set are not affected.") },
        ) { Text("Allow background checks") }
        } }

        item("about") { Text(
            "Not affiliated with UB, D2L or Top Hat. Your password is never saved, and your data stays on this phone.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Edge + 4.dp, end = Edge, top = 24.dp),
        ) }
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
    if (adding) AddReminder({ adding = false }) { min -> model.change { it.copy(offsetsMin = it.offsetsMin + min) }; adding = false }
    if (picking.isNotEmpty()) {
        val start = picking == "start"
        PickTime(if (start) config.quiet.startMin else config.quiet.endMin, { picking = "" }) { min ->
            model.change { it.copy(quiet = if (start) it.quiet.copy(startMin = min) else it.quiet.copy(endMin = min)) }
            picking = ""
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimeRow(index: Int, label: String, time: String, onClick: () -> Unit) = SegmentedListItem(
    onClick, ListItemDefaults.segmentedShapes(index, 3), Modifier.inGroup(), colors = groupColors(),
    trailingContent = { Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
) { Text(label) }

@Composable
private fun AddReminder(onClose: () -> Unit, onAdd: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf(ReminderTimes.Unit.HOURS) }
    val minutes = ReminderTimes.parse(text, unit)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Custom reminder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    text, { new -> text = new.filter { it.isDigit() }.take(5) }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text("How long before") }, singleLine = true,
                    isError = text.isNotEmpty() && minutes == null,
                    supportingText = {
                        Text(if (text.isNotEmpty() && minutes == null) "Pick from 5 minutes to 60 days." else minutes?.let { "Reminds you ${Format.offset(it)} before every deadline." } ?: "From 5 minutes to 60 days.")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { minutes?.let(onAdd) },
                )
                Choice(ReminderTimes.Unit.entries, unit, { it.label }, { unit = it })
            }
        },
        confirmButton = { TextButton({ minutes?.let(onAdd) }, enabled = minutes != null) { Text("Add") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

private fun clock(context: android.content.Context, min: Int): String =
    android.text.format.DateFormat.getTimeFormat(context).format(java.util.GregorianCalendar(2026, 0, 1, min / 60, min % 60).time)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceRow(
    index: Int, source: SourceId, icon: ImageVector, state: SourceState?, about: String, now: Long, syncing: Boolean, onConnect: () -> Unit, onLeave: () -> Unit,
) {
    val connected = state?.connected == true
    val signIn = connected && state.status == SourceStatus.NEEDS_SIGN_IN
    val bad = signIn || connected && state.status == SourceStatus.FAILED
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, 3), modifier = Modifier.inGroup(), colors = groupColors(), verticalAlignment = Alignment.Top,
        leadingContent = { Icon(icon, null, tint = if (connected && !bad) colors.primary else colors.onSurfaceVariant) },
        supportingContent = {
            Column(Modifier.fillMaxWidth()) {
                Text(about)
                if (connected) {
                    val last = state.lastSuccess?.let { "Updated ${Format.ago(it, now)}" }
                    val text = if (bad) listOfNotNull(state.message, last).joinToString(" ") else last ?: if (syncing) "Checking…" else "Not checked yet"
                    Text(text, Modifier.padding(top = 4.dp), color = if (bad) colors.error else colors.onSurface)
                }
                Row(Modifier.align(Alignment.End).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (connected) TextButton(onLeave) { Text("Disconnect") }
                    val label = if (source == SourceId.CALENDAR) (if (connected) "Replace link" else "Add link") else if (connected) "Sign in again" else "Sign in"
                    if (!connected) FilledTonalButton(onConnect) { Text(label) } else if (signIn) Button(onConnect) { Text(label) }
                }
            }
        },
    ) { Text(source.label, style = MaterialTheme.typography.titleMedium) }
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
