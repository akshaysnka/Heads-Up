package com.headsup.app

import androidx.compose.ui.graphics.Color
import com.headsup.app.core.*
import com.headsup.app.core.TextDiff.Change.*
import com.headsup.app.ui.editSummary
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

private const val NOW = 1_801_000_000_000L

class EditedAnnouncementTest {
    private fun news(body: String = "Exam in room 101", title: String = "Exam", edited: Long? = NOW, id: String = "ub:1") =
        Announcement(id, "1:news", "CSE 250", title, body, "https://x/1", NOW - 5 * DAY, edited)
    private fun stored(body: String = "Exam in room 101", title: String = "Exam", notified: Boolean = true, read: Boolean = true) = Update(
        7, "news|ub:1", UpdateType.ANNOUNCEMENT, title, body, "CSE 250", null, NOW - 5 * DAY, null, NOW - 5 * DAY, notified, read,
    )
    private fun run(old: Update?, vararg new: Announcement, first: Boolean = false, scopes: Set<String> = setOf("1:news"), now: Long = NOW) = ChangeDetector.diff(
        SourceId.UB_LEARNS, emptyList(), scopes, first, SourceResult.Ok(emptyList(), new.toList(), setOf("1:news"), setOf("1")), now,
        listOfNotNull(old).associateBy { it.dedupeKey },
    )

    @Test fun `an edit alerts and remembers the old wording`() {
        val d = run(stored(), news("Exam in room 205")); val u = d.edited.single()
        assertTrue(d.updates.isEmpty())
        assertEquals(UpdateType.ANNOUNCEMENT_EDITED, u.type); assertEquals(7, u.id)
        assertEquals("Exam in room 205" to "Exam in room 101", u.body to u.wasBody)
        assertFalse(u.notified); assertFalse(u.read); assertEquals(NOW, u.foundAt)
    }

    @Test fun `unchanged wording never alerts`() {
        assertTrue(run(stored(), news()).edited.isEmpty())
        assertTrue(run(stored(), news(" Exam  in\nroom 101 ")).edited.isEmpty())
    }

    @Test fun `new announcements are still new`() {
        val d = run(null, news()); assertEquals(UpdateType.ANNOUNCEMENT, d.updates.single().type); assertTrue(d.edited.isEmpty())
    }

    @Test fun `quiet cases update the text without an alert`() {
        fun quiet(u: Update) { assertEquals("new", u.body); assertEquals(UpdateType.ANNOUNCEMENT, u.type) }
        quiet(run(stored(), news("new"), first = true).edited.single())
        quiet(run(stored(), news("new"), scopes = emptySet()).edited.single())
        quiet(run(stored(), news("new", edited = NOW - 8 * DAY)).edited.single())
        val waiting = run(stored(notified = false, read = false), news("new")).edited.single(); quiet(waiting); assertFalse(waiting.notified)
    }

    @Test fun `no edit date still alerts`() = assertEquals(UpdateType.ANNOUNCEMENT_EDITED, run(stored(), news("new", edited = null)).edited.single().type)

    @Test fun `two unread edits compare with what was last read`() {
        val one = run(stored(), news("Room 205")).edited.single().copy(notified = true)
        val two = run(one, news("Room 300")).edited.single()
        assertEquals("Exam in room 101", two.wasBody)
        assertEquals("Room 205", run(one.copy(read = true), news("Room 300")).edited.single().wasBody)
        // Edited, then put back before being read: show the step that was alerted.
        assertEquals("Room 205", run(one, news()).edited.single().wasBody)
    }

    @Test fun `an edit undone before its alert is forgotten`() {
        val held = run(stored(), news("Room 205")).edited.single(); val u = run(held, news()).edited.single()
        assertEquals(UpdateType.ANNOUNCEMENT, u.type); assertTrue(u.notified); assertNull(u.wasBody)
        // Still held and edited further: one alert, against the original wording.
        val more = run(held, news("Room 300")).edited.single(); assertFalse(more.notified); assertEquals("Exam in room 101" to "Room 300", more.wasBody to more.body)
    }

    @Test fun `title only edits are described`() {
        val u = run(stored(), news(title = "Exam moved")).edited.single()
        assertEquals("Title changed from \"Exam\"", editSummary(u))
    }

