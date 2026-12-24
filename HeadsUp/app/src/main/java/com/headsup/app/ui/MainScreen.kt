package com.headsup.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.core.Item
import com.headsup.app.core.Merged
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    UPCOMING("Upcoming", Icons.Default.DateRange),
    UPDATES("Updates", Icons.Default.Notifications),
    SETTINGS("Settings", Icons.Default.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(model: MainModel, requestedTab: String?, onTabHandled: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.UPCOMING) }
    LaunchedEffect(requestedTab) {
        requestedTab?.let { name -> Tab.entries.find { it.name == name }?.let { tab = it }; onTabHandled() }
    }
    val home by model.home.collectAsStateWithLifecycle()
    val updates by model.updates.collectAsStateWithLifecycle()
    val unread by model.unread.collectAsStateWithLifecycle()
    val syncing by model.syncing.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Null: closed. Empty: adding. Otherwise the ID being edited.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    fun toggle(m: Merged) {
        val done = !m.item.finished
        model.setDone(m, done)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (done && snackbar.showSnackbar("Marked done", "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                model.setDone(m, false)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.label) },
                actions = {
                    if (tab == Tab.UPDATES && unread > 0) TextButton(onClick = model::readAll) { Text("Mark all read") }
                    if (tab != Tab.SETTINGS && home?.connected?.isNotEmpty() == true) {
                        IconButton(onClick = model::sync, enabled = !syncing) {
                            if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Refresh, "Check now")
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t }, label = { Text(t.label) },
                        icon = {
                            BadgedBox(badge = { if (t == Tab.UPDATES && unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                Icon(t.icon, null)
                            }
                        },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.UPCOMING) ExtendedFloatingActionButton(onClick = { editing = "" }, icon = { Icon(Icons.Default.Add, "Add deadline") }, text = { Text("Add deadline") })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val body = Modifier.padding(padding)
        when (tab) {
            Tab.UPCOMING -> UpcomingScreen(home, syncing, model, body, onToggle = ::toggle, onEdit = { editing = it.id }, onSettings = { tab = Tab.SETTINGS })
            Tab.UPDATES -> UpdatesScreen(updates, home?.now, model, body)
            Tab.SETTINGS -> SettingsScreen(home, syncing, model, body)
        }
    }

    editing?.let { id ->
        val old: Item? = home?.sections?.values?.flatten()?.find { it.item.id == id }?.item
        if (id.isEmpty() || old != null) {
            EditDeadline(
                old = old, now = home?.now ?: System.currentTimeMillis(), onClose = { editing = null },
                onSave = { title, course, due -> model.saveManual(old, title, course, due); editing = null },
                onDelete = { model.deleteManual(id); editing = null },
            )
        }
    }
}
