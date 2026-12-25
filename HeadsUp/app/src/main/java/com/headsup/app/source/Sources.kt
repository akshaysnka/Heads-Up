package com.headsup.app.source

import com.headsup.app.core.Announcement
import com.headsup.app.core.CalendarLink
import com.headsup.app.core.DAY
import com.headsup.app.core.Fetched
import com.headsup.app.core.IcsFormatException
import com.headsup.app.core.IcsParser
import com.headsup.app.core.Kind
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.ZoneId

interface Source {
    val id: SourceId
    /** [submitted] holds the IDs already known to be handed in, so they need not be asked about again. */
    suspend fun fetch(now: Long, submitted: Set<String>): SourceResult
}

/** Turns every way a fetch can go wrong into a result, so one source can never break another. */
suspend fun Source.fetchSafely(now: Long, submitted: Set<String>): SourceResult = try {
    fetch(now, submitted)
} catch (e: CancellationException) {
    throw e
} catch (e: SignInNeededException) {
    SourceResult.SignInNeeded("Sign in to ${id.label} again.")
} catch (e: ServerException) {
    SourceResult.Failed("${id.label} had a server problem (${e.code}).", network = e.code >= 500 || e.code == 429)
} catch (e: Exception) {
    if (isNetworkProblem(e)) SourceResult.Failed("Couldn't reach ${id.label}.", network = true)
    else SourceResult.Failed("${id.label} sent something this app can't read. The site may have changed.", network = false)
}

class CalendarSource(private val http: Http, private val link: () -> String?, private val host: String) : Source {
    override val id = SourceId.CALENDAR

    override suspend fun fetch(now: Long, submitted: Set<String>): SourceResult {
        val url = link()?.let { it.toHttpUrlOrNull() }?.takeIf { it.host == host }
            ?: return SourceResult.SignInNeeded("Add your calendar link again.")
        val reply = http.get(url)
        if (reply.code in 300..499 && reply.code != 429) return SourceResult.SignInNeeded("The calendar link stopped working. Add a new one.")
        if (reply.code != 200) throw ServerException(reply.code)
        val items = try {
            IcsParser.parse(reply.body, now, ZoneId.systemDefault())
        } catch (e: IcsFormatException) {
            throw FormatException("Not a calendar", e)
        }
        return SourceResult.Ok(items, okScopes = setOf(IcsParser.SCOPE))
    }
}

class BrightspaceSource(private val http: Http, private val base: HttpUrl) : Source {
    override val id = SourceId.UB_LEARNS

    private data class Course(val id: String, val name: String)

    override suspend fun fetch(now: Long, submitted: Set<String>): SourceResult = coroutineScope {
        val versions = http.json(url("d2l/api/versions/")).arr()
        fun version(product: String) = versions.firstOrNull { it["ProductCode"].str() == product }["LatestVersion"].needStr("$product version")
        val lp = "d2l/api/lp/${version("lp")}"
        val le = "d2l/api/le/${version("le")}"
        http.json(url("$lp/users/whoami"))

        val listed = enrolments(lp)
        val live = listed.filter { isLive(it, now) }.map {
            Course(it["OrgUnit"]["Id"].needStr("course ID"), it["OrgUnit"]["Name"].needStr("course name").trim())
        }.distinctBy { it.id }

        val gate = Semaphore(MAX_PARALLEL)
        val okScopes = java.util.Collections.synchronizedSet(HashSet<String>())
        val problems = java.util.Collections.synchronizedList(ArrayList<ServerException>())

        /** Runs one tool's request. A refusal or server error costs that tool only, not the whole check. */
        suspend fun <T> tool(course: Course, name: String, load: suspend () -> List<T>?): List<T> = gate.withPermit {
            try {
                load()?.also { okScopes += "${course.id}:$name" }.orEmpty()
            } catch (e: ServerException) {
                problems += e
                emptyList()
            }
        }

        val folders = live.map { c -> async { tool(c, "dropbox") { folders(le, c, now, submitted) } } }
        val quizzes = live.map { c -> async { tool(c, "quizzes") { quizzes(le, c) } } }
        val news = live.map { c -> async { tool(c, "news") { news(le, c, now) } } }
        val discussions = live.map { c -> async { tool(c, "discussions") { discussions(le, c) } } }
        val items = (folders + quizzes + discussions).awaitAll().flatten()
        val announcements = news.awaitAll().flatten()
        // Everything refused means the session ended partway, not that every course is empty.
        if (okScopes.isEmpty() && live.isNotEmpty()) throw problems.firstOrNull() ?: SignInNeededException()

        SourceResult.Ok(items, announcements, okScopes.toSet(), listed.mapNotNull { it["OrgUnit"]["Id"].str() }.toSet())
    }

    private fun url(path: String): HttpUrl = base.resolve("/$path") ?: throw FormatException("Bad address")

