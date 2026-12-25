package com.headsup.app.core

data class Diff(val upserts: List<Item>, val updates: List<Update>, val newScopes: Set<String>, val edited: List<Update> = emptyList())

/** Compares what a source returned with what was stored. */
object ChangeDetector {
    private const val CHECKS_BEFORE_REMOVED = 2
    /** An edit older than this is recorded without an alert. */
    private const val EDIT_IS_NEWS_FOR = 7 * DAY

    fun newsKey(id: String) = "news|$id"

    fun diff(
        source: SourceId,
        stored: List<Item>,
        knownScopes: Set<String>,
        firstRun: Boolean,
        result: SourceResult.Ok,
        now: Long,
        /** Announcements already in the feed, by their key. */
        storedNews: Map<String, Update> = emptyMap(),
    ): Diff {
        val byId = stored.associateBy { it.id }
        val newScopes = result.okScopes - knownScopes
        val upserts = ArrayList<Item>()
        val updates = ArrayList<Update>()
        val fetched = result.items.distinctBy { it.id }

        for (f in fetched) {
            val old = byId[f.id]
            val silent = firstRun || f.scope in newScopes
            if (old == null) {
                val item = Item(
                    id = f.id, source = source, scope = f.scope, course = f.course, title = f.title, kind = f.kind,
                    dueAt = f.dueAt, url = f.url, submitted = f.submitted ?: false,
                    // Top Hat content that was already there on the first check is not a to-do.
                    doneAt = if (f.kind == Kind.TOP_HAT && silent) now else null,
                    firstSeenAt = now, dueSetAt = now, contentIds = f.contentIds.joinToString(","),
                )
                upserts += item
                if (!silent && !item.finished && (f.dueAt == null || f.dueAt > now)) {
                    updates += update(
                        if (f.kind == Kind.TOP_HAT) UpdateType.NEW_CONTENT else UpdateType.NEW_WORK,
                        "new|${mergeKey(item)}|${minute(f.dueAt)}|${if (f.kind == Kind.TOP_HAT) f.id else ""}",
                        item, now,
                    )
                }
                continue
            }

            val oldIds = old.contentIds.split(",").filter { it.isNotEmpty() }.toSet()
            val added = if (f.kind == Kind.TOP_HAT) f.contentIds.filter { it !in oldIds } else emptyList()
            val dueChanged = f.dueAt != old.dueAt
            val item = old.copy(
                scope = f.scope, course = f.course, title = f.title, kind = f.kind, dueAt = f.dueAt, url = f.url,
                submitted = f.submitted ?: old.submitted,
                doneAt = if (added.isNotEmpty()) null else old.doneAt,
                dueSetAt = if (dueChanged) now else old.dueSetAt,
                missing = 0, removedAt = null, contentIds = f.contentIds.joinToString(","),
            )
            if (item != old) upserts += item
            if (added.isNotEmpty() && !item.submitted) {
                updates += update(UpdateType.NEW_CONTENT, "content|${f.id}|${added.sorted().hashCode()}", item, now, added.size)
            }
            val matters = maxOf(f.dueAt ?: 0, old.dueAt ?: 0) > now
            if (dueChanged && minute(f.dueAt) != minute(old.dueAt) && !item.finished && matters) {
                updates += update(UpdateType.DUE_CHANGED, "due|${mergeKey(item)}|${minute(old.dueAt)}|${minute(f.dueAt)}|${period(now)}", item, now)
                    .copy(was = old.dueAt)
            }
        }

        val seen = fetched.mapTo(HashSet()) { it.id }
        for (old in stored) {
            if (old.id in seen || old.removedAt != null) continue
            val courseGone = result.knownCourses != null && old.scope.substringBefore(':') !in result.knownCourses
            if (old.scope !in result.okScopes && !courseGone) continue
            val missing = old.missing + 1
            val removed = missing >= CHECKS_BEFORE_REMOVED
            val item = old.copy(missing = missing, removedAt = if (removed) now else null)
            upserts += item
            if (removed && !old.finished && old.dueAt != null && old.dueAt > now) {
                updates += update(UpdateType.REMOVED, "gone|${mergeKey(old)}|${minute(old.dueAt)}|${period(now)}", item, now)
            }
        }

        if (!firstRun) {
            val upcoming = upserts.filter { it.scope in newScopes && !it.finished && (it.dueAt ?: 0) > now }
            for ((course, list) in upcoming.groupBy { it.course }) {
                // A course can gain a kind of work, such as discussions, long after it was first tracked.
                val id = list.first().scope.substringBefore(':')
                val known = knownScopes.any { it.substringBefore(':') == id }
                updates += Update(
                    dedupeKey = "course|$source|$course|$now", type = UpdateType.COURSE_ADDED,
                    title = if (known) "More deadlines in ${shortCourse(course)}" else "Now tracking ${shortCourse(course)}", body = "${list.size} upcoming ${if (list.size == 1) "item" else "items"} found.",
                    course = course, url = null, at = now, foundAt = now, notified = false, read = false,
                )
            }
        }

        val edited = ArrayList<Update>()
        for (a in result.announcements.distinctBy { it.id }) {
            val silent = firstRun || a.scope in newScopes
            val old = storedNews[newsKey(a.id)]
            if (old != null) {
                edit(old, a, silent, now)?.let { edited += it }
                continue
            }
            updates += Update(
                dedupeKey = newsKey(a.id), type = UpdateType.ANNOUNCEMENT, title = a.title, body = a.body,
                course = a.course, url = a.url, at = a.at, foundAt = now, notified = silent, read = silent,
            )
        }
        return Diff(upserts, updates, newScopes, edited)
    }

