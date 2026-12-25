package com.headsup.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.BuildConfig
import com.headsup.app.core.Item
import com.headsup.app.core.Merged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Filled icon for the open tab, outlined for the others. */
enum class Tab(val label: String, val on: ImageVector, val off: ImageVector) {
    UPCOMING("Upcoming", Icons.AutoMirrored.Filled.EventNote, Icons.AutoMirrored.Outlined.EventNote),
    UPDATES("Updates", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val motion = MaterialTheme.motionScheme
    // Null: closed. Empty: adding. Otherwise the ID being edited.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    // Tapping the open tab scrolls it back to the top.
    val tops = remember { mutableStateListOf(0, 0, 0) }
    // Tabs stay built once made, so switching only has to draw. The others are made just after the first is on screen.
    var warm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(500); warm = true }
    // Each tab keeps its own place, including how far its title has folded.
    val bars = Tab.entries.map { TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState()) }
    val bar = bars[tab.ordinal]
    // A phone on its side is short, so the bars shrink to leave room for the list.
    val short = LocalConfiguration.current.screenHeightDp < 480
    val wide by remember(bar) { derivedStateOf { bar.state.collapsedFraction < 0.5f } }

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

    BackHandler(tab != Tab.UPCOMING) { tab = Tab.UPCOMING }
    Scaffold(
        topBar = {
            val title = @Composable { Text(tab.label) }
            val subtitle = @Composable {
                Text(
                    when (tab) {
                        Tab.UPCOMING -> summary(home)
                        Tab.UPDATES -> if (unread > 0) "$unread unread" else if (updates.isNullOrEmpty()) null else "All read"
                        Tab.SETTINGS -> "Heads Up ${BuildConfig.VERSION_NAME}"
                    }.orEmpty(),
                )
            }
            val actions: @Composable RowScope.() -> Unit = {
                if (tab == Tab.UPDATES && unread > 0) IconButton({ model.readAll() }) { Icon(Icons.Outlined.DoneAll, "Mark all read") }
                if (tab != Tab.SETTINGS && home?.connected?.isNotEmpty() == true) {
                    if (syncing) Box(Modifier.size(48.dp).semantics { contentDescription = "Checking" }, Alignment.Center) { LoadingIndicator(Modifier.size(32.dp)) }
                    else IconButton({ model.sync() }) { Icon(Icons.Default.Refresh, "Check now") }
                }
            }
            if (short) TopAppBar(title, subtitle, actions = actions, scrollBehavior = bar)
            else MediumFlexibleTopAppBar(title, subtitle = subtitle, actions = actions, scrollBehavior = bar)
        },
        bottomBar = {
            ShortNavigationBar(arrangement = if (short) ShortNavigationBarArrangement.Centered else ShortNavigationBarArrangement.EqualWeight) {
                Tab.entries.forEach { t ->
                    ShortNavigationBarItem(
                        iconPosition = if (short) NavigationItemIconPosition.Start else NavigationItemIconPosition.Top,
                        selected = tab == t, onClick = { if (tab == t) tops[t.ordinal]++ else { warm = true; tab = t } }, label = { Text(t.label) },
                        icon = {
                            BadgedBox(badge = { if (t == Tab.UPDATES && unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                Icon(if (tab == t) t.on else t.off, null)
                            }
                        },
                    )
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                tab == Tab.UPCOMING, enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            ) {
                ExtendedFloatingActionButton(
                    text = { Text("Add deadline") }, icon = { Icon(Icons.Default.Add, "Add deadline") }, onClick = { editing = "" }, expanded = wide && !short,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            for (shown in Tab.entries) if (shown == tab || warm) key(shown) {
                val alpha = animateFloatAsState(if (shown == tab) 1f else 0f, motion.fastEffectsSpec(), label = "tab")
                Box(Modifier.zIndex(if (shown == tab) 1f else 0f).showAt(alpha)) {
                    val body = Modifier.nestedScroll(bars[shown.ordinal].nestedScrollConnection)
                    val taps = tops[shown.ordinal]
                    when (shown) {
                        Tab.UPCOMING -> UpcomingScreen(home, syncing, model, body, taps, onToggle = ::toggle, onEdit = { editing = it.id }, onSettings = { tab = Tab.SETTINGS })
                        Tab.UPDATES -> UpdatesScreen(updates, home?.now, model, body, taps, shown == tab)
                        Tab.SETTINGS -> SettingsScreen(home, syncing, model, body, taps, shown == tab)
                    }
                }
            }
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

/** Fades with [alpha]. At zero the tab is not placed at all, so it cannot be drawn, tapped or read aloud. */
private fun Modifier.showAt(alpha: State<Float>) = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width, content.height) {
        if (alpha.value > 0f) content.placeWithLayer(0, 0) { this.alpha = alpha.value }
    }
}