    private suspend fun enrolments(lp: String): List<JsonElement> {
        val out = ArrayList<JsonElement>()
        var bookmark: String? = null
        repeat(MAX_PAGES) {
            val page = http.json(
                url("$lp/enrollments/myenrollments/").newBuilder().addQueryParameter("orgUnitTypeId", COURSE_OFFERING)
                    .apply { bookmark?.let { addQueryParameter("bookmark", it) } }.build(),
            ).obj()
            out.addAll(page["Items"].arr())
            val next = page["PagingInfo"]["Bookmark"].str()
            if (page["PagingInfo"]["HasMoreItems"].bool() != true || next == null || next == bookmark) return out
            bookmark = next
        }
        return out
    }

    private fun isLive(enrolment: JsonElement, now: Long): Boolean {
        val access = enrolment["Access"]
        val end = access["EndDate"].time()
        return access["IsActive"].bool() != false && access["CanAccess"].bool() != false && (end == null || end > now - DAY)
    }

    private suspend fun folders(le: String, course: Course, now: Long, submitted: Set<String>): List<Fetched>? {
        val list = http.json(url("$le/${course.id}/dropbox/folders/"), optional = true)?.arr() ?: return null
        return list.filter { it["IsHidden"].bool() != true }.map { folder ->
            val folderId = folder["Id"].needStr("assignment ID")
            val id = "ub:a:${course.id}:$folderId"
            val due = folder["DueDate"].time() ?: folder["Availability"]["EndDate"].time()
            val worthAsking = id !in submitted && (due == null || due in now - 8 * DAY..now + 60 * DAY)
            Fetched(
                id = id, scope = "${course.id}:dropbox", course = course.name,
                title = folder["Name"].str()?.trim().orEmpty().ifEmpty { "Untitled assignment" }, kind = Kind.ASSIGNMENT, dueAt = due,
                url = url("d2l/lms/dropbox/user/folder_submit_files.d2l").newBuilder()
                    .addQueryParameter("db", folderId).addQueryParameter("ou", course.id).build().toString(),
                submitted = if (id in submitted) true else if (worthAsking) submission(le, course.id, folderId) else null,
            )
        }
    }

    /** Null when UB Learns will not say, which must never be read as "handed in". */
    private suspend fun submission(le: String, course: String, folder: String): Boolean? {
        val list = try {
            http.json(url("$le/$course/dropbox/folders/$folder/submissions/mysubmissions/"), optional = true) as? JsonArray
        } catch (e: ServerException) {
            null
        } ?: return null
        return list.any { entry ->
            (entry["Submissions"] as? JsonArray)?.isNotEmpty() == true || entry["CompletionDate"].str() != null ||
                entry["Status"].str() == GRADED
        }
    }

    private suspend fun quizzes(le: String, course: Course): List<Fetched>? {
        val out = ArrayList<Fetched>()
        var next: HttpUrl? = url("$le/${course.id}/quizzes/")
        val visited = HashSet<HttpUrl>()
        while (next != null && visited.add(next) && visited.size <= MAX_PAGES) {
            val page = http.json(next, optional = true)?.obj() ?: return if (out.isEmpty()) null else throw FormatException("Quiz list was cut short")
            page["Objects"].arr().filter { it["IsActive"].bool() != false }.mapTo(out) { quiz ->
                val quizId = quiz["QuizId"].needStr("quiz ID")
                Fetched(
                    id = "ub:q:${course.id}:$quizId", scope = "${course.id}:quizzes", course = course.name,
                    title = quiz["Name"].str()?.trim().orEmpty().ifEmpty { "Untitled quiz" }, kind = Kind.QUIZ,
                    dueAt = quiz["DueDate"].time() ?: quiz["EndDate"].time(),
                    url = url("d2l/lms/quizzing/user/quiz_summary.d2l").newBuilder()
                        .addQueryParameter("qi", quizId).addQueryParameter("ou", course.id).build().toString(),
                )
            }
            next = page["Next"].str()?.takeIf { it.isNotBlank() }?.let { link ->
                // Never send the session to another site.
                base.resolve(link)?.takeIf { it.host == base.host && it.port == base.port && it.scheme == base.scheme }
                    ?: throw FormatException("Quiz list points to another site")
            }
        }
        return out
    }

    /** Discussion topics with a due date. The forums that hold them have none, and most topics are just for chatting. */
    private suspend fun discussions(le: String, course: Course): List<Fetched>? {
        val forums = http.json(url("$le/${course.id}/discussions/forums/"), optional = true)?.rows() ?: return null
        return forums.filter { it["IsHidden"].bool() != true }.flatMap { forum ->
            val forumId = forum["ForumId"].needStr("forum ID")
            http.json(url("$le/${course.id}/discussions/forums/$forumId/topics/"), optional = true)?.rows().orEmpty()
        }.filter { it["IsHidden"].bool() != true }.mapNotNull { topic ->
            val due = topic["DueDate"].time() ?: return@mapNotNull null
            val topicId = topic["TopicId"].needStr("topic ID")
            Fetched(
                id = "ub:d:${course.id}:$topicId", scope = "${course.id}:discussions", course = course.name,
                title = topic["Name"].str()?.trim().orEmpty().ifEmpty { "Untitled discussion" }, kind = Kind.DISCUSSION, dueAt = due,
                url = url("d2l/le/${course.id}/discussions/topics/$topicId/View").toString(),
            )
        }
    }

