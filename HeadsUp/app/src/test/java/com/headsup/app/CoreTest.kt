package com.headsup.app

import com.headsup.app.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val NY = ZoneId.of("America/New_York")
private fun at(s: String, zone: ZoneId = NY) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
private fun item(
    id: String = "a", due: Long? = null, set: Long = 0, source: SourceId = SourceId.UB_LEARNS, title: String = "HW 1",
    course: String = "CSE 250", kind: Kind = Kind.ASSIGNMENT, scope: String = "1:dropbox", contents: String = "",
) = Item(id, source, scope, course, title, kind, due, null, firstSeenAt = set, dueSetAt = set, contentIds = contents)

class ReminderPlannerTest {
    private val s = ReminderSettings()
    private fun plan(i: Item, st: ReminderSettings = s, z: ZoneId = NY) = ReminderPlanner.forItem(i, st, z)

    @Test fun `plans three reminders`() {
        val due = at("2027-02-10T17:00")
        assertEquals(listOf(due - 3 * DAY, due - DAY, due - 3 * HOUR), plan(item(due = due)).map { it.fireAt })
    }

    @Test fun `long reminders move before quiet hours, short one stays`() {
        val due = at("2027-02-10T23:59")
        assertEquals(
            listOf(at("2027-02-07T22:59"), at("2027-02-09T22:59"), at("2027-02-10T20:59")),
            plan(item(due = due)).map { it.fireAt },
        )
    }

    @Test fun `early morning uses previous evening`() {
        val r = plan(item(due = at("2027-02-10T06:00")))
        assertEquals(at("2027-02-08T22:59"), r[1].fireAt)
        assertEquals(at("2027-02-10T03:00"), r[2].fireAt)
    }

    @Test fun `added during quiet hours waits until morning`() {
        val r = plan(item(due = at("2027-02-10T23:45"), set = at("2027-02-09T23:30")))
        assertEquals(at("2027-02-10T08:00"), r.first().fireAt)
    }

    @Test fun `reminders already past when added are skipped`() {
        val due = at("2027-02-10T17:00")
        assertEquals(listOf(180), plan(item(due = due, set = due - 5 * HOUR)).map { it.offsetMin })
        assertTrue(plan(item(due = due, set = due - HOUR)).isEmpty())
    }

    @Test fun `finished removed and undated items have none`() {
        val i = item(due = at("2027-02-10T17:00"))
        assertTrue(plan(i.copy(doneAt = 1)).isEmpty())
        assertTrue(plan(i.copy(submitted = true)).isEmpty())
        assertTrue(plan(i.copy(removedAt = 1)).isEmpty())
        assertTrue(plan(i.copy(dueAt = null)).isEmpty())
    }

    @Test fun `events get one reminder`() =
        assertEquals(listOf(1440), plan(item(due = at("2027-02-10T17:00"), kind = Kind.EVENT)).map { it.offsetMin })

    @Test fun `quiet hours survive clock changes and daytime windows`() {
        // Clocks jump forward at 02:00 on 14 March 2027.
        val w = QuietHours().window(at("2027-03-14T05:00"), NY)!!
        assertEquals(at("2027-03-13T23:00") to at("2027-03-14T08:00"), w)
        val day = QuietHours(true, 13 * 60, 15 * 60)
        assertNotNull(day.window(at("2027-02-10T13:00"), NY)); assertNull(day.window(at("2027-02-10T15:00"), NY))
        assertNull(QuietHours(true, 60, 60).window(at("2027-02-10T01:00"), NY))
        assertNull(QuietHours(false).window(at("2027-02-10T01:00"), NY))
    }

    @Test fun `only latest missed reminder sounds`() {
        val due = at("2027-02-10T17:00"); val p = plan(item(due = due))
        val r = ReminderPlanner.ripe(p, emptySet(), due - 2 * HOUR)
        assertEquals(listOf(180), r.fire.map { it.offsetMin }); assertEquals(3, r.markFired.size)
        assertTrue(ReminderPlanner.ripe(p, r.markFired.map { it.key }.toSet(), due - HOUR).fire.isEmpty())
        assertTrue(ReminderPlanner.ripe(p, emptySet(), due).fire.isEmpty())
        assertEquals(due - DAY, ReminderPlanner.next(p, emptySet(), due - 2 * DAY))
        assertNull(ReminderPlanner.next(p, emptySet(), due))
    }

