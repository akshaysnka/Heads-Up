package com.headsup.app.ui

import android.content.Context
import android.text.format.DateFormat
import com.headsup.app.core.DAY
import com.headsup.app.core.HOUR
import com.headsup.app.core.MINUTE
import com.headsup.app.core.TextDiff
import com.headsup.app.core.Update
import com.headsup.app.core.UpdateType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

object Format {
    private fun date(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    fun time(context: Context, at: Long): String = DateFormat.getTimeFormat(context).format(Date(at))

    fun dayName(at: Long, now: Long): String {
        val day = date(at); val today = date(now)
        return when (ChronoUnit.DAYS.between(today, day)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            in 2..6 -> day.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
            else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE, MMM d" else "MMM d, yyyy", Locale.getDefault()))
        }
    }

    /** "Today, 11:59 PM" */
    fun day(context: Context, at: Long, now: Long) = "${dayName(at, now)}, ${time(context, at)}"

    /** "Wed, Feb 10, 11:59 PM". Stays true however long it is on screen. */
    fun fixed(context: Context, at: Long) = "${date(at).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))}, ${time(context, at)}"

    private fun plural(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"}"

    /** Rounded to the nearest unit, so an alarm a few seconds late still reads "3 hours". */
    fun span(ms: Long): String = when {
        ms < MINUTE -> "less than a minute"
        ms < 90 * MINUTE -> plural((ms + MINUTE / 2) / MINUTE, "minute")
        ms < 36 * HOUR -> plural((ms + HOUR / 2) / HOUR, "hour")
        else -> plural((ms + DAY / 2) / DAY, "day")
    }

    fun ago(at: Long, now: Long) = if (now - at < MINUTE) "just now" else "${span(now - at)} ago"

    /** "5 min", "3 h", "2 d": for the corner of a row. */
    fun shortAgo(at: Long, now: Long): String {
        val gone = now - at
        return when {
            gone < MINUTE -> "now"
            gone < HOUR -> "${gone / MINUTE} min"
            gone < DAY -> "${gone / HOUR} h"
            gone < 7 * DAY -> "${gone / DAY} d"
            else -> date(at).format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
        }
    }

    fun updateDetail(context: Context, u: Update, now: Long) = updateDetail(u) { day(context, it, now) }

    fun updateDetail(u: Update, show: (Long) -> String): String {
        fun due(at: Long) = if (at == 0L) "no due date" else "due ${show(at)}"
        return when (u.type) {
            UpdateType.DUE_CHANGED -> "Now ${due(u.at)}" + (u.was?.let { " (was ${show(it)})" } ?: "")
            UpdateType.REMOVED -> "No longer listed. It was ${due(u.at)}."
            UpdateType.NEW_WORK -> due(u.at).replaceFirstChar { it.uppercase() }
            UpdateType.NEW_CONTENT, UpdateType.COURSE_ADDED, UpdateType.ANNOUNCEMENT, UpdateType.ANNOUNCEMENT_EDITED -> u.body
        }
    }

    fun offset(min: Int): String = when {
        min % (24 * 60) == 0 -> plural(min / (24L * 60), "day")
        min % 60 == 0 -> plural(min / 60L, "hour")
        else -> plural(min.toLong(), "minute")
    }
}

/** What an edit changed, in one line. */
fun editSummary(u: Update): String {
    val was = u.wasBody
    return if (was == null || TextDiff.same(was, u.body)) "Title changed from \"${u.wasTitle ?: u.title}\"" else TextDiff.excerpt(was, u.body)
}