    /** Some lists arrive bare, others as one page inside an object. */
    private fun JsonElement.rows(): JsonArray = this as? JsonArray ?: this["Objects"].arr()

    private suspend fun news(le: String, course: Course, now: Long): List<Announcement>? {
        val list = http.json(url("$le/${course.id}/news/"), optional = true)?.arr() ?: return null
        return list.filter { it["IsHidden"].bool() != true && it["IsPublished"].bool() != false }.mapNotNull { item ->
            val id = item["Id"].needStr("announcement ID")
            val at = item["StartDate"].time() ?: item["CreatedDate"].time() ?: now
            if (at > now) return@mapNotNull null
            Announcement(
                id = "ub:$id", scope = "${course.id}:news", course = course.name,
                title = item["Title"].str()?.trim().orEmpty().ifEmpty { "Announcement" }, body = item["Body"]["Text"].str()?.trim().orEmpty(),
                url = url("d2l/le/news/${course.id}/$id/view").toString(), at = at,
                editedAt = runCatching { item["LastModifiedDate"].time() }.getOrNull(),
            )
        }
    }

    private companion object {
        const val COURSE_OFFERING = "3"
        const val GRADED = "3"
        const val MAX_PARALLEL = 3
        const val MAX_PAGES = 50
    }
}

class TopHatSource(private val http: Http, private val base: HttpUrl) : Source {
    override val id = SourceId.TOP_HAT

    private class Leaf(val id: String, val isQuestion: Boolean)

    override suspend fun fetch(now: Long, submitted: Set<String>): SourceResult {
        val courses = http.json(url("enrollments/")).arr()
        val items = ArrayList<Fetched>()
        val okScopes = HashSet<String>()
        val known = HashSet<String>()
        var problem: ServerException? = null
        for (course in courses) {
            val courseId = course["course_id"].needStr("course ID")
            known += courseId
            if (course["is_archived"].bool() == true || course["is_disabled"].bool() == true) continue
            try {
                val tree = http.json(
                    url("api/v1/tree_data/").newBuilder().addQueryParameter("module_id", "unitree")
                        .addQueryParameter("course_id", courseId).addQueryParameter("limit", "0").build(),
                    optional = true,
                ) ?: continue
                val answered = (http.json(url("api/v2/answered_items/$courseId/"), optional = true)?.get("question") as? JsonArray)
                    ?.mapNotNull { it.str() }?.toSet()
                items += folders(course, courseId, tree, answered)
                okScopes += "$courseId:tree"
            } catch (e: ServerException) {
                problem = e
            }
        }
        if (okScopes.isEmpty()) problem?.let { throw it }
        return SourceResult.Ok(items, okScopes = okScopes, knownCourses = known)
    }

    private fun url(path: String): HttpUrl = base.resolve("/$path") ?: throw FormatException("Bad address")

    private fun folders(course: JsonElement, courseId: String, tree: JsonElement, answered: Set<String>?): List<Fetched> {
        val root = tree["objects"].arr().firstOrNull() ?: return emptyList()
        val data = when (val raw = root["data"]) {
            null -> return emptyList()
            is JsonArray, is kotlinx.serialization.json.JsonObject -> raw
            else -> raw.str().orEmpty().ifBlank { return emptyList() }.let {
                try { Json.parseToJsonElement(it) } catch (e: Exception) { throw FormatException("Unreadable content list", e) }
            }
        }
        val name = course["course_name"].str()?.trim().orEmpty().ifEmpty { course["course_code"].str() ?: "Top Hat" }
        val link = course["public_code"].str()?.let { url("e/$it").toString() }
        return (data["children"] as? JsonArray).orEmpty().mapNotNull { node ->
            val nodeId = node["id"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val leaves = ArrayList<Leaf>().also { leaves(node, it, 0) }
            val questions = leaves.filter { it.isQuestion }
            Fetched(
                id = "th:$courseId:$nodeId", scope = "$courseId:tree", course = name,
                title = (node["title"].str() ?: node["display_name"].str())?.trim().orEmpty().ifEmpty { "Untitled" },
                kind = Kind.TOP_HAT, dueAt = null, url = link,
                submitted = if (answered == null) null else questions.isNotEmpty() && questions.all { it.id in answered },
                contentIds = leaves.map { it.id }.distinct(),
            )
        }
    }

    private fun leaves(node: JsonElement, out: MutableList<Leaf>, depth: Int) {
        if (depth > 30) return
        val children = node["children"] as? JsonArray
        if (!children.isNullOrEmpty()) return children.forEach { leaves(it, out, depth + 1) }
        val isFolder = node["item_type"].str().orEmpty().contains("folder")
        val id = node["id"].str() ?: return
        if (!isFolder) out += Leaf(id.replace(",", ""), node["module_id"].str() == "question")
    }
}