    @Test fun `late long reminders wait for morning unless that is too late`() {
        val due = at("2027-02-10T23:59"); val p = plan(item(due = due)); val now = at("2027-02-09T23:30"); val end = at("2027-02-10T08:00")
        val r = ReminderPlanner.ripe(p, emptySet(), now, end); assertTrue(r.fire.isEmpty() && r.markFired.isEmpty() && r.held)
        assertEquals(1440, ReminderPlanner.ripe(p, emptySet(), end, null).fire.single().offsetMin)
        val early = plan(item(due = at("2027-02-10T07:00"))); assertEquals(1, ReminderPlanner.ripe(early, emptySet(), now, end).fire.size)
    }
}

class IcsParserTest {
    private val now = at("2027-02-01T12:00")
    private fun ev(uid: String, sum: String, start: String = "DTSTART:20270210T045900Z", more: String = "") =
        "BEGIN:VEVENT\r\nUID:$uid\r\nSUMMARY:$sum\r\nLOCATION:CSE 250\\, A\r\n$start\r\n$more" + "END:VEVENT\r\n"
    private fun cal(vararg e: String) = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\n${e.joinToString("")}END:VCALENDAR\r\n"
    private fun parse(vararg e: String) = IcsParser.parse(cal(*e), now, NY)

    @Test fun `reads a deadline`() {
        val f = parse(ev("1", "HW 1\\; part\r\n  two - Due", more = "DESCRIPTION:x\\n\\nView event - https://ublearns.buffalo.edu/d2l/x?ou=1\r\n")).single()
        assertEquals("HW 1; part two", f.title); assertEquals("CSE 250, A", f.course)
        assertEquals(at("2027-02-09T23:59"), f.dueAt); assertEquals(Kind.DEADLINE, f.kind)
        assertEquals("https://ublearns.buffalo.edu/d2l/x?ou=1", f.url)
    }

    @Test fun `availability is ignored unless it is the only date`() {
        val r = parse(ev("1", "HW - Available"), ev("2", "HW - Due"), ev("3", "HW - Availability Ends"), ev("4", "Lab - Availability Ends"))
        assertEquals(listOf("cal:2", "cal:4"), r.map { it.id })
    }

    @Test fun `class meetings are ignored but numbered exams kept`() {
        val r = parse(ev("1", "Lecture"), ev("2", "Lecture"), ev("3", "Lecture"), ev("4", "Exam 1"), ev("5", "Exam 2"), ev("6", "Exam 3"))
        assertEquals(listOf("Exam 1", "Exam 2", "Exam 3"), r.map { it.title })
    }

    @Test fun `date forms`() {
        assertEquals(at("2027-02-10T23:59"), parse(ev("1", "A", "DTSTART;VALUE=DATE:20270210")).single().dueAt)
        assertEquals(at("2027-02-10T12:00"), parse(ev("1", "A", "DTSTART;TZID=America/Chicago:20270210T110000")).single().dueAt)
        assertEquals(at("2027-02-10T11:00"), parse(ev("1", "A", "DTSTART;TZID=\"Odd: zone\":20270210T110000")).single().dueAt)
    }

    @Test fun `bad entries are skipped and bad files rejected`() {
        assertTrue(parse(ev("1", "A", "DTSTART:garbage"), ev("2", "B", "X:1"), ev("3", "C", more = "STATUS:CANCELLED\r\n")).isEmpty())
        assertEquals("Untitled", parse(ev("1", "")).single().title)
        for (bad in listOf("", "<html>Sign in</html>", "BEGIN:VCALENDAR\r\nBEGIN:VEVENT")) {
            assertThrows(IcsFormatException::class.java) { IcsParser.parse(bad, now, NY) }
        }
        assertTrue(parse().isEmpty())
    }

    @Test fun `alarm blocks do not overwrite the event`() {
        val f = parse(ev("1", "A - Due", more = "BEGIN:VALARM\r\nSUMMARY:no\r\nEND:VALARM\r\nSEQUENCE:1\r\n")).single()
        assertEquals("A", f.title)
    }

    @Test fun `old events are dropped`() = assertTrue(parse(ev("1", "A - Due", "DTSTART:20260110T045900Z")).isEmpty())

    @Test fun `link check`() {
        val h = "ublearns.buffalo.edu"; val good = "https://$h/d2l/le/calendar/feed/user/feed.ics?token=abc"
        assertEquals(good, CalendarLink.clean(" $good\n", h)); assertEquals(good, CalendarLink.clean(good.replace("https", "webcal"), h))
        for (bad in listOf("", "hello", good.replace("https", "http"), good.replace(h, "evil.com"), good.replace(h, "$h.evil.com"),
            good.replace(h, "$h@evil.com"), "https://$h/d2l/home", good.substringBefore("?"))) assertNull(bad, CalendarLink.clean(bad, h))
    }
}

