package com.headsup.app.ui

import android.app.Application
import android.app.UiModeManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.headsup.app.App
import com.headsup.app.BuildHooks
import com.headsup.app.core.Item
import com.headsup.app.core.MINUTE
import com.headsup.app.core.Merged
import com.headsup.app.core.ReminderSettings
import com.headsup.app.core.STALE_AFTER
import com.headsup.app.core.Section
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceState
import com.headsup.app.core.SourceStatus
import com.headsup.app.core.Upcoming
import com.headsup.app.core.Update
import com.headsup.app.data.ThemeChoice
import com.headsup.app.sync.Syncer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class HomeState(
    val sections: Map<Section, List<Merged>>, val sources: List<SourceState>, val now: Long,
) {
    val connected get() = sources.filter { it.connected }
    val problems get() = connected.filter {
        it.status == SourceStatus.NEEDS_SIGN_IN || it.status == SourceStatus.FAILED && it.failures > 0 ||
            now - maxOf(it.lastSuccess ?: 0, it.connectedAt) >= STALE_AFTER
    }
}

class MainModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val dao = app.db.dao()

    /** Re-emits so "Today" and "Overdue" stay right while the app is open. */
    private val clock: Flow<Long> = flow { while (true) { emit(BuildHooks.now()); delay(15_000) } }

    val home = combine(dao.itemsFlow(), dao.statesFlow(), clock) { items, states, now ->
        val merged = Upcoming.merge(items, states.mapNotNull { s -> s.lastSuccess?.let { s.source to it } }.toMap())
        HomeState(Upcoming.sections(merged, now, ZoneId.systemDefault()), states, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val updates = dao.updatesFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as List<Update>?)
    val unread = dao.unreadFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val syncing = app.syncer.running
    val settings = app.settings.flow

    // These run in the app's scope so leaving the screen cannot cut them short.
    private fun run(work: suspend () -> Unit): Job = app.scope.launch { work() }

    /** Background checks can be hours late when the phone is idle, so opening the app catches up. */
    fun syncIfOld() = run {
        val now = BuildHooks.now()
        if (!syncing.value && dao.states().any { it.connected && now - (it.lastAttempt ?: 0) !in 0..10 * MINUTE }) app.syncer.sync()
    }

    fun sync() = run { app.syncer.sync() }
    fun setDone(m: Merged, done: Boolean) = run { app.engine.setDone(m.memberIds, done) }
    fun saveManual(old: Item?, title: String, course: String, dueAt: Long) = run { app.engine.saveManual(old?.id, title, course, dueAt) }
    fun deleteManual(id: String) = run { app.engine.deleteManual(id) }
    fun read(u: Update) = run { dao.setRead(u.id) }
    fun readAll() = run { dao.setAllRead() }
    fun change(how: (ReminderSettings) -> ReminderSettings) = run { app.engine.changeReminders(how) }

    val byCourse = app.settings.byCourse
    fun setByCourse(on: Boolean) = app.settings.setByCourse(on)
    val theme = app.settings.theme
    /** Android remembers this too, so even the launch screen matches. */
    fun setTheme(choice: ThemeChoice) {
        app.settings.setTheme(choice)
        app.getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (choice) {
                ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    fun connectCalendar(link: String) = run {
        app.secrets.set(Syncer.CALENDAR_LINK, link)
        app.engine.connect(SourceId.CALENDAR)
        app.syncer.sync()
    }

    fun disconnect(source: SourceId) = run {
        when (source) {
            SourceId.UB_LEARNS -> app.secrets.set(Syncer.UB_SESSION, null)
            SourceId.TOP_HAT -> app.secrets.set(Syncer.TOP_HAT_SESSION, null)
            SourceId.CALENDAR -> app.secrets.set(Syncer.CALENDAR_LINK, null)
            SourceId.MANUAL -> Unit
        }
        if (source != SourceId.CALENDAR) launchMain { android.webkit.CookieManager.getInstance().removeAllCookies(null) }
        app.engine.disconnect(source)
    }

    private fun launchMain(work: () -> Unit) { viewModelScope.launch { work() } }
}
