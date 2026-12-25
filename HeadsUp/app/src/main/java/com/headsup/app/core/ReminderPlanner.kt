package com.headsup.app.core

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

data class QuietHours(val on: Boolean = true, val startMin: Int = 23 * 60, val endMin: Int = 8 * 60) {
    /** The quiet period containing [at], as start to end, or null. */
    fun window(at: Long, zone: ZoneId): Pair<Long, Long>? {
        if (!on || startMin == endMin) return null
        val local = Instant.ofEpochMilli(at).atZone(zone)
        val minute = local.hour * 60 + local.minute
        val overnight = startMin > endMin
        val inside = if (overnight) minute >= startMin || minute < endMin else minute in startMin until endMin
        if (!inside) return null
        val startDate = if (overnight && minute < endMin) local.toLocalDate().minusDays(1) else local.toLocalDate()
        val endDate = if (overnight) startDate.plusDays(1) else startDate
        fun ms(date: java.time.LocalDate, min: Int) =
            date.atTime(LocalTime.of(min / 60, min % 60)).atZone(zone).toInstant().toEpochMilli()
        return ms(startDate, startMin) to ms(endDate, endMin)
    }
}

data class ReminderSettings(
    val offsetsMin: Set<Int> = setOf(3 * 24 * 60, 24 * 60, 3 * 60),
    val quiet: QuietHours = QuietHours(),
)

/** The choices offered for how long before a deadline to be reminded, in minutes. */
object ReminderTimes {
    val PRESETS = listOf(7 * 24 * 60, 3 * 24 * 60, 24 * 60, 12 * 60, 3 * 60, 60)
    const val SHORTEST = 5
    const val LONGEST = 60 * 24 * 60
    const val MOST = 12

    enum class Unit(val label: String, val minutes: Int) { MINUTES("Minutes", 1), HOURS("Hours", 60), DAYS("Days", 24 * 60) }

    /** Null when the text is not a usable time. */
    fun parse(text: String, unit: Unit): Int? =
        text.trim().toLongOrNull()?.takeIf { it in 1..LONGEST }?.let { it * unit.minutes }?.takeIf { it in SHORTEST..LONGEST }?.toInt()

    /** Presets plus the user's own, longest first. */
    fun shown(chosen: Set<Int>): List<Int> = (PRESETS + chosen).distinct().sortedDescending()
}

data class Reminder(val itemId: String, val dueAt: Long, val offsetMin: Int, val fireAt: Long) {
    val key get() = "$itemId|$dueAt|$offsetMin"
}

object ReminderPlanner {
    /** Reminders this short always sound, even in quiet hours. */
    const val ALWAYS_SOUND_MIN = 180
    private const val EVENT_OFFSET_MIN = 24 * 60

    fun forItem(item: Item, settings: ReminderSettings, zone: ZoneId): List<Reminder> {
        val due = item.dueAt ?: return emptyList()
        if (item.finished || item.removedAt != null) return emptyList()
        val offsets = if (item.kind == Kind.EVENT) setOf(EVENT_OFFSET_MIN) else settings.offsetsMin
        return offsets.mapNotNull { offset ->
            val raw = due - offset * MINUTE
            if (raw < item.dueSetAt) return@mapNotNull null
            Reminder(item.id, due, offset, moveOutOfQuiet(raw, offset, due, item.dueSetAt, settings.quiet, zone))
        }.sortedBy { it.fireAt }
    }

    private fun moveOutOfQuiet(raw: Long, offset: Int, due: Long, basis: Long, quiet: QuietHours, zone: ZoneId): Long {
        if (offset <= ALWAYS_SOUND_MIN) return raw
        val (start, end) = quiet.window(raw, zone) ?: return raw
        val before = start - MINUTE
        return when {
            before >= basis -> before
            end < due -> end
            else -> raw
        }
    }

    /** Reminders that newly added times would have sounded already. They must not all go off at once. */
    fun alreadyPast(planned: List<Reminder>, oldOffsets: Set<Int>, now: Long): List<Reminder> =
        planned.filter { it.offsetMin !in oldOffsets && it.fireAt <= now }

    /** [held] is true when something is waiting for quiet hours to end. */
    data class Ripe(val fire: List<Reminder>, val markFired: List<Reminder>, val held: Boolean = false)

    /** Reminders that should sound now. Only the latest missed one per item sounds; earlier ones are dropped. */
    fun ripe(planned: List<Reminder>, fired: Set<String>, now: Long, quietEnd: Long? = null): Ripe {
        // A long reminder that is running late can wait for morning, as long as morning is before the deadline.
        val (held, waiting) = planned.filter { it.fireAt <= now && it.key !in fired }
            .partition { quietEnd != null && it.offsetMin > ALWAYS_SOUND_MIN && it.dueAt > quietEnd }
        val fire = waiting.groupBy { it.itemId }.values
            .map { list -> list.minBy { it.offsetMin } }
            .filter { it.dueAt > now }
        return Ripe(fire, waiting, held.isNotEmpty())
    }

    fun next(planned: List<Reminder>, fired: Set<String>, now: Long): Long? =
        planned.filter { it.fireAt > now && it.key !in fired }.minOfOrNull { it.fireAt }
}