class ChangeDetectorTest {
    private val now = at("2027-02-01T12:00"); private val due = now + 5 * DAY
    private fun f(id: String = "a", d: Long? = due, sub: Boolean? = null, scope: String = "1:dropbox", title: String = "HW 1",
        kind: Kind = Kind.ASSIGNMENT, contents: List<String> = emptyList()) = Fetched(id, scope, "CSE 250", title, kind, d, null, sub, contents)
    private fun run(stored: List<Item>, items: List<Fetched>, scopes: Set<String> = setOf("1:dropbox"), known: Set<String> = scopes,
        first: Boolean = false, courses: Set<String>? = setOf("1"), news: List<Announcement> = emptyList()) =
        ChangeDetector.diff(SourceId.UB_LEARNS, stored, known, first, SourceResult.Ok(items, news, scopes, courses), now)

    @Test fun `first run is silent`() {
        val d = run(emptyList(), listOf(f()), first = true, known = emptySet())
        assertEquals(1, d.upserts.size); assertTrue(d.updates.isEmpty())
    }
    @Test fun `new item alerts once`() {
        val d = run(emptyList(), listOf(f(), f())); assertEquals(listOf(UpdateType.NEW_WORK), d.updates.map { it.type })
        val again = run(d.upserts, listOf(f())); assertTrue(again.upserts.isEmpty() && again.updates.isEmpty())
    }
    @Test fun `new but finished or past items are silent`() =
        assertTrue(run(emptyList(), listOf(f("a", sub = true), f("b", d = now - 1))).updates.isEmpty())
    @Test fun `same title different dates both alert`() =
        assertEquals(2, run(emptyList(), listOf(f("a"), f("b", d = due + DAY))).updates.map { it.dedupeKey }.toSet().size)
    @Test fun `moved deadline resets reminders`() {
        val d = run(listOf(item(due = due)), listOf(f(d = due + DAY)))
        assertEquals(UpdateType.DUE_CHANGED, d.updates.single().type); assertEquals(now, d.upserts.single().dueSetAt)
        val none = run(listOf(item(due = due)), listOf(f(d = null))); assertEquals(UpdateType.DUE_CHANGED, none.updates.single().type)
    }
    @Test fun `same change from two sources shares a key but a later repeat does not`() {
        fun keys(src: SourceId, at: Long, items: List<Fetched>) = ChangeDetector.diff(src, listOf(item(due = due).copy(missing = 1, source = src)), setOf("1:dropbox"), false,
            SourceResult.Ok(items, okScopes = setOf("1:dropbox")), at).updates.map { it.dedupeKey }
        for (items in listOf(emptyList(), listOf(f(d = due + DAY)))) {
            assertEquals(keys(SourceId.UB_LEARNS, now, items), keys(SourceId.CALENDAR, now + 5, items))
            assertNotEquals(keys(SourceId.UB_LEARNS, now, items), keys(SourceId.UB_LEARNS, now + DAY, items))
        }
    }
    @Test fun `moved deadline on finished work is quiet`() =
        assertTrue(run(listOf(item(due = due).copy(doneAt = 1)), listOf(f(d = due + DAY))).updates.isEmpty())
    @Test fun `unknown submission keeps the last answer`() {
        assertTrue(run(listOf(item(due = due).copy(submitted = true)), listOf(f(sub = null))).upserts.isEmpty())
        assertFalse(run(listOf(item(due = due).copy(submitted = true)), listOf(f(sub = false))).upserts.single().submitted)
    }
    @Test fun `removal needs two good checks`() {
        val a = run(listOf(item(due = due)), emptyList()); assertNull(a.upserts.single().removedAt); assertTrue(a.updates.isEmpty())
        val b = run(a.upserts, emptyList()); assertNotNull(b.upserts.single().removedAt); assertEquals(UpdateType.REMOVED, b.updates.single().type)
        val back = run(b.upserts, listOf(f())); assertNull(back.upserts.single().removedAt)
        assertEquals(0, run(a.upserts, listOf(f())).upserts.single().missing)
    }
    @Test fun `refused scope is not removal but a dropped course is`() {
        assertTrue(run(listOf(item(due = due)), emptyList(), scopes = setOf("1:news")).upserts.isEmpty())
        assertEquals(1, run(listOf(item(due = due)), emptyList(), scopes = emptySet(), courses = setOf("2")).upserts.single().missing)
        assertTrue(run(listOf(item(due = due)), emptyList(), scopes = emptySet(), courses = null).upserts.isEmpty())
    }
    @Test fun `new course gives one summary`() {
        val d = run(emptyList(), listOf(f("a"), f("b", title = "HW 2")), known = emptySet())
        assertEquals(listOf(UpdateType.COURSE_ADDED), d.updates.map { it.type }); assertTrue("2 upcoming" in d.updates[0].body)
    }
    @Test fun `announcements`() {
        val n = Announcement("9", "1:news", "CSE 250", "Hi", "b", null, now)
        val s = setOf("1:news")
        assertFalse(run(emptyList(), emptyList(), s, news = listOf(n)).updates.single().notified)
        assertTrue(run(emptyList(), emptyList(), s, first = true, news = listOf(n)).updates.single().run { notified && read })
        assertTrue(run(emptyList(), emptyList(), s, known = emptySet(), news = listOf(n)).updates.single().notified)
    }
    @Test fun `top hat content`() {
        val s = setOf("7:tree")
        fun t(vararg c: String, sub: Boolean = false, id: String = "x") = f(id, null, sub, "7:tree", "Ch 5", Kind.TOP_HAT, c.toList())
        val base = run(emptyList(), listOf(t("1", "2")), s, first = true, known = emptySet()).upserts
        assertTrue(base.single().finished)
        val more = run(base, listOf(t("1", "2", "3")), s)
        assertFalse(more.upserts.single().finished); assertEquals(UpdateType.NEW_CONTENT, more.updates.single().type)
        assertTrue(run(more.upserts, listOf(t("1", "2", "3", sub = true)), s).upserts.single().finished)
        assertEquals(UpdateType.NEW_CONTENT, run(base, listOf(t("1", "2"), t("9", id = "y")), s).updates.single().type)
        assertTrue(run(base, listOf(t("1")), s).updates.isEmpty())
    }
}

