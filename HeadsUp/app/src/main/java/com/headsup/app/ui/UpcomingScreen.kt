package com.headsup.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.headsup.app.App
import com.headsup.app.core.DAY
import com.headsup.app.core.Item
import com.headsup.app.core.Merged
import com.headsup.app.core.Section
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceStatus
import com.headsup.app.core.shortCourse

internal fun open(context: Context, url: String) = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
} catch (e: ActivityNotFoundException) {
    Toast.makeText(context, "No browser found to open this", Toast.LENGTH_LONG).show()
}

internal fun openNotificationSettings(context: Context) = context.startActivity(
    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
)

@Composable
fun Notice(title: String, text: String, bad: Boolean, action: String, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(if (bad) colors.errorContainer else colors.tertiaryContainer, if (bad) colors.onErrorContainer else colors.onTertiaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
            TextButton(onAction, Modifier.align(Alignment.End)) { Text(action, color = if (bad) colors.onErrorContainer else colors.onTertiaryContainer) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(
    home: HomeState?, syncing: Boolean, model: MainModel, modifier: Modifier,
    onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit, onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var canNotify by rememberSaveable { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) { canNotify = app.notifier.allowed && !app.notifier.remindersMuted; onPauseOrDispose { } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        // Android stops showing the prompt after two refusals.
        if (!granted) openNotificationSettings(context)
    }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var showUndated by rememberSaveable { mutableStateOf(false) }
    if (home == null) return
    val firstRow = home.problems.firstOrNull()?.source ?: home.sections.entries.firstOrNull()?.let { (s, list) -> "$s ${list.first().item.id}" }
    val list = rememberTopList("$canNotify $firstRow")

    PullToRefreshBox(isRefreshing = syncing, onRefresh = { if (home.connected.isNotEmpty()) model.sync() }, modifier = modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
            if (!canNotify) item("notify") {
                Notice("Reminders can't reach you", "Notifications are off for this app.", true, "Turn on") {
                    if (Build.VERSION.SDK_INT >= 33 && !app.notifier.allowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
                }
            }
            items(home.problems, key = { "problem-${it.source}" }) { s ->
                val last = s.lastSuccess?.let { "Last updated ${Format.ago(it, home.now)}. " } ?: ""
                val signIn = s.status == SourceStatus.NEEDS_SIGN_IN
                Notice(
                    if (signIn) "${s.source.label} needs you to sign in" else "${s.source.label} isn't updating",
                    "${last}New work may be missing here.", false, "Fix in Settings", onSettings,
                )
            }
            val open = home.sections.filterKeys { it != Section.DONE && it != Section.NO_DATE }
            if (open.isEmpty()) item("empty") { Empty(home, syncing, onSettings) }
            for ((section, rows) in open) section(section, rows, home.now, onToggle, onEdit)
            // Folded away so they don't crowd real deadlines. The count stays visible.
            home.sections[Section.NO_DATE]?.let { rows ->
                folded(Section.NO_DATE, "${rows.size} with no due date", rows, showUndated, home.now, { showUndated = !showUndated }, onToggle, onEdit)
            }
            home.sections[Section.DONE]?.let { rows ->
                folded(Section.DONE, "${rows.size} done", rows, showDone, home.now, { showDone = !showDone }, onToggle, onEdit)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    section: Section, list: List<Merged>, now: Long, onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit,
) {
    item("head-$section") {
        Text(
            section.label, style = MaterialTheme.typography.titleSmall,
            color = if (section == Section.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
        )
    }
    items(list, key = { it.item.id }) { ItemRow(it, section, now, onToggle, onEdit) }
}

private fun androidx.compose.foundation.lazy.LazyListScope.folded(
    section: Section, label: String, rows: List<Merged>, open: Boolean, now: Long,
    onFold: () -> Unit, onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit,
) {
    item("fold-$section") {
        TextButton(onFold, Modifier.padding(start = 4.dp, top = 12.dp)) { Text("${if (open) "Hide" else "Show"} $label") }
    }
    if (open) items(rows, key = { it.item.id }) { ItemRow(it, section, now, onToggle, onEdit) }
}

@Composable
private fun ItemRow(m: Merged, section: Section, now: Long, onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit) {
    val context = LocalContext.current
    val item = m.item
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = item.source == SourceId.MANUAL || item.url != null) { if (item.source == SourceId.MANUAL) onEdit(item) else item.url?.let { open(context, it) } }
            .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            item.finished, { onToggle(m) }, enabled = !item.submitted,
            modifier = Modifier.semantics { contentDescription = if (item.finished) "Done: ${item.title}" else "Mark done: ${item.title}" },
        )
        Column(Modifier.weight(1f)) {
            Text(
                item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
                textDecoration = if (section == Section.DONE) TextDecoration.LineThrough else null,
            )
            val parts = listOf(shortCourse(item.course), if (item.submitted) "Submitted" else item.kind.label).filter { it.isNotBlank() }.distinct()
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        item.dueAt?.let { due ->
            val soon = section != Section.DONE && due - now < DAY
            Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Text(
                    Format.dayName(due, now), style = MaterialTheme.typography.labelLarge,
                    color = if (section == Section.OVERDUE) colors.error else if (soon) colors.tertiary else colors.onSurface,
                )
                Text(Format.time(context, due), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.outlineVariant)
}

@Composable
private fun Empty(home: HomeState, syncing: Boolean, onSettings: () -> Unit) {
    val none = home.connected.isEmpty()
    // Only claim nothing is due when every source has actually answered.
    val sure = !none && home.problems.isEmpty() && home.connected.all { it.lastSuccess != null }
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when { none -> "Connect your courses"; sure -> "Nothing due"; syncing -> "Checking your courses"; else -> "Nothing to show yet" },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            when {
                none -> "Sign in to UB Learns and Top Hat to see your deadlines here. You can also add your own."
                sure -> "New work will appear here and you'll get an alert."
                syncing -> "This can take a moment the first time."
                else -> "Some sources haven't answered, so there may be work that isn't listed."
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (none) Button(onSettings, Modifier.padding(top = 8.dp)) { Text("Connect") }
        else if (!sure && !syncing) OutlinedButton(onSettings, Modifier.padding(top = 8.dp)) { Text("Check Settings") }
    }
}
