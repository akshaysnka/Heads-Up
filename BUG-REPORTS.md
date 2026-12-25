# Heads Up: bug reports

Covers versions 1.0 to 1.2, last tested 24 December 2026. All bugs listed here are fixed.

- [Version 1.2](#version-12)
- [Version 1.0](#version-10)

Severity: **High** could make you miss a deadline or an alert. **Medium** is wrong or confusing. **Low** is cosmetic.

## Version 1.2

**Tested on:** a temporary Android 16 emulator with a mock UB Learns and Top Hat server, and the Pixel 6a with real accounts for speed and updating.

### Bugs found by using the app

| # | Severity | Bug | What it did | Fix |
|---|---|---|---|---|
| 15 | Low | Edited words ran together | An edit showed as "Monday.Tuesday" with no space | A space is kept between old and new words |
| 16 | Low | Long course names in alerts | "More deadlines in CSE 250LR A: Data Structures (12345...)" | Alerts use the short name, such as "CSE 250" |
| 17 | Low | Edits listed oldest first | Several edits found in one check appeared in the wrong order | Newest post first |
| 18 | Medium | Almost no room on its side | In landscape, only one row fit between the bars | Smaller bars when the screen is short |
| 19 | Medium | "Show done" seemed to do nothing | The rows opened below the edge of the screen | The list scrolls to show them. This was also in 1.0 |
| 20 | Medium | Slow tab switching | Each switch rebuilt the whole tab and often dropped a frame | Tabs stay ready in the background. Late frames fell from about 10 to 3 in 16 switches |
| 21 | Medium | A sheet stayed over the wrong tab | Caused by fix 20: tapping an alert changed tabs but left the open announcement on top | Sheets and dialogs close when the tab changes |

### Bugs found by re-reading the code

| # | Severity | Bug | What it did | Fix |
|---|---|---|---|---|
| 22 | Medium | New reminder times could all sound at once | Turning on "7 days" would sound it for everything already due within 7 days. This was also in 1.0 | Times that had already passed are skipped |
| 23 | Medium | An edit undone overnight still alerted | The morning alert said "Edited" with nothing changed | It is forgotten if the wording is back to the original |
| 24 | Medium | Older announcements missing by course | The list stopped at 300 entries, which could hide a quiet course | Now 1,000 |
| 25 | Medium | Possible crash with a course named "Other" | It clashed with the group for updates that have no course | Both share one group |

Bugs 15, 17, 22, 23 and 25 have automated tests. Bugs 18 to 21 were confirmed fixed on screen.

### What was tested

| Area | Checks | Result |
|---|---|---|
| Updating from 1.1 | Items, announcements, settings and sign-ins kept, on the emulator and the Pixel | Pass |
| Edited announcements | Body and title edits, spacing only, two in a row, overnight, put back, 95 at once | Pass |
| Discussions | Due dates, hidden topics, refused and failing forums, moved dates | Pass |
| Custom reminders | 5 minutes to 60 days, wrong input, limit of 12, app killed while typing, 37-minute reminder on time with the app closed | Pass |
| Light and dark | Every combination with the phone's own setting, after a restart, 18 fast switches | Pass |
| By course | Two names for one course, folding, 5 courses with 100 announcements each | Pass |
| Breaking it | 600 items, very long and Arabic titles, double-size text, landscape, animations off, no network, 8,000 random inputs | No crashes or freezes |
| Speed on the Pixel | Opening: about 0.13 seconds. Late frames: under 1% scrolling, about 1% switching tabs | Pass |
| Automated | 76 tests | Pass |

### Not yet tested

- An edited announcement or a discussion deadline from a real UB course. The fall courses had ended, so there were none to see. The app reads those pages from UB Learns without errors.

## Version 1.0

**Tested on:** a separate Android 16 emulator with a mock UB Learns and Top Hat server and a shiftable clock. The finished build is installed on the Pixel 6a.

### Bugs found by using the app

| # | Severity | Bug | What it did | Fix |
|---|---|---|---|---|
| 1 | High | Reminder wording went stale | A reminder left on screen overnight still said "Tomorrow" when the work was due that day | Notifications now show a fixed date and time, such as "Due Wed, Feb 10, 11:59 PM" |
| 2 | High | Overdue work loaded out of sight | Upcoming opened at "Today", with the Overdue section hidden above | Both lists stay at the top unless you have scrolled away |
| 3 | High | Undo vanished after 4 seconds | Marking something done by mistake silenced its reminders with little time to undo | Undo stays about 10 seconds. "Show done" also brings items back |
| 4 | Medium | Late reminders ignored quiet hours | A 1-day reminder missed while the phone was off could sound at 11:30 pm | It waits until quiet hours end, unless that is after the deadline |
| 5 | Medium | Sign-in was saved twice | The page reports arrival twice, so every course was fetched twice | Repeat reports after a success are ignored |
| 6 | Medium | "Add deadline" had no label | Screen readers could not announce the button | Label added |
| 7 | Low | Deadlines bundled under lesser notices | Android listed "hasn't updated" above a deadline in the same bundle | Deadline reminders are given sorting priority |
| 8 | Low | Missing full stop | "Sign in to UB Learns again Saved reminders still work" | Messages punctuated consistently |
| 9 | Low | "Turn on" was off-centre in its card | Did not line up with other buttons | Aligned right |
| 10 | Low | "You won't get any deadline reminders" was off screen | The warning sat below the reminder choices | Moved above them |

### Bugs found by re-reading the code

| # | Severity | Bug | What it did | Fix |
|---|---|---|---|---|
| 11 | High | A repeated deadline move was silent | If a deadline moved away, back, then away again, the third move gave no alert | The same change counts as new again after about 12 hours |
| 12 | High | Expiring mid-check looked like "no courses" | If the session ended partway, the check was recorded as a success with nothing found | If every course refuses, the app asks you to sign in |
| 13 | Medium | "Removed" alerted twice | UB Learns and the calendar each reported the same removal | Both now share one alert |
| 14 | Medium | Opening the app showed old data | Background checks can run late when the phone is idle | Opening the app checks again if the last check was over 10 minutes ago |

Bugs 11 to 13 have automated tests. Bugs 1 to 10, 13 and 14 were confirmed fixed on the emulator, except the cosmetic fixes 8, 9 and 10, which were not re-checked on screen.

### What was tested

| Area | Checks | Result |
|---|---|---|
| Reminders | 3 days, 1 day, 3 hours; quiet hours; app closed; restart; app update; time zone change | Pass |
| Updates | New work, moved deadline, removal, announcement, Top Hat content; held overnight | Pass |
| Finishing work | Mark done, undo, bring back, submitted on UB Learns, answered on Top Hat | Pass |
| Your own deadlines | Add, edit, delete, date picker, rotation, app closed while typing | Pass |
| Failures | Expired sign-in, server down, changed site format, no network, wrong calendar link | Pass |
| Breaking it | 600 assignments and quizzes with 300-character, emoji and Arabic titles; double-size text; dark mode; five checks at once; disconnecting mid-check; 1,800 random inputs | No crashes |
| Automated | 51 tests | Pass |

On real data, 72 of 73 dated items matched between UB Learns and the calendar link.

### Known limits, not bugs

- **Quizzes need "Mark done".** UB Learns does not tell students' apps whether a quiz was taken. Some assignments also refuse to say.
- **Top Hat has no due dates yet.** There were none to test between semesters.
- **Top Hat can change without notice.** The app uses its internal pages.
- **Checks are about hourly.** Android can delay them. Reminders already set are not affected.
- **A forced stop** in Android settings cancels all alarms until the app is opened again.

### Not tested in 1.0

- How long those sign-ins last.
- Turning notifications off through every Android settings route, and use over several real days.
