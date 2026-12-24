package com.headsup.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.headsup.app.core.Update
import com.headsup.app.core.UpdateType
import com.headsup.app.core.shortCourse

private fun label(type: UpdateType) = when (type) {
    UpdateType.NEW_WORK -> "New work"
    UpdateType.DUE_CHANGED -> "Deadline moved"
    UpdateType.ANNOUNCEMENT -> "Announcement"
    UpdateType.NEW_CONTENT -> "New on Top Hat"
    UpdateType.REMOVED -> "Removed"
    UpdateType.COURSE_ADDED -> "New course"
}

@Composable
fun UpdatesScreen(updates: List<Update>?, now: Long?, model: MainModel, modifier: Modifier) {
    if (updates == null || now == null) return
    val context = LocalContext.current
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }

    if (updates.isEmpty()) {
        Text(
            "New work, moved deadlines and announcements will show up here.", textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp),
        )
        return
    }
    LazyColumn(modifier.fillMaxSize(), rememberTopList(updates.first().id)) {
        items(updates, key = { it.id }) { u ->
            Row(Modifier.fillMaxWidth().clickable { openId = u.id; if (!u.read) model.read(u) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Box(Modifier.padding(top = 6.dp, end = 12.dp).size(8.dp).then(if (u.read) Modifier else Modifier.background(MaterialTheme.colorScheme.primary, CircleShape).semantics { contentDescription = "Unread" }))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${label(u.type)} · ${shortCourse(u.course)} · ${Format.ago(shownAt(u), now)}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(u.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (u.read) FontWeight.Normal else FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val detail = Format.updateDetail(context, u, now)
                    if (detail.isNotBlank()) Text(detail.replace(Regex("\\s+"), " "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(Modifier.padding(start = 36.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }

    updates.find { it.id == openId }?.let { u ->
        AlertDialog(
            onDismissRequest = { openId = null },
            title = { Text(u.title) },
            text = {
                SelectionContainer {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("${u.course}\n${label(u.type)}, ${Format.day(context, shownAt(u), now)}", style = MaterialTheme.typography.labelMedium)
                        Text(Format.updateDetail(context, u, now).ifBlank { "No text." }, Modifier.padding(top = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton({ openId = null }) { Text("Close") } },
            dismissButton = u.url?.let { url -> { TextButton({ open(context, url) }) { Text("Open in browser") } } },
        )
    }
}

private fun shownAt(u: Update) = if (u.type == UpdateType.ANNOUNCEMENT) u.at else u.foundAt
