# Heads Up: bug reports

Version 1.0, tested 24 December 2026. All bugs listed here are fixed.

**Tested on:** a separate Android 16 emulator with a mock UB Learns and Top Hat server and a shiftable clock. The finished build is installed on the Pixel 6a.

Severity: **High** could make you miss a deadline or an alert. **Medium** is wrong or confusing. **Low** is cosmetic.

## Bugs found by using the app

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

## Bugs found by re-reading the code

| # | Severity | Bug | What it did | Fix |
|---|---|---|---|---|
| 11 | High | A repeated deadline move was silent | If a deadline moved away, back, then away again, the third move gave no alert | The same change counts as new again after about 12 hours |
| 12 | High | Expiring mid-check looked like "no courses" | If the session ended partway, the check was recorded as a success with nothing found | If every course refuses, the app asks you to sign in |
| 13 | Medium | "Removed" alerted twice | UB Learns and the calendar each reported the same removal | Both now share one alert |
| 14 | Medium | Opening the app showed old data | Background checks can run late when the phone is idle | Opening the app checks again if the last check was over 10 minutes ago |

Bugs 11 to 13 have automated tests. Bugs 1 to 10, 13 and 14 were confirmed fixed on the emulator, except the cosmetic fixes 8, 9 and 10, which were not re-checked on screen.

## What was tested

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

## Known limits, not bugs

- **Quizzes need "Mark done".** UB Learns does not tell students' apps whether a quiz was taken. Some assignments also refuse to say.
- **Top Hat has no due dates yet.** There were none to test between semesters.
- **Top Hat can change without notice.** The app uses its internal pages.
- **Checks are about hourly.** Android can delay them. Reminders already set are not affected.
- **A forced stop** in Android settings cancels all alarms until the app is opened again.

## Not yet tested

- Real UB and Top Hat sign-ins inside the app, which need your password and Duo.
- How long those sign-ins last.
- Turning notifications off through every Android settings route, and use over several real days.
