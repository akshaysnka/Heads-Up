package com.headsup.app.core

import java.time.Instant
import java.time.ZoneId

/** One row on screen. [memberIds] are the stored items it stands for. */
data class Merged(val item: Item, val memberIds: List<String>)

enum class Section(val label: String) {
    OVERDUE("Overdue"), TODAY("Today"), WEEK("Next 7 days"), LATER("Later"), NO_DATE("No due date"), DONE("Done"),
}

object Upcoming {
    const val OVERDUE_FOR = 7 * DAY
    private const val FRESHER_BY = 3 * HOUR

    /** Joins the calendar's and UB Learns' copies of the same work. */
    fun merge(items: List<Item>, lastSuccess: Map<SourceId, Long>): List<Merged> {
        val live = items.filter { it.removedAt == null }
        val (shared, alone) = live.partition { it.source == SourceId.CALENDAR || it.source == SourceId.UB_LEARNS }
        val out = alone.map { Merged(it, listOf(it.id)) }.toMutableList()
        for (group in shared.groupBy(::mergeKey).values) {
            val learns = group.filter { it.source == SourceId.UB_LEARNS }.toMutableList()
            val calendar = group.filter { it.source == SourceId.CALENDAR }.toMutableList()
            // Pair equal due times first, then whatever is left, in date order.
            val pairs = ArrayList<Pair<Item, Item>>()
            for (l in learns.toList()) {
                val c = calendar.firstOrNull { sameMinute(it.dueAt, l.dueAt) } ?: continue
                pairs += l to c; learns -= l; calendar -= c
            }
            val rest = minOf(learns.size, calendar.size)
            val byDate = compareBy<Item> { it.dueAt ?: Long.MAX_VALUE }
            pairs += learns.sortedWith(byDate).take(rest).zip(calendar.sortedWith(byDate).take(rest))
            val paired = pairs.flatMap { listOf(it.first.id, it.second.id) }.toSet()

            for ((l, c) in pairs) {
                val calendarFresher =
                    (lastSuccess[SourceId.CALENDAR] ?: 0) > (lastSuccess[SourceId.UB_LEARNS] ?: 0) + FRESHER_BY
                val timing = if (calendarFresher && c.dueAt != null) c else l
                out += Merged(
                    l.copy(dueAt = timing.dueAt, dueSetAt = timing.dueSetAt, doneAt = l.doneAt ?: c.doneAt),
                    listOf(l.id, c.id),
                )
            }
            group.filter { it.id !in paired }.mapTo(out) { Merged(it, listOf(it.id)) }
        }
        return out
    }

    fun sections(merged: List<Merged>, now: Long, zone: ZoneId): Map<Section, List<Merged>> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val out = java.util.EnumMap<Section, MutableList<Merged>>(Section::class.java)
        for (m in merged) {
            val due = m.item.dueAt
            val section = when {
                m.item.finished -> {
                    val recent = maxOf(due ?: 0, m.item.doneAt ?: 0) >= now - OVERDUE_FOR
                    if (!recent || m.item.kind == Kind.TOP_HAT && m.item.doneAt == m.item.firstSeenAt) null else Section.DONE
                }
                due == null -> Section.NO_DATE
                due <= now -> if (due < now - OVERDUE_FOR || m.item.kind == Kind.EVENT) null else Section.OVERDUE
                else -> {
                    val date = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
                    when {
                        date == today -> Section.TODAY
                        date <= today.plusDays(7) -> Section.WEEK
                        else -> Section.LATER
                    }
                }
            } ?: continue
            out.getOrPut(section) { ArrayList() } += m
        }
        out.values.forEach { list -> list.sortWith(compareBy({ it.item.dueAt ?: Long.MAX_VALUE }, { it.item.title.lowercase() })) }
        out[Section.DONE]?.reverse()
        return out
    }

    private fun sameMinute(a: Long?, b: Long?) = a?.div(MINUTE) == b?.div(MINUTE)
}

/** "CSE 250LR A: Data Structures (12345 Fall 26)" becomes "CSE 250". */
fun shortCourse(name: String): String =
    Regex("""\b([A-Z]{2,4}) ?(\d{3})""").find(name)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        ?: name.trim()
