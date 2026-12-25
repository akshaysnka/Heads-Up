package com.headsup.app.alert

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.headsup.app.MainActivity
import com.headsup.app.R
import com.headsup.app.core.Merged
import com.headsup.app.core.SourceState
import com.headsup.app.core.Update
import com.headsup.app.core.UpdateType
import com.headsup.app.core.shortCourse
import com.headsup.app.ui.Format
import com.headsup.app.ui.editSummary

class Notifier(private val context: Context) {
    private val system = context.getSystemService(NotificationManager::class.java)

    init {
        fun channel(id: String, name: String, importance: Int, about: String) =
            system.createNotificationChannel(NotificationChannel(id, name, importance).apply { description = about })
        channel(DEADLINES, "Deadline reminders", NotificationManager.IMPORTANCE_HIGH, "Before each due date")
        channel(NEW, "New work and changes", NotificationManager.IMPORTANCE_DEFAULT, "New items, moved deadlines and removals")
        channel(NEWS, "Announcements", NotificationManager.IMPORTANCE_DEFAULT, "Course announcements")
        channel(PROBLEMS, "Update problems", NotificationManager.IMPORTANCE_DEFAULT, "When a source stops updating")
    }

    val allowed: Boolean
        get() = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (android.os.Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    val remindersMuted: Boolean
        get() = system.getNotificationChannel(DEADLINES)?.importance == NotificationManager.IMPORTANCE_NONE

    // Notifications can sit for days, so they use dates, never "tomorrow" or "in 3 hours".
    fun reminder(m: Merged, offsetMin: Int) {
        val due = m.item.dueAt ?: return
        val done = Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.DONE)
            .setData(Uri.fromParts("headsup", m.item.id, null)).putExtra(ActionReceiver.IDS, m.memberIds.toTypedArray())
        val builder = base(DEADLINES, m.item.title, listOf("Due ${Format.fixed(context, due)}", shortCourse(m.item.course)).filter { it.isNotBlank() }.joinToString(" · "), MainActivity.UPCOMING)
            .setSubText("${Format.offset(offsetMin)} before").setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Mark done", PendingIntent.getBroadcast(context, 0, done, FLAGS))
        m.item.url?.let { url ->
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.addAction(0, "Open", PendingIntent.getActivity(context, 0, view, FLAGS))
        }
        post(reminderTag(m.item.id), builder)
    }

    fun updates(list: List<Update>) {
        for ((channel, group) in list.groupBy { if (it.type == UpdateType.ANNOUNCEMENT || it.type == UpdateType.ANNOUNCEMENT_EDITED) NEWS else NEW }) {
            if (group.size <= MAX_SEPARATE) {
                for (u in group) post("update:${u.id}", base(channel, headline(u), detail(u), MainActivity.UPDATES))
            } else {
                val what = if (channel == NEWS) if (group.all { it.type == UpdateType.ANNOUNCEMENT }) "new announcements" else "announcements, new and edited" else "course updates"
                val style = NotificationCompat.InboxStyle()
                group.take(6).forEach { style.addLine("${shortCourse(it.course)}: ${it.title}") }
                if (group.size > 6) style.setSummaryText("+${group.size - 6} more")
                val courses = group.map { shortCourse(it.course) }.distinct()
                post(
                    "updates:$channel:${group.last().id}",
                    base(channel, "${group.size} $what", courses.take(3).joinToString() + if (courses.size > 3) " and more" else "", MainActivity.UPDATES).setStyle(style),
                )
            }
        }
    }

    private fun headline(u: Update) = when (u.type) {
        UpdateType.NEW_WORK -> "New: ${u.title}"
        UpdateType.DUE_CHANGED -> "Deadline moved: ${u.title}"
        UpdateType.NEW_CONTENT -> "New on Top Hat: ${u.title}"
        UpdateType.REMOVED -> "Removed: ${u.title}"
        UpdateType.ANNOUNCEMENT_EDITED -> "Edited: ${u.title}"
        UpdateType.ANNOUNCEMENT, UpdateType.COURSE_ADDED -> u.title
    }

    private fun detail(u: Update): String {
        val course = shortCourse(u.course)
        return when (u.type) {
            UpdateType.ANNOUNCEMENT -> if (u.body.isBlank()) course else "$course: ${u.body.take(400)}"
            UpdateType.ANNOUNCEMENT_EDITED -> "$course: ${editSummary(u).take(400)}"
            UpdateType.COURSE_ADDED -> u.body
            else -> "$course · ${Format.updateDetail(u) { Format.fixed(context, it) }}"
        }
    }

    fun problem(state: SourceState, stale: Boolean) {
        val text = state.message.ifBlank { "Nothing has come in for over a day." }
        val title = if (stale) "${state.source.label} hasn't updated for a day" else "${state.source.label} needs attention"
        post(problemTag(state), base(PROBLEMS, title, "$text Saved reminders still work.", MainActivity.SETTINGS))
    }

    fun clearProblem(state: SourceState) = system.cancel(problemTag(state), ID)

    fun test() = post("test", base(DEADLINES, "Test alert", "Deadline reminders will look and sound like this.", MainActivity.SETTINGS).setPriority(NotificationCompat.PRIORITY_HIGH))

    /** Clears reminders that no longer apply. */
    fun keepReminders(ids: Set<String>) {
        val keep = ids.mapTo(HashSet(), ::reminderTag)
        system.activeNotifications.filter { it.tag?.startsWith("due:") == true && it.tag !in keep }.forEach { system.cancel(it.tag, it.id) }
    }

    private fun base(channel: String, title: String, text: String, tab: String): NotificationCompat.Builder {
        val open = Intent(context, MainActivity::class.java).setAction("open.$tab").putExtra(MainActivity.TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notify)
            .setColor(context.getColor(R.color.brand)).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(context, 0, open, FLAGS)).setAutoCancel(true)
            // When Android bundles these together, deadlines come first.
            .setSortKey(if (channel == DEADLINES) "0" else "1")
    }

    @Suppress("MissingPermission")
    private fun post(tag: String, builder: NotificationCompat.Builder) {
        if (allowed) NotificationManagerCompat.from(context).notify(tag, ID, builder.build())
    }

    private fun reminderTag(id: String) = "due:$id"
    private fun problemTag(state: SourceState) = "problem:${state.source}"

    private companion object {
        const val DEADLINES = "deadlines"
        const val NEW = "new_work"
        const val NEWS = "announcements"
        const val PROBLEMS = "problems"
        const val ID = 1
        const val MAX_SEPARATE = 4
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
