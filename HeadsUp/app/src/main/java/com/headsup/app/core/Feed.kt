package com.headsup.app.core

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class FeedGroup(val label: String, val updates: List<Update>)

/** The two ways to lay out the Updates list. */
object Feed {
    /** Announcements show when they were posted, everything else when it was noticed. */
    fun shownAt(u: Update) = if (u.type == UpdateType.ANNOUNCEMENT) u.at else u.foundAt

    /** Edits found in the same check run newest post first. Work found together runs nearest deadline first. */
    private val newest = compareByDescending(::shownAt).thenByDescending { if (it.type == UpdateType.ANNOUNCEMENT_EDITED) it.at else -it.at }

    /** Courses in order, newest first inside each. Every source's name for a course lands in one group. */
    fun byCourse(updates: List<Update>): List<FeedGroup> = updates
        .groupBy { shortCourse(it.course) }
        .map { (course, list) -> FeedGroup(course.ifBlank { OTHER }, list.sortedWith(newest)) }
        .sortedWith(compareBy({ it.label == OTHER }, { it.label.lowercase() }))

    fun byAge(updates: List<Update>, now: Long, zone: ZoneId): List<FeedGroup> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return updates.sortedWith(newest).groupBy {
            when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(shownAt(it)).atZone(zone).toLocalDate(), today)) {
                in Long.MIN_VALUE..0L -> "Today"
                1L -> "Yesterday"
                in 2L..6L -> "Last 7 days"
                else -> "Older"
            }
        }.map { (label, list) -> FeedGroup(label, list) }
    }

    private const val OTHER = "Other"
}
