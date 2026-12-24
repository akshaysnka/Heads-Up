# Heads Up: design

Approved 24 December 2026. "Heads Up" is a working name. First build is for one user on a Pixel 6a.

## Purpose
One native Android app that lists everything due, says what is new, and reminds until it is done.
Out of scope: UB Mobile's maps, dining, directory and links; submitting work; answering questions; a server.

## Sources (each may fail without affecting the others)
| Source | Access | Provides |
|---|---|---|
| Calendar link | Private iCal URL, works signed out (verified: HTTP 200) | Deadlines, events |
| UB Learns session | Cookies from the real sign-in page; Brightspace JSON API | Assignments, quizzes, announcements, submission status |
| Top Hat session | Cookies from the real sign-in page; internal JSON | New content, answered status. Due dates wait for a spring course |
| Manual | Typed in the app | Any deadline |

### Verified data facts
- Quiz lists are paged through `Next`. Enrolments are paged through `PagingInfo.Bookmark`.
- Quiz attempts return 403 for students, so quizzes need "Mark done".
- `mysubmissions` returns 403 for some courses. Unknown status never cancels reminders.
- Calendar titles end in ` - Due`, ` - Available` or ` - Availability Ends`; other events have no suffix.
- Top Hat: `/enrollments/`, `/api/v1/tree_data/` (its `data` is a JSON string), `/api/v2/answered_items/{id}/`. Answered IDs equal tree leaf IDs.

## Behaviour
- **Reminders:** 3 days, 1 day, 3 hours before by default. Stop when submitted, marked done or removed.
- **A reminder whose time passed before the item was known is skipped.** If the phone was off, only the latest missed reminder shows, and only before the deadline.
- **Quiet hours 23:00 to 08:00.** Updates wait until 08:00. Longer reminders move to just before quiet hours. Reminders of 3 hours or less always sound.
- **Calendar events** (not deadlines) get only a 1-day reminder. A title repeated 3 or more times in one course is treated as a class meeting and ignored.
- **Updates:** new work, moved deadline, announcement, new Top Hat content, removed item. One alert each. More than 4 at once become one summary.
- **First check of a source or course is silent.**
- **Duplicates** between calendar and UB Learns (same course and title) show once. If their dates differ, the more recently checked source wins.
- **Removal** needs two successful checks. A failed or refused request never counts as removal.
- **Undated items** are folded behind a "Show 3 with no due date" line (added in 1.1).
- **Overdue** shows for 7 days. Past events disappear.
- **Sign-in expired:** one alert; saved items and reminders continue. **No success for 24 hours:** warning on Upcoming and one alert.
- **Checks** run about hourly with a network connection.

## Privacy
No password is stored. Session cookies and the calendar link are encrypted with an Android Keystore key. Backup off. No analytics. Requests are read-only and go only to the UB Learns and Top Hat hosts.

## Architecture
Kotlin, Compose, Room, WorkManager, AlarmManager, OkHttp. `core` holds pure logic (parsing, change detection, merging, reminder planning). `source` fetches. `data` stores. `alert` schedules one exact alarm for the next event. `ui` displays.

## Testing
Unit tests for `core` and `source` (fake server). A mock UB Learns and Top Hat server drives the debug build on the phone. Release build is a separate app from the debug build.
