package com.headsup.app

import com.headsup.app.core.*
import com.headsup.app.data.Secrets
import com.headsup.app.source.*
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

private const val NOW = 1_801_000_000_000L // January 2027

private class MemorySecrets(vararg start: Pair<String, String>) : Secrets {
    val map = mutableMapOf(*start)
    override fun get(name: String) = map[name]
    override fun set(name: String, value: String?) { if (value == null) map.remove(name) else map[name] = value }
}

class SourcesTest {
    private val server = MockWebServer()
    private val pages = HashMap<String, MockResponse>()
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    private val secrets = MemorySecrets("ub" to "a=1; b=x=y")

    private fun reply(body: String, code: Int = 200) = MockResponse(code = code, body = body)
    private fun page(path: String, body: String, code: Int = 200) { pages[path] = reply(body, code) }

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath + (request.url.encodedQuery?.let { "?$it" } ?: "")
                asked += path
                return pages[path] ?: pages[request.url.encodedPath] ?: reply("{}", 404)
            }
        }
        server.start()
        page("/d2l/api/versions/", """[{"ProductCode":"lp","LatestVersion":"1.65"},{"ProductCode":"le","LatestVersion":"1.101"}]""")
        page("/d2l/api/lp/1.65/users/whoami", "{}")
        courses(course(1, "CSE 250"))
        page("$le/1/dropbox/folders/", "[]"); page("$le/1/quizzes/", """{"Next":null,"Objects":[]}"""); page("$le/1/news/", "[]")
        page("$le/1/discussions/forums/", "[]")
    }
    @After fun down() = server.close()

    private val le = "/d2l/api/le/1.101"
    private fun course(id: Int, name: String, end: String? = null, active: Boolean = true) =
        """{"OrgUnit":{"Id":$id,"Name":"$name"},"Access":{"IsActive":$active,"CanAccess":true,"EndDate":${end?.let { "\"$it\"" }}}}"""
    private fun courses(vararg c: String) = page("/d2l/api/lp/1.65/enrollments/myenrollments/", """{"PagingInfo":{"Bookmark":"x","HasMoreItems":false},"Items":[${c.joinToString()}]}""")
    private fun jar() = SessionJar(secrets, "ub", server.hostName)
    private fun fetch(submitted: Set<String> = emptySet()) = runBlocking { BrightspaceSource(Http("test", jar()), server.url("/")).fetchSafely(NOW, submitted) }
    private fun ok(submitted: Set<String> = emptySet()) = fetch(submitted) as SourceResult.Ok
    private val due = "2027-02-10T04:59:00.000Z"
    private fun folder(id: Int, extra: String = "") = """{"Id":$id,"Name":" HW $id ","IsHidden":false,"DueDate":"$due","Availability":null$extra}"""

    @Test fun `assignments with submission states`() {
        page("$le/1/dropbox/folders/", "[${(1..6).joinToString { folder(it) }}]")
        fun sub(id: Int, body: String, code: Int = 200) = page("$le/1/dropbox/folders/$id/submissions/mysubmissions/", body, code)
        sub(1, """[{"Status":1,"Submissions":[{"Id":1}],"CompletionDate":null}]"""); sub(2, """[{"Status":0,"Submissions":[],"CompletionDate":null}]""")
        sub(3, "no", 403); sub(4, "[]"); sub(5, "oops", 500)
        val r = ok(setOf("ub:a:1:6"))
        assertEquals(listOf(true, false, null, false, null, true), r.items.map { it.submitted })
        assertEquals("HW 1", r.items[0].title); assertEquals(setOf("1:dropbox", "1:quizzes", "1:news", "1:discussions"), r.okScopes)
        assertTrue(asked.none { "/folders/6/" in it })
    }

    @Test fun `quizzes follow pages`() {
        fun q(id: Int) = """{"QuizId":$id,"Name":"Q$id","IsActive":true,"DueDate":null,"EndDate":"$due"}"""
        page("$le/1/quizzes/", """{"Next":"${server.url("$le/1/quizzes/?bookmark=2")}","Objects":[${q(1)}]}""")
        page("$le/1/quizzes/?bookmark=2", """{"Next":"$le/1/quizzes/?bookmark=2","Objects":[${q(2)}]}""")
        assertEquals(listOf("Q1", "Q2"), ok().items.map { it.title })
    }

    @Test fun `never follows a link to another site`() {
        page("$le/1/quizzes/", """{"Next":"https://evil.example/x","Objects":[]}""")
        assertFalse((fetch() as SourceResult.Failed).network)
    }

    @Test fun `refused tool is left out of checked scopes`() {
        page("$le/1/quizzes/", "{}", 403); page("$le/1/news/", "x", 500)
        assertEquals(setOf("1:dropbox", "1:discussions"), ok().okScopes)
    }

    @Test fun `session ending partway is not mistaken for empty courses`() {
        for (t in listOf("dropbox/folders", "quizzes", "news", "discussions/forums")) page("$le/1/$t/", "{}", 403)
        assertTrue(fetch() is SourceResult.SignInNeeded)
    }

    @Test fun `ended and inactive courses are skipped but still known`() {
        courses(course(1, "A"), course(2, "B", "2026-01-01T00:00:00.000Z"), course(3, "C", active = false))
        assertEquals(setOf("1", "2", "3"), ok().knownCourses); assertTrue(asked.none { "/2/" in it || "/3/" in it })
    }

    @Test fun `enrolments follow bookmarks`() {
        page("/d2l/api/lp/1.65/enrollments/myenrollments/?orgUnitTypeId=3", """{"PagingInfo":{"Bookmark":"p2","HasMoreItems":true},"Items":[${course(1, "A")}]}""")
        page("/d2l/api/lp/1.65/enrollments/myenrollments/?orgUnitTypeId=3&bookmark=p2", """{"PagingInfo":{"Bookmark":null,"HasMoreItems":false},"Items":[${course(2, "B")}]}""")
        assertEquals(setOf("1", "2"), ok().knownCourses)
    }

    @Test fun `announcements`() {
        fun n(id: Int, start: String, more: String = "") = """{"Id":$id,"Title":"T$id","Body":{"Text":"b"},"StartDate":"$start"$more}"""
        page("$le/1/news/", "[${n(1, "2026-12-01T00:00:00.000Z")},${n(2, "2030-01-01T00:00:00.000Z")},${n(3, "2026-12-01T00:00:00.000Z", ""","IsHidden":true""")}]")
        assertEquals(listOf("ub:1"), ok().announcements.map { it.id })
    }

    @Test fun `announcement edit dates`() {
        page("$le/1/news/", """[{"Id":1,"Title":"T","StartDate":"2026-12-01T00:00:00.000Z","LastModifiedDate":"2026-12-02T00:00:00.000Z"},{"Id":2,"Title":"T","StartDate":"2026-12-01T00:00:00.000Z","LastModifiedDate":"odd"}]""")
        assertEquals(listOf(java.time.Instant.parse("2026-12-02T00:00:00Z").toEpochMilli(), null), ok().announcements.map { it.editedAt })
    }

    @Test fun `discussions with due dates`() {
        page("$le/1/discussions/forums/", """[{"ForumId":10,"IsHidden":false},{"ForumId":11,"IsHidden":true},{"ForumId":12,"IsHidden":false}]""")
        fun t(id: Int, due: String?, hidden: Boolean = false) = """{"TopicId":$id,"Name":" Week $id ","IsHidden":$hidden,"DueDate":${due?.let { "\"$it\"" }}}"""
        page("$le/1/discussions/forums/10/topics/", """{"Objects":[${t(1, due)},${t(2, null)},${t(3, due, true)}]}""")
        page("$le/1/discussions/forums/12/topics/", "{}", 403)
        val r = ok(); val d = r.items.single()
        assertEquals(listOf("ub:d:1:1", "Week 1", Kind.DISCUSSION), listOf(d.id, d.title, d.kind)); assertTrue(d.url!!.endsWith("/d2l/le/1/discussions/topics/1/View"))
        assertTrue("1:discussions" in r.okScopes); assertTrue(asked.none { "/forums/11/" in it })
        // One forum failing must not look like its topics were removed.
        page("$le/1/discussions/forums/12/topics/", "", 500); assertFalse("1:discussions" in ok().okScopes)
        page("$le/1/discussions/forums/", "", 404); assertFalse("1:discussions" in ok().okScopes)
    }

    @Test fun `expired sign-in in every form`() {
        for (r in listOf(reply("", 401), reply("", 403), MockResponse.Builder().code(302).addHeader("Location", "/d2l/login").build(), reply("<html>Sign in</html>"))) {
            pages["/d2l/api/lp/1.65/users/whoami"] = r
            assertTrue(fetch() is SourceResult.SignInNeeded)
        }
    }

    @Test fun `failures are told apart`() {
        page("/d2l/api/lp/1.65/users/whoami", "", 503); assertTrue((fetch() as SourceResult.Failed).network)
        page("/d2l/api/lp/1.65/users/whoami", "{}"); page("$le/1/dropbox/folders/", """{"surprise":1}"""); assertFalse((fetch() as SourceResult.Failed).network)
        page("$le/1/dropbox/folders/", """[{"Id":1,"DueDate":"soon"}]"""); assertFalse((fetch() as SourceResult.Failed).network)
        server.close(); assertTrue((fetch() as SourceResult.Failed).network)
    }

    @Test fun `session values refresh and sign-out sticks`() {
        pages["/d2l/api/versions/"] = MockResponse.Builder().body(pages["/d2l/api/versions/"]!!.let { """[{"ProductCode":"lp","LatestVersion":"1.65"},{"ProductCode":"le","LatestVersion":"1.101"}]""" })
            .addHeader("Set-Cookie", "a=2; Path=/").build()
        ok(); assertEquals("a=2; b=x=y", secrets.map["ub"])
        val late = jar(); secrets.set("ub", null)
        late.saveFromResponse(server.url("/"), listOf(okhttp3.Cookie.parse(server.url("/"), "a=3")!!))
        assertNull(secrets.map["ub"])
        assertTrue(jar().isEmpty)
    }

    private fun topHat() = runBlocking { TopHatSource(Http("test"), server.url("/")).fetchSafely(NOW, emptySet()) }
    private fun tree(json: String) = """{"objects":[{"data":${kotlinx.serialization.json.JsonPrimitive(json)}}]}"""

    @Test fun `top hat folders and answers`() {
        page("/enrollments/", """[{"course_id":5,"course_name":"0 STA 301 HW","public_code":"77","is_archived":false},{"course_id":6,"course_name":"Old","is_archived":true}]""")
        fun q(id: Int, m: String = "question") = """{"id":"$id","item_type":"module_item","module_id":"$m","title":"x"}"""
        page("/api/v1/tree_data/", tree("""{"id":"","item_type":"folder","children":[
            {"id":"f1","item_type":"module_item_folder","title":"Ch 1","children":[${q(1)},{"id":"in","item_type":"module_item_folder","children":[${q(2)}]}]},
            {"id":"f2","item_type":"module_item_folder","title":"Ch 2","children":[${q(3)},${q(4, "page")}]},
            {"id":"f3","item_type":"module_item_folder","display_name":"Empty","children":[]},${q(9)}]}"""))
        page("/api/v2/answered_items/5/", """{"question":[1,2,4]}""")
        val r = topHat() as SourceResult.Ok
        assertEquals(listOf("Ch 1", "Ch 2", "Empty", "x"), r.items.map { it.title }); assertEquals(listOf(true, false, false, false), r.items.map { it.submitted })
        assertEquals(listOf("1", "2"), r.items[0].contentIds); assertEquals(setOf("5:tree"), r.okScopes); assertEquals(setOf("5", "6"), r.knownCourses)
        page("/api/v2/answered_items/5/", "x", 403); assertNull((topHat() as SourceResult.Ok).items[0].submitted)
        page("/api/v1/tree_data/", tree("{broken")); assertFalse((topHat() as SourceResult.Failed).network)
        page("/api/v1/tree_data/", """{"objects":[]}"""); assertTrue((topHat() as SourceResult.Ok).items.isEmpty())
        page("/enrollments/", "", 403); assertTrue(topHat() is SourceResult.SignInNeeded)
    }

    @Test fun `calendar link`() {
        val link = server.url("/feed.ics?token=t").toString()
        fun cal(l: String? = link) = runBlocking { CalendarSource(Http("t"), { l }, server.hostName).fetchSafely(NOW, emptySet()) }
        page("/feed.ics", "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:1\r\nSUMMARY:A - Due\r\nDTSTART:20270210T045900Z\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n")
        assertEquals(1, (cal() as SourceResult.Ok).items.size)
        assertTrue(cal(null) is SourceResult.SignInNeeded); assertTrue(cal("https://evil.example/feed.ics?token=t") is SourceResult.SignInNeeded)
        page("/feed.ics", "", 404); assertTrue(cal() is SourceResult.SignInNeeded)
        page("/feed.ics", "<html>"); assertFalse((cal() as SourceResult.Failed).network)
        page("/feed.ics", "", 500); assertTrue((cal() as SourceResult.Failed).network)
    }
}