class UpcomingTest {
    private val now = at("2027-02-01T12:00")
    private fun l(id: String, due: Long?, title: String = "HW 1") = item(id, due, title = title)
    private fun c(id: String, due: Long?, title: String = "HW-1") = item(id, due, source = SourceId.CALENDAR, title = title, kind = Kind.DEADLINE)

    @Test fun `duplicates merge and share done`() {
        val m = Upcoming.merge(listOf(l("a", now + DAY), c("b", now + DAY).copy(doneAt = 5)), emptyMap()).single()
        assertEquals(listOf("a", "b"), m.memberIds); assertTrue(m.item.finished)
    }
    @Test fun `repeated titles pair by date`() {
        val m = Upcoming.merge(listOf(l("a", now + DAY), l("b", now + 2 * DAY), c("d", now + 2 * DAY), c("e", now + DAY)), emptyMap())
        assertEquals(setOf(listOf("a", "e"), listOf("b", "d")), m.map { it.memberIds }.toSet())
    }
    @Test fun `fresher source decides date`() {
        val items = listOf(l("a", now + DAY), c("b", now + 3 * DAY))
        assertEquals(now + DAY, Upcoming.merge(items, mapOf(SourceId.UB_LEARNS to now, SourceId.CALENDAR to now)).single().item.dueAt)
        assertEquals(now + 3 * DAY, Upcoming.merge(items, mapOf(SourceId.UB_LEARNS to now - DAY, SourceId.CALENDAR to now)).single().item.dueAt)
    }
    @Test fun `removed and other courses`() {
        assertEquals(1, Upcoming.merge(listOf(l("a", now).copy(removedAt = 1), c("b", now)), emptyMap()).size)
        assertEquals(2, Upcoming.merge(listOf(l("a", now), c("b", now).copy(course = "MGO 330")), emptyMap()).size)
    }
    @Test fun `symbol-only titles do not all merge`() =
        assertEquals(2, Upcoming.merge(listOf(l("a", now, "!!!"), c("b", now, "???")), emptyMap()).size)
    @Test fun sections() {
        val items = listOf(l("over", now - HOUR), l("old", now - 8 * DAY), l("today", at("2027-02-01T23:59")), l("week", at("2027-02-08T23:59")),
            l("later", at("2027-02-09T00:01")), l("none", null), l("done", now + DAY).copy(doneAt = now),
            l("ev", now - HOUR).copy(kind = Kind.EVENT)).map { Merged(it, listOf(it.id)) }
        val s = Upcoming.sections(items, now, NY).mapValues { e -> e.value.map { it.item.id } }
        assertEquals(mapOf(Section.OVERDUE to listOf("over"), Section.TODAY to listOf("today"), Section.WEEK to listOf("week"),
            Section.LATER to listOf("later"), Section.NO_DATE to listOf("none"), Section.DONE to listOf("done")), s)
    }
    @Test fun `short names`() {
        assertEquals("CSE 250", shortCourse("CSE 250LR A: Data Structures (12345 Fall 26) - Combined"))
        assertEquals("Orientation", shortCourse("Orientation "))
    }
}