    @Test fun `a new kind of work in a known course is not a new course`() {
        val f = Fetched("ub:d:1:5", "1:discussions", "CSE 250", "Week 1 post", Kind.DISCUSSION, NOW + DAY, null)
        fun title(known: Set<String>) = ChangeDetector.diff(
            SourceId.UB_LEARNS, emptyList(), known, false, SourceResult.Ok(listOf(f), okScopes = setOf("1:discussions"), knownCourses = setOf("1")), NOW,
        ).updates.single().title
        assertEquals("More deadlines in CSE 250", title(setOf("1:news"))); assertEquals("Now tracking CSE 250", title(setOf("11:news")))
    }
}

class TextDiffTest {
    private fun d(a: String, b: String) = TextDiff.compare(a, b).map { it.change to it.text.trim() }

    @Test fun `finds changed words`() = assertEquals(
        listOf(SAME to "The exam is in", REMOVED to "101", ADDED to "205", SAME to "at noon"), d("The exam is in 101 at noon", "The exam is in 205 at noon"),
    )

    @Test fun `words never run together`() = assertEquals("Starts Monday. Tuesday in 205.", TextDiff.compare("Starts Monday.", "Starts Tuesday in 205.").joinToString("") { it.text })

    @Test fun `start end and empty`() {
        assertEquals(listOf(SAME to "a b", ADDED to "c"), d("a b", "a b c")); assertEquals(listOf(REMOVED to "x", SAME to "a"), d("x a", "a"))
        assertEquals(listOf(ADDED to "a"), d("", "a")); assertEquals(listOf(REMOVED to "a"), d("a", "")); assertTrue(d("", "").isEmpty())
        assertEquals(listOf(SAME to "a a a", ADDED to "a"), d("a a a", "a a a a"))
    }

    @Test fun `rebuilds both versions exactly`() {
        val words = listOf("exam", "room", "101", "205", "Monday", "\n\n", "is", "moved")
        val r = java.util.Random(1)
        repeat(500) {
            fun text() = List(r.nextInt(25)) { words[r.nextInt(words.size)] }.joinToString(" ").trim()
            val a = text(); val b = text(); val p = TextDiff.compare(a, b)
            fun words(skip: TextDiff.Change) = p.filter { it.change != skip }.joinToString("") { it.text + " " }.split(Regex("\\s+")).filter { it.isNotEmpty() }
            assertEquals(b.split(Regex("\\s+")).filter { it.isNotEmpty() }, words(REMOVED)); assertEquals(a.split(Regex("\\s+")).filter { it.isNotEmpty() }, words(ADDED))
        }
    }

    @Test fun `very long texts stay fast`() {
        val a = (1..20_000).joinToString(" ") { "a$it" }; val b = (1..20_000).joinToString(" ") { "b$it" }
        val t = System.nanoTime(); assertEquals(2, TextDiff.compare(a, b).size); assertTrue((System.nanoTime() - t) / 1_000_000 < 2_000)
    }

    @Test fun `excerpt starts near the change`() {
        assertEquals("…three four five six seven 205 at noon", TextDiff.excerpt("one two three four five six seven 101 at noon", "one two three four five six seven 205 at noon"))
        assertEquals("Removed: at noon", TextDiff.excerpt("Exam at noon", "Exam")); assertEquals("205 now", TextDiff.excerpt("", "205 now"))
    }
}

class CustomReminderTest {
    private val minutes = ReminderTimes.Unit.MINUTES; private val hours = ReminderTimes.Unit.HOURS; private val days = ReminderTimes.Unit.DAYS

    @Test fun `reads sensible times only`() {
        assertEquals(30, ReminderTimes.parse("30", minutes)); assertEquals(120, ReminderTimes.parse(" 2 ", hours)); assertEquals(60 * 1440, ReminderTimes.parse("60", days))
        for (bad in listOf("", "0", "-5", "4", "1.5", "abc", "99999999999999999999", "86401")) assertNull(bad, ReminderTimes.parse(bad, minutes))
        assertNull(ReminderTimes.parse("61", days)); assertNull(ReminderTimes.parse("9223372036854775807", days))
    }

    @Test fun `own times are listed with the presets`() =
        assertEquals(listOf(10080, 4320, 2880, 1440, 720, 180, 60, 45), ReminderTimes.shown(setOf(45, 2880, 60)))

