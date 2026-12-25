package com.headsup.app.alert

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.headsup.app.BuildHooks
import com.headsup.app.core.ChangeDetector
import com.headsup.app.core.DAY
import com.headsup.app.core.Item
import com.headsup.app.core.Kind
import com.headsup.app.core.Merged
import com.headsup.app.core.ReminderPlanner
import com.headsup.app.core.ReminderSettings
import com.headsup.app.core.STALE_AFTER
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceResult
import com.headsup.app.core.SourceState
import com.headsup.app.core.SourceStatus
import com.headsup.app.core.Upcoming
import com.headsup.app.data.AppDb
import com.headsup.app.data.Fired
import com.headsup.app.data.KnownScope
import com.headsup.app.data.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/** Owns all changes to stored data, and decides what sounds now and when to wake next. */
class Engine(
    private val context: Context,
    private val db: AppDb,
    private val settings: Settings,
    private val notifier: Notifier,
) {
    private val dao = db.dao()
    private val lock = Mutex()
    private fun now() = BuildHooks.now()

    /** Saves one source's result. Ignored if the source was disconnected or reconnected meanwhile. */
    suspend fun apply(source: SourceId, connectedAt: Long, result: SourceResult) = lock.withLock {
        db.withTransaction {
            val state = dao.state(source)?.takeIf { it.connected && it.connectedAt == connectedAt } ?: return@withTransaction
            val now = now()
            when (result) {
                is SourceResult.Ok -> {
                    val diff = ChangeDetector.diff(source, dao.items(source), dao.scopes(source).toSet(), state.lastSuccess == null, result, now, if (result.announcements.isEmpty()) emptyMap() else dao.news().associateBy { it.dedupeKey })
                    dao.upsertItems(diff.upserts)
                    dao.addUpdates(diff.updates)
                    dao.saveUpdates(diff.edited)
                    dao.addScopes(diff.newScopes.map { KnownScope(source, it) })
                    dao.setState(state.copy(lastSuccess = now, lastAttempt = now, status = SourceStatus.OK, message = "", failures = 0, problemAlerted = false))
                    notifier.clearProblem(state)
                }
                is SourceResult.SignInNeeded -> dao.setState(state.copy(lastAttempt = now, status = SourceStatus.NEEDS_SIGN_IN, message = result.message))
                is SourceResult.Failed -> dao.setState(
                    state.copy(lastAttempt = now, status = SourceStatus.FAILED, message = result.message, failures = if (result.network) state.failures else state.failures + 1),
                )
            }
        }
    }

    suspend fun connect(source: SourceId) = lock.withLock {
        val old = dao.state(source)
        dao.setState(
            (old ?: SourceState(source)).copy(connected = true, connectedAt = now(), status = SourceStatus.NEVER_CHECKED, message = "", failures = 0, problemAlerted = false),
        )
        old?.let(notifier::clearProblem)
    }

    suspend fun disconnect(source: SourceId) {
        lock.withLock {
            db.withTransaction {
                dao.setState(SourceState(source))
                dao.deleteItems(source)
                dao.deleteScopes(source)
            }
            notifier.clearProblem(SourceState(source))
        }
        tick()
    }

    suspend fun setDone(ids: List<String>, done: Boolean) {
        lock.withLock {
            db.withTransaction {
                dao.setDone(ids, if (done) now() else null)
                // Bringing an item back should not sound reminders whose time has already gone.
                if (!done) dao.restartReminders(ids, now())
            }
        }
        tick()
    }

    suspend fun saveManual(id: String?, title: String, course: String, dueAt: Long) {
        lock.withLock {
            val now = now()
            val old = id?.let { dao.item(it) }
            val item = old?.copy(title = title, course = course, dueAt = dueAt, dueSetAt = if (old.dueAt != dueAt) now else old.dueSetAt)
                ?: Item(
                    id = "me:${java.util.UUID.randomUUID()}", source = SourceId.MANUAL, scope = "me", course = course, title = title,
                    kind = Kind.MANUAL, dueAt = dueAt, url = null, firstSeenAt = now, dueSetAt = now,
                )
            dao.upsertItems(listOf(item))
        }
        tick()
    }

    suspend fun deleteManual(id: String) {
        lock.withLock { dao.deleteItem(id) }
        tick()
    }

    /** Changes reminder settings without sounding reminders whose time had passed before they were added. */
    suspend fun changeReminders(change: (ReminderSettings) -> ReminderSettings) {
        lock.withLock {
            val old = settings.value
            val new = change(old)
            if ((new.offsetsMin - old.offsetsMin).isNotEmpty()) {
                val planned = merged(dao.states()).flatMap { ReminderPlanner.forItem(it.item, new, ZoneId.systemDefault()) }
                dao.addFired(ReminderPlanner.alreadyPast(planned, old.offsetsMin, now()).map { Fired(it.key, it.dueAt) })
            }
            settings.set(new)
        }
        tick()
    }

    private suspend fun merged(states: List<SourceState>) =
        Upcoming.merge(dao.items(), states.mapNotNull { s -> s.lastSuccess?.let { s.source to it } }.toMap())

    /** Sounds anything due, then sets one alarm for the next thing. Safe to call at any time. */
    suspend fun tick() = lock.withLock {
        val now = now()
        val zone = ZoneId.systemDefault()
        val config = settings.value
        val states = dao.states()
        val merged = merged(states)
        val byId: Map<String, Merged> = merged.associateBy { it.item.id }

        val planned = merged.flatMap { ReminderPlanner.forItem(it.item, config, zone) }
        val fired = dao.fired().toSet()
        val quietEnd = config.quiet.window(now, zone)?.second
        val ripe = ReminderPlanner.ripe(planned, fired, now, quietEnd)
        ripe.fire.forEach { r -> byId[r.itemId]?.let { notifier.reminder(it, r.offsetMin) } }
        dao.addFired(ripe.markFired.map { Fired(it.key, it.dueAt) })
        dao.pruneFired(now - 30 * DAY)
        notifier.keepReminders(merged.filter { !it.item.finished && (it.item.dueAt ?: 0) > now }.mapTo(HashSet()) { it.item.id })

        val wakeups = ArrayList<Long>()
        ReminderPlanner.next(planned, fired, now)?.let { wakeups += it }
        if (ripe.held && quietEnd != null) wakeups += quietEnd

        val waiting = dao.waitingUpdates()
        if (waiting.isNotEmpty()) {
            if (quietEnd == null) {
                notifier.updates(waiting)
                dao.setNotified(waiting.map { it.id })
            } else wakeups += quietEnd
        }

        for (s in states.filter { it.connected && !it.problemAlerted }) {
            val staleAt = (s.lastSuccess?.let { maxOf(it, s.connectedAt) } ?: s.connectedAt) + STALE_AFTER
            val stale = now >= staleAt
            val broken = s.status == SourceStatus.NEEDS_SIGN_IN || s.failures >= FAILURES_BEFORE_ALERT
            if (stale || broken) {
                if (quietEnd == null) {
                    notifier.problem(s, stale && !broken)
                    dao.setState(s.copy(problemAlerted = true))
                } else wakeups += quietEnd
            } else wakeups += staleAt
        }
        schedule(wakeups.minOrNull())
    }

    private fun schedule(at: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) return alarms.cancel(intent)
        val real = BuildHooks.toDeviceTime(at)
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, real, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, real, intent)
    }

    private companion object { const val FAILURES_BEFORE_ALERT = 3 }
}
