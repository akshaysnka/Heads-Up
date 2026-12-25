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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import kotlinx.coroutines.launch

internal fun open(context: Context, url: String) = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
} catch (e: ActivityNotFoundException) {
    Toast.makeText(context, "No browser found to open this", Toast.LENGTH_LONG).show()
}

internal fun openNotificationSettings(context: Context) = context.startActivity(
    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
)

/** The line under the title: how much is coming, at a glance. */
fun summary(home: HomeState?): String? {
    if (home == null) return null
    val late = home.sections[Section.OVERDUE].orEmpty().size
    val week = home.sections[Section.TODAY].orEmpty().size + home.sections[Section.WEEK].orEmpty().size
    val later = home.sections[Section.LATER].orEmpty().size
    if (late + week + later == 0) return null
    val soon = if (week == 0) "nothing in the next 7 days" else "$week in the next 7 days"
    return (if (late > 0) "$late overdue, $soon" else soon).replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpcomingScreen(
    home: HomeState?, syncing: Boolean, model: MainModel, modifier: Modifier, top: Int,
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
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(pulled) { if (pulled) { model.sync().join(); pulled = false } }
    if (home == null) return
    val firstRow = home.problems.firstOrNull()?.source ?: home.sections.entries.firstOrNull()?.let { (s, list) -> "$s ${list.first().item.id}" }
    val list = rememberTopList("$canNotify $firstRow", top)
    val pull = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    /** Folds sit at the bottom, where newly shown rows would land out of sight. */
    fun reveal(section: Section) = scope.launch {
        val head = list.layoutInfo.visibleItemsInfo.find { it.key == "fold-$section" } ?: return@launch
        withFrameNanos { }
        list.animateScrollBy(head.offset - list.layoutInfo.viewportSize.height * 0.2f)
    }

    PullToRefreshBox(
        isRefreshing = pulled, onRefresh = { if (home.connected.isNotEmpty()) pulled = true }, modifier = modifier.fillMaxSize(), state = pull,
        indicator = { PullToRefreshDefaults.LoadingIndicator(pull, pulled, Modifier.align(Alignment.TopCenter)) },
    ) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
            if (!canNotify) item("notify", "notice") {
                Notice("Reminders can't reach you", "Notifications are off for this app.", true, "Turn on", glide()) {
                    if (Build.VERSION.SDK_INT >= 33 && !app.notifier.allowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
                }
            }
            items(home.problems, { "problem-${it.source}" }, { "notice" }) { s ->
                val last = s.lastSuccess?.let { "Last updated ${Format.ago(it, home.now)}. " } ?: ""
                val signIn = s.status == SourceStatus.NEEDS_SIGN_IN
                Notice(
                    if (signIn) "${s.source.label} needs you to sign in" else "${s.source.label} isn't updating",
                    "${last}New work may be missing here.", false, "Fix in Settings", glide(), onSettings,
                )
            }
            val open = home.sections.filterKeys { it != Section.DONE && it != Section.NO_DATE }
            if (open.isEmpty()) item("empty", "empty") { Empty(home, syncing, onSettings, glide()) }
            for ((section, rows) in open) {
                item("head-$section", "head") {
                    Heading(section.label, glide(), if (section == Section.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
                rows(section, rows, home.now, onToggle, onEdit)
            }
            // Folded away so they don't crowd real deadlines. The count stays visible.
            home.sections[Section.NO_DATE]?.let { rows ->
                fold(Section.NO_DATE, "${rows.size} with no due date", showUndated) { showUndated = !showUndated; if (showUndated) reveal(Section.NO_DATE) }
                if (showUndated) rows(Section.NO_DATE, rows, home.now, onToggle, onEdit)
            }
            home.sections[Section.DONE]?.let { rows ->
                fold(Section.DONE, "${rows.size} done", showDone) { showDone = !showDone; if (showDone) reveal(Section.DONE) }
                if (showDone) rows(Section.DONE, rows, home.now, onToggle, onEdit)
            }
        }
    }
}

private fun LazyListScope.rows(section: Section, rows: List<Merged>, now: Long, onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit) =
    itemsIndexed(rows, { _, it -> it.item.id }, { _, _ -> "row" }) { i, m -> ItemRow(m, section, i, rows.size, now, glide(), onToggle, onEdit) }

private fun LazyListScope.fold(section: Section, label: String, open: Boolean, onFold: () -> Unit) = item("fold-$section", "fold") {
    TextButton(onFold, glide().padding(start = 8.dp, top = 12.dp, bottom = 4.dp)) {
        Text("${if (open) "Hide" else "Show"} $label", Modifier.padding(end = 4.dp))
        FoldArrow(open)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ItemRow(m: Merged, section: Section, index: Int, count: Int, now: Long, modifier: Modifier, onToggle: (Merged) -> Unit, onEdit: (Item) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val item = m.item
    // At very large text sizes the time moves under the title, so neither is squeezed.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val time: (@Composable () -> Unit)? = item.dueAt?.let { due -> { Due(due, now, section, stacked) } }
    SegmentedListItem(
        onClick = { if (item.source == SourceId.MANUAL) onEdit(item) else item.url?.let { open(context, it) } },
        shapes = ListItemDefaults.segmentedShapes(index, count), modifier = modifier.inGroup(),
        enabled = item.source == SourceId.MANUAL || item.url != null, colors = rowColors(),
        leadingContent = {
            Checkbox(
                item.finished,
                { haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff); onToggle(m) }, enabled = !item.submitted,
                modifier = Modifier.semantics { contentDescription = if (item.finished) "Done: ${item.title}" else "Mark done: ${item.title}" },
            )
        },
        trailingContent = if (stacked) null else time,
        supportingContent = {
            Column {
                Text(about(shortCourse(item.course), if (item.submitted) "Submitted" else item.kind.label), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (stacked) time?.invoke()
            }
        },
    ) {
        Text(item.title, maxLines = 3, overflow = TextOverflow.Ellipsis, textDecoration = if (section == Section.DONE) TextDecoration.LineThrough else null)
    }
}

/** Rows with no link still show at full strength: they are not turned off, there is just nothing to open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rowColors() = MaterialTheme.colorScheme.run {
    ListItemDefaults.segmentedColors(
        containerColor = surfaceContainer, disabledContainerColor = surfaceContainer, disabledContentColor = onSurface,
        disabledLeadingContentColor = onSurfaceVariant, disabledTrailingContentColor = onSurfaceVariant, disabledSupportingContentColor = onSurfaceVariant,
    )
}

/** "CSE 250  Quiz", with the course standing out. */
@Composable
fun about(course: String, what: String) = buildAnnotatedString {
    if (course.isNotBlank()) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(course) }
    if (course.isNotBlank() && what.isNotBlank()) append("  ")
    append(what)
}

/** Colour appears here and nowhere else on the screen, so urgent work stands out. */
@Composable
private fun Due(due: Long, now: Long, section: Section, stacked: Boolean) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val (fill, ink) = when {
        section == Section.OVERDUE -> colors.errorContainer to colors.onErrorContainer
        section != Section.DONE && due - now < DAY -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> Color.Transparent to colors.onSurfaceVariant
    }
    val today = section == Section.TODAY
    Column(
        Modifier.padding(top = if (stacked) 6.dp else 0.dp).background(fill, MaterialTheme.shapes.medium)
            .padding(horizontal = if (fill == Color.Transparent) 0.dp else 10.dp, vertical = 6.dp),
        horizontalAlignment = if (stacked) Alignment.Start else Alignment.End,
    ) {
        Text(if (today) Format.time(context, due) else Format.dayName(due, now), style = MaterialTheme.typography.labelLarge, color = if (fill == Color.Transparent) colors.onSurface else ink)
        Text(if (today) "in ${Format.span(due - now)}" else Format.time(context, due), style = MaterialTheme.typography.bodySmall, color = ink)
    }
}

@Composable
private fun Empty(home: HomeState, syncing: Boolean, onSettings: () -> Unit, modifier: Modifier) {
    val none = home.connected.isEmpty()
    // Only claim nothing is due when every source has actually answered.
    val sure = !none && home.problems.isEmpty() && home.connected.all { it.lastSuccess != null }
    EmptyState(
        when { none -> Icons.Outlined.School; sure -> Icons.Default.Check; syncing -> Icons.Outlined.Sync; else -> Icons.Outlined.CloudOff },
        when { none -> "Connect your courses"; sure -> "Nothing due"; syncing -> "Checking your courses"; else -> "Nothing to show yet" },
        when {
            none -> "Sign in to UB Learns and Top Hat to see your deadlines here. You can also add your own."
            sure -> "New work will appear here and you'll get an alert."
            syncing -> "This can take a moment the first time."
            else -> "Some sources haven't answered, so there may be work that isn't listed."
        },
        modifier,
    ) {
        if (none) Button(onSettings, Modifier.padding(top = 8.dp)) { Text("Connect") }
        else if (!sure && !syncing) FilledTonalButton(onSettings, Modifier.padding(top = 8.dp)) { Text("Check Settings") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(bottom = 12.dp).size(112.dp).background(colors.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
            Icon(icon, null, Modifier.size(48.dp), colors.onPrimaryContainer)
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        action()
    }
}
