package com.headsup.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.core.Feed
import com.headsup.app.core.TextDiff
import com.headsup.app.core.Update
import com.headsup.app.core.UpdateType
import com.headsup.app.core.shortCourse
import java.time.ZoneId

private fun label(type: UpdateType) = when (type) {
    UpdateType.NEW_WORK -> "New work"
    UpdateType.DUE_CHANGED -> "Deadline moved"
    UpdateType.ANNOUNCEMENT -> "Announcement"
    UpdateType.ANNOUNCEMENT_EDITED -> "Edited announcement"
    UpdateType.NEW_CONTENT -> "New on Top Hat"
    UpdateType.REMOVED -> "Removed"
    UpdateType.COURSE_ADDED -> "Course"
}

private fun icon(type: UpdateType): ImageVector = when (type) {
    UpdateType.NEW_WORK -> Icons.AutoMirrored.Outlined.Assignment
    UpdateType.DUE_CHANGED -> Icons.Outlined.Schedule
    UpdateType.ANNOUNCEMENT -> Icons.Outlined.Campaign
    UpdateType.ANNOUNCEMENT_EDITED -> Icons.Outlined.EditNote
    UpdateType.NEW_CONTENT -> Icons.Outlined.TouchApp
    UpdateType.REMOVED -> Icons.Outlined.RemoveCircleOutline
    UpdateType.COURSE_ADDED -> Icons.Outlined.School
}

@Composable
fun UpdatesScreen(updates: List<Update>?, now: Long?, model: MainModel, modifier: Modifier, top: Int, active: Boolean) {
    if (updates == null || now == null) return
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    // An alert can switch tabs while a sheet is open. It must not be left hanging over the other tab.
    LaunchedEffect(active) { if (!active) openId = null }
    val byCourse by model.byCourse.collectAsStateWithLifecycle()
    var folded by rememberSaveable { mutableStateOf(listOf<String>()) }

    if (updates.isEmpty()) {
        Box(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            EmptyState(Icons.Outlined.Campaign, "No updates yet", "New work, moved deadlines and announcements will show up here.")
        }
        return
    }
    val today = now / com.headsup.app.core.MINUTE
    val groups = remember(updates, byCourse, today) { if (byCourse) Feed.byCourse(updates) else Feed.byAge(updates, now, ZoneId.systemDefault()) }
    LazyColumn(modifier.fillMaxSize(), rememberTopList("$byCourse ${updates.first().id} ${updates.first().foundAt}", top), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)) {
        item("sort", "sort") {
            Choice(listOf(false, true), byCourse, { if (it) "By course" else "Newest first" }, { model.setByCourse(it) }, Modifier.padding(horizontal = Edge, vertical = 4.dp))
        }
        for (group in groups) {
            val open = !byCourse || group.label !in folded
            if (byCourse) stickyHeader("course-${group.label}", "course") {
                CourseHeading(group.label, group.updates.count { !it.read }, open) { folded = if (open) folded + group.label else folded - group.label }
            } else item("age-${group.label}", "age") { Heading(group.label, glide()) }
            if (open) itemsIndexed(group.updates, { _, u -> u.id }, { _, _ -> "row" }) { i, u ->
                UpdateRow(u, i, group.updates.size, now, byCourse, glide()) { openId = u.id; if (!u.read) model.read(u) }
            }
        }
    }
    updates.find { it.id == openId }?.let { u -> Details(u, now) { openId = null } }
}

/** Stays at the top while its course scrolls by. Tapping folds the course away. */
@Composable
private fun CourseHeading(course: String, unread: Int, open: Boolean, onFold: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = if (open) "Hide" else "Show", onClick = onFold)
            .semantics(mergeDescendants = true) { heading(); stateDescription = if (open) "Shown" else "Hidden" }
            .padding(start = Edge + 4.dp, end = Edge + 8.dp, top = 14.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(course, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (unread > 0) Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Text("$unread", Modifier.semantics { contentDescription = "$unread unread" })
        }
        FoldArrow(open)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdateRow(u: Update, index: Int, count: Int, now: Long, byCourse: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val minute = now / com.headsup.app.core.MINUTE
    val detail = remember(u, minute) {
        (if (u.type == UpdateType.ANNOUNCEMENT_EDITED) editSummary(u) else Format.updateDetail(context, u, now)).replace(Regex("\\s+"), " ").trim()
    }
    SegmentedListItem(
        onClick = onOpen, shapes = ListItemDefaults.segmentedShapes(index, count), modifier = modifier.inGroup(), colors = groupColors(),
        verticalAlignment = Alignment.Top,
        leadingContent = {
            Box(
                Modifier.size(40.dp).background(if (u.read) colors.surfaceContainerHighest else colors.primaryContainer, CircleShape), Alignment.Center,
            ) { Icon(icon(u.type), null, Modifier.size(22.dp), if (u.read) colors.onSurfaceVariant else colors.onPrimaryContainer) }
        },
        overlineContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(about(if (byCourse) "" else shortCourse(u.course), label(u.type)), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Format.shortAgo(Feed.shownAt(u), now), maxLines = 1)
                if (!u.read) Box(Modifier.size(8.dp).background(colors.primary, CircleShape).semantics { contentDescription = "Unread" })
            }
        },
        supportingContent = if (detail.isBlank()) null else { { Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
    ) { Text(u.title, fontWeight = if (u.read) FontWeight.Normal else FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Details(u: Update, now: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            SelectionContainer {
                Column {
                    Text(u.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text(u.course, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (u.type == UpdateType.ANNOUNCEMENT_EDITED) "Posted ${Format.day(context, u.at, now)}. Edit noticed ${Format.day(context, u.foundAt, now)}."
                        else "${label(u.type)}, ${Format.day(context, Feed.shownAt(u), now)}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (u.type == UpdateType.ANNOUNCEMENT_EDITED) Edit(u)
                    else Text(Format.updateDetail(context, u, now).ifBlank { "No text." }, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
            u.url?.let { url ->
                FilledTonalButton({ open(context, url) }, Modifier.padding(top = 20.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.padding(end = 8.dp).size(18.dp)); Text("Open in browser")
                }
            }
        }
    }
}

/** The announcement as it reads now, with what changed marked. */
@Composable
private fun Edit(u: Update) {
    val colors = MaterialTheme.colorScheme
    val wasTitle = u.wasTitle ?: u.title
    val pieces = remember(u) { TextDiff.compare(u.wasBody ?: u.body, u.body) }
    if (!TextDiff.same(wasTitle, u.title)) Text("The title was \"$wasTitle\".", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge)
    if (pieces.any { it.change != TextDiff.Change.SAME }) Text(
        "Highlighted words are new. Crossed-out words were removed.", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
    )
    val text = remember(pieces, colors) {
        buildAnnotatedString {
            for (p in pieces) when (p.change) {
                TextDiff.Change.SAME -> append(p.text)
                TextDiff.Change.ADDED -> withStyle(SpanStyle(colors.onTertiaryContainer, fontWeight = FontWeight.SemiBold, background = colors.tertiaryContainer)) { append(p.text) }
                TextDiff.Change.REMOVED -> withStyle(SpanStyle(colors.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)) { append(p.text) }
            }
        }
    }
    Text(if (text.isEmpty()) buildAnnotatedString { append("No text.") } else text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
}
