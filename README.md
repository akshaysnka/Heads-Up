<div align="center">

<img src="docs/images/icon.svg" width="96" height="96" alt="Heads Up icon">

# Heads Up

**Every UB deadline in one list, with reminders until it's done.**<br>
An unofficial Android app for University at Buffalo students who use UB Learns and Top Hat.

[![Latest release](https://img.shields.io/github/v/release/akshaysnka/Heads-Up?label=release&color=3FB950)](https://github.com/akshaysnka/Heads-Up/releases/latest)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84)](#install)
[![Kotlin and Jetpack Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-A371F7)](docs/DEVELOPMENT.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-D29922)](LICENSE)

[![Download](https://img.shields.io/badge/Download-HeadsUp.apk-1F4E79?style=for-the-badge)](https://github.com/akshaysnka/Heads-Up/releases/latest/download/HeadsUp.apk)

</div>

## TL;DR

- **What:** Shows what's due across your courses, reminds you before each deadline and tells you when something changes.
- **Why:** Deadlines, new work and announcements are spread over several sites and easy to miss.
- **Private:** No account, no server and no tracking. Your data stays on your phone, and your password is never saved.
- **Get it:** [download HeadsUp.apk](https://github.com/akshaysnka/Heads-Up/releases/latest/download/HeadsUp.apk). [Steps below](#install).

## Screenshots

<table>
  <tr>
    <td align="center"><a href="docs/screenshots/upcoming.png"><img src="docs/screenshots/upcoming.png" width="170" alt="Upcoming screen listing deadlines by day"></a></td>
    <td align="center"><a href="docs/screenshots/upcoming-dark.png"><img src="docs/screenshots/upcoming-dark.png" width="170" alt="Upcoming screen in the dark theme"></a></td>
    <td align="center"><a href="docs/screenshots/updates.png"><img src="docs/screenshots/updates.png" width="170" alt="Updates screen grouped by course"></a></td>
    <td align="center"><a href="docs/screenshots/edited.png"><img src="docs/screenshots/edited.png" width="170" alt="An edited announcement with new words highlighted and removed words crossed out"></a></td>
    <td align="center"><a href="docs/screenshots/settings.png"><img src="docs/screenshots/settings.png" width="170" alt="Settings screen with custom reminder times, quiet hours and theme"></a></td>
  </tr>
  <tr>
    <td align="center"><b>Upcoming</b><br><sub>What's due, soonest first</sub></td>
    <td align="center"><b>Dark theme</b><br><sub>Or match your phone</sub></td>
    <td align="center"><b>Updates</b><br><sub>Newest first or by course</sub></td>
    <td align="center"><b>Edited posts</b><br><sub>See exactly what changed</sub></td>
    <td align="center"><b>Settings</b><br><sub>Your own reminder times</sub></td>
  </tr>
</table>

<div align="center">
<img src="docs/screenshots/reminder.png" width="420" alt="Reminder for Lab 2 with Mark done and Open buttons">
</div>

<sub>Screenshots show example data.</sub>

## Features

- **One list for everything due.** Assignments, quizzes, discussions and calendar events are grouped by day. Work that UB Learns and your calendar both list appears once.
- **Reminders that keep coming.** By default you're reminded 3 days, 1 day and 3 hours before. They stop when you submit on UB Learns or mark the work done.
- **Your own reminder times.** In **Settings**, tap **Custom** to add any time from 5 minutes to 60 days before. Calendar events, such as exams, get one reminder a day before.
- **Alerts for changes.** You're told about new work, moved deadlines, removed items, announcements and new Top Hat content.
- **Edited announcements.** If a professor changes a post, you get an alert. New words are highlighted and removed ones are crossed out.
- **Updates by course.** In **Updates**, tap **By course** to group announcements and changes under each course. Tap a course to fold it away.
- **Light and dark.** Choose **System**, **Light** or **Dark** in **Settings**.
- **Your own deadlines.** Tap **Add deadline** for anything your courses don't list.
- **Quiet hours.** Alerts wait from 11 PM to 8 AM. Reminders 3 hours or less before a deadline still sound. You can change the times or turn this off.
- **Honest about gaps.** If a source stops updating, the app says so instead of showing an empty list.

## How it works

You connect the sources you want. Each works on its own, so one failing doesn't stop the others.

| Source | What it adds | Limits |
|---|---|---|
| **UB Learns** | Assignments, quizzes, discussions with a due date, announcements, and whether you've submitted | Can't tell if you've taken a quiz or posted in a discussion, so tick those off yourself. Some courses hide submission status too |
| **Calendar link** | Deadlines and events, even after your UB sign-in expires | Only shows dates your instructor entered |
| **Top Hat** | New content and what's left to answer | No due dates yet |

The app checks about once an hour. Android can delay a check, but reminders already set still go off on time.

## Install

> [!NOTE]
> You need Android 12 or newer. The app isn't on Google Play, so Android will ask you to allow the install.

1. On your phone, download [HeadsUp.apk](https://github.com/akshaysnka/Heads-Up/releases/latest/download/HeadsUp.apk) and open it.
2. If Android asks, allow your browser to install apps, then tap **Install**.
3. Open **Heads Up** and tap **Turn on** to allow notifications.
4. In **Settings**, tap **Sign in** under **UB Learns** and sign in on UB's own page.
5. Under **Calendar link**, tap **Add link**, then **Open my calendar**. Tap **Subscribe** on that page, then **Use this link**.
6. If you use Top Hat, tap **Sign in** under **Top Hat**.
7. If you see **Allow background checks**, tap it so hourly checks aren't held back.

### Updating

The app doesn't update itself. Download the new HeadsUp.apk and install it over the old one. Your sign-ins, deadlines and settings are kept.

The [releases page](https://github.com/akshaysnka/Heads-Up/releases) lists what's new in every version. To hear about new ones, tap **Watch**, then **Custom**, then **Releases** at the top of this page.

### Verifying the download

Each release lists the file's SHA-256 code. To check yours on a computer, run `sha256sum HeadsUp.apk` and compare.

## Privacy

The app talks only to UB Learns and Top Hat, using your own sign-in, and only reads from them. It never submits work or answers questions.

- **Your password:** you type it on the real sign-in page. The app doesn't save it.
- **Your sign-in sessions and calendar link:** kept encrypted on your phone so the app can check for updates.
- **Notifications, exact alarms and start on boot:** needed for reminders to arrive on time, including after a restart.
- **Internet and network state:** needed to check your courses.
- **Keep awake and foreground service:** let Android finish an hourly check with the screen off.
- **Ignoring battery limits:** optional, and only if you allow it.

> [!WARNING]
> Nothing is backed up. Uninstalling the app erases everything in it. **Disconnect** removes that source's items and what you marked done.

## FAQ

<details>
<summary><b>Is this an official UB app?</b></summary>

No. It isn't affiliated with the University at Buffalo, D2L or Top Hat.
</details>

<details>
<summary><b>Is it safe to connect Top Hat?</b></summary>

It's your choice, and the app works without it. Top Hat has no public way for students to get their data, so the app reads the same internal pages its website uses. Top Hat could change those pages or object to this, and its user agreement lets it suspend accounts. Read the agreement before you connect.
</details>

<details>
<summary><b>Why do I have to sign in again?</b></summary>

UB and Top Hat end sign-ins after a while. You'll get an alert, and reminders already set keep working. Your calendar link keeps updating deadlines in the meantime.
</details>

<details>
<summary><b>A deadline is missing. Why?</b></summary>

The app can only show dates your instructor entered. If a date is only mentioned in class or in an announcement, tap **Add deadline**. Work with no date is under a line such as **Show 3 with no due date**.
</details>

<details>
<summary><b>Why did I get an alert for an announcement I'd already read?</b></summary>

Your professor changed it. Open it in **Updates** to see what's different. Changes to spacing alone don't set off an alert.
</details>

<details>
<summary><b>Why is a deadline shown at a different time?</b></summary>

Times follow your phone's time zone. An 11:59 PM Buffalo deadline shows as 8:59 PM on a phone set to Pacific time.
</details>

## Building from source

```bash
git clone https://github.com/akshaysnka/Heads-Up.git
cd Heads-Up/HeadsUp
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

See the **[development guide](docs/DEVELOPMENT.md)** for requirements, project layout,
tests and the release process.

## Feedback

Found a bug or have an idea? [Open an issue](https://github.com/akshaysnka/Heads-Up/issues).
Bugs fixed so far are in the [bug reports](BUG-REPORTS.md).

## License

Released under the [MIT License](LICENSE). © 2026 Akshay