    @Test fun `adding a time that has passed does not set everything off`() {
        val due = NOW + 2 * DAY; val zone = ZoneId.of("America/New_York")
        val i = Item("a", SourceId.UB_LEARNS, "1:dropbox", "C", "HW", Kind.ASSIGNMENT, due, null, firstSeenAt = 0, dueSetAt = 0)
        val old = setOf(1440); val new = ReminderSettings(setOf(1440, 7 * 1440, 45), QuietHours(false))
        val plan = ReminderPlanner.forItem(i, new, zone); val past = ReminderPlanner.alreadyPast(plan, old, NOW)
        assertEquals(listOf(7 * 1440), past.map { it.offsetMin })
        val fired = past.map { it.key }.toSet()
        assertTrue(ReminderPlanner.ripe(plan, fired, NOW).fire.isEmpty()); assertEquals(listOf(45), ReminderPlanner.ripe(plan, fired + plan.first { it.offsetMin == 1440 }.key, due - 45 * MINUTE).fire.map { it.offsetMin })
    }
}

class FeedTest {
    private val zone = ZoneId.of("America/New_York")
    private fun u(id: Long, course: String, ago: Long, type: UpdateType = UpdateType.ANNOUNCEMENT) =
        Update(id, "k$id", type, "t", "", course, null, if (type == UpdateType.ANNOUNCEMENT) NOW - ago else 0, null, NOW - ago, true, true)

    @Test fun `by course groups every source and sorts inside`() {
        val g = Feed.byCourse(listOf(u(1, "STA 301LEC: Probability", 5), u(2, "", 1), u(3, "CSE 250LR A: Data", 9), u(4, "CSE 250 on Top Hat", 2, UpdateType.NEW_CONTENT)))
        assertEquals(listOf("CSE 250", "STA 301", "Other"), g.map { it.label }); assertEquals(listOf(4L, 3L), g[0].updates.map { it.id })
    }

    @Test fun `a course named Other does not clash`() = assertEquals(1, Feed.byCourse(listOf(u(1, "Other", 1), u(2, " ", 2))).size)

    @Test fun `found together`() {
        fun e(id: Long, at: Long, type: UpdateType) = u(id, "C", 0, type).copy(at = at)
        val edits = Feed.byAge(listOf(e(1, NOW - DAY, UpdateType.ANNOUNCEMENT_EDITED), e(2, NOW - HOUR, UpdateType.ANNOUNCEMENT_EDITED)), NOW, zone).single().updates
        assertEquals(listOf(2L, 1L), edits.map { it.id })
        assertEquals(listOf(4L, 3L), Feed.byCourse(listOf(e(3, NOW + 9 * DAY, UpdateType.NEW_WORK), e(4, NOW + DAY, UpdateType.NEW_WORK))).single().updates.map { it.id })
    }

    @Test fun `by age keeps every update once and in order`() {
        val list = (0..40L).map { u(it, "C", it * 9 * HOUR) }.shuffled(java.util.Random(2)); val g = Feed.byAge(list, NOW, zone)
        assertEquals(listOf("Today", "Yesterday", "Last 7 days", "Older"), g.map { it.label }); assertEquals((0..40L).toList(), g.flatMap { it.updates }.map { it.id })
        assertEquals("Today", Feed.byAge(listOf(u(1, "C", -5 * DAY)), NOW, zone).single().label)
    }
}

class ColorTest {
    private fun part(x: Float) = if (x <= 0.04045f) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    private fun light(c: Color) = 0.2126 * part(c.red) + 0.7152 * part(c.green) + 0.0722 * part(c.blue)
    private fun ratio(a: Color, b: Color): Double {
        val (x, y) = listOf(light(a), light(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    @Test fun `text is readable in both themes`() {
        for (c in listOf(com.headsup.app.ui.LightColors, com.headsup.app.ui.DarkColors)) {
            for ((ink, paper) in listOf(
                c.onSurface to c.surfaceContainer, c.onSurfaceVariant to c.surfaceContainer, c.onSurfaceVariant to c.surfaceContainerHighest, c.primary to c.surface, c.primary to c.surfaceContainer,
                c.error to c.surface, c.error to c.surfaceContainer, c.onPrimary to c.primary, c.onPrimaryContainer to c.primaryContainer, c.onSecondaryContainer to c.secondaryContainer,
                c.onTertiaryContainer to c.tertiaryContainer, c.onErrorContainer to c.errorContainer, c.inverseOnSurface to c.inverseSurface, c.inversePrimary to c.inverseSurface,
            )) assertTrue("$ink on $paper is ${ratio(ink, paper)}", ratio(ink, paper) >= 4.5)
        }
    }
}
