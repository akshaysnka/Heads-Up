package com.headsup.app.core

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SourceId(val label: String) {
    UB_LEARNS("UB Learns"),
    CALENDAR("Calendar link"),
    TOP_HAT("Top Hat"),
    MANUAL("Added by you"),
}

enum class Kind(val label: String) {
    ASSIGNMENT("Assignment"),
    QUIZ("Quiz"),
    DISCUSSION("Discussion"),
    DEADLINE("Deadline"),
    EVENT("Event"),
    TOP_HAT("Top Hat"),
    MANUAL("Added by you"),
}

/** One thing to do, as last seen from one source. */
@Entity(tableName = "items")
data class Item(
    @PrimaryKey val id: String,
    val source: SourceId,
    /** The request this item came from, as "courseId:tool". Used to tell "gone" from "not checked". */
    val scope: String,
    val course: String,
    val title: String,
    val kind: Kind,
    val dueAt: Long?,
    val url: String?,
    val submitted: Boolean = false,
    val doneAt: Long? = null,
    val firstSeenAt: Long,
    /** When the current due date became known. Reminders that were already past by then are skipped. */
    val dueSetAt: Long,
    /** Successful checks in a row that no longer listed this item. */
    val missing: Int = 0,
    val removedAt: Long? = null,
    /** Top Hat only: IDs of the questions and pages inside, comma separated. */
    val contentIds: String = "",
) {
    val finished get() = submitted || doneAt != null
}

enum class UpdateType { NEW_WORK, DUE_CHANGED, ANNOUNCEMENT, ANNOUNCEMENT_EDITED, NEW_CONTENT, REMOVED, COURSE_ADDED }

/** One line in the Updates feed. The unique key guarantees a given change alerts only once. */
@Entity(tableName = "updates", indices = [Index("dedupeKey", unique = true)])
data class Update(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupeKey: String,
    val type: UpdateType,
    val title: String,
    val body: String,
    val course: String,
    val url: String?,
    val at: Long,
    /** The previous due date, when it moved. */
    val was: Long? = null,
    val foundAt: Long,
    val notified: Boolean,
    val read: Boolean,
    /** Edited announcements only: the wording before the edit. */
    val wasTitle: String? = null,
    val wasBody: String? = null,
)

enum class SourceStatus { NEVER_CHECKED, OK, NEEDS_SIGN_IN, FAILED }

@Entity(tableName = "source_state")
data class SourceState(
    @PrimaryKey val source: SourceId,
    val connected: Boolean = false,
    val connectedAt: Long = 0,
    val lastSuccess: Long? = null,
    val lastAttempt: Long? = null,
    val status: SourceStatus = SourceStatus.NEVER_CHECKED,
    val message: String = "",
    val failures: Int = 0,
    /** Set once a problem has been alerted, cleared by the next success. */
    val problemAlerted: Boolean = false,
)

/** What a source returned for one item. */
data class Fetched(
    val id: String,
    val scope: String,
    val course: String,
    val title: String,
    val kind: Kind,
    val dueAt: Long?,
    val url: String?,
    /** Null when the site would not say. */
    val submitted: Boolean? = null,
    val contentIds: List<String> = emptyList(),
)

data class Announcement(
    val id: String,
    val scope: String,
    val course: String,
    val title: String,
    val body: String,
    val url: String?,
    val at: Long,
    /** When the site says it last changed, if it says. */
    val editedAt: Long? = null,
)

sealed interface SourceResult {
    data class Ok(
        val items: List<Fetched>,
        val announcements: List<Announcement> = emptyList(),
        /** Requests that succeeded. Items from any other scope are left alone. */
        val okScopes: Set<String>,
        /** Every course the account still lists, or null if that could not be read. */
        val knownCourses: Set<String>? = null,
    ) : SourceResult

    data class SignInNeeded(val message: String) : SourceResult

    /** [network] failures are expected on a phone and stay quiet until the source is stale. */
    data class Failed(val message: String, val network: Boolean) : SourceResult
}

const val MINUTE = 60_000L
const val HOUR = 60 * MINUTE
const val DAY = 24 * HOUR
const val STALE_AFTER = DAY