    /** The feed entry after an edit, or null if the wording is the same. */
    private fun edit(old: Update, a: Announcement, silent: Boolean, now: Long): Update? {
        if (TextDiff.same(old.title, a.title) && TextDiff.same(old.body, a.body)) return null
        val next = old.copy(title = a.title, body = a.body, url = a.url)
        val backToStart = old.type == UpdateType.ANNOUNCEMENT_EDITED && TextDiff.same(old.wasTitle.orEmpty(), a.title) && TextDiff.same(old.wasBody.orEmpty(), a.body)
        // Edited and put back before the alert went out, so there is nothing to tell.
        if (!old.notified && backToStart) return next.copy(type = UpdateType.ANNOUNCEMENT, wasTitle = null, wasBody = null, notified = true)
        // Not alerted yet, for example overnight: the first alert will simply carry the latest wording.
        if (silent || !old.notified || a.editedAt != null && a.editedAt < now - EDIT_IS_NEWS_FOR) return next
        // After two edits in a row, compare with the last version that was actually read.
        val unseen = !old.read && old.type == UpdateType.ANNOUNCEMENT_EDITED && !backToStart
        return next.copy(
            type = UpdateType.ANNOUNCEMENT_EDITED, foundAt = now, notified = false, read = false,
            wasTitle = if (unseen) old.wasTitle else old.title, wasBody = if (unseen) old.wasBody else old.body,
        )
    }

    private fun update(type: UpdateType, key: String, item: Item, now: Long, added: Int = 0) = Update(
        dedupeKey = key, type = type, title = item.title,
        body = when (type) {
            UpdateType.NEW_CONTENT -> if (added > 0) "$added new ${if (added == 1) "item" else "items"} in this folder" else "New folder posted"
            else -> ""
        },
        course = item.course, url = item.url,
        // For work items this is the due date shown beside the entry's own time.
        at = item.dueAt ?: 0, foundAt = now, notified = false, read = false,
    )

    /** Two sources report the same change within hours of each other. The same change days later is news again. */
    private fun period(now: Long) = now / (12 * HOUR)

    private fun minute(at: Long?) = at?.let { it / MINUTE }
}

private val notWord = Regex("[^\\p{L}\\p{N}]+")
private fun squash(s: String) = s.lowercase().replace(notWord, "")

/** Same course and title means the same piece of work, whichever source it came from. */
fun mergeKey(item: Item): String =
    squash(item.course) + "/" + squash(item.title).ifEmpty { item.title.trim() }
