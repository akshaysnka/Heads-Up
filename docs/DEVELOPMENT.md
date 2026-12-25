# Development guide

## Requirements

- JDK 17 or newer (a full JDK, not just a runtime). Android Studio's own works: `export JAVA_HOME=/opt/android-studio/jbr`
- Android SDK with platform 37.1. Set `ANDROID_HOME`, or add `sdk.dir=/path/to/Android/Sdk` to `HeadsUp/local.properties`
- Python 3, only for the test server

Run all commands from `HeadsUp/`.

## Layout

| Path | Contents |
|---|---|
| `app/src/main/java/com/headsup/app/core` | Logic with no Android screens or network: reminders, change detection, calendar parsing, merging duplicates |
| `.../source` | Reads UB Learns, the calendar link and Top Hat |
| `.../data` | Database, settings and encrypted sign-in sessions |
| `.../alert` | Notifications and the one alarm set for the next event |
| `.../sync` | Hourly check |
| `.../ui` | Screens |
| `app/src/debug` | Test controls. Not in release builds |
| `testserver/server.py` | Fake UB Learns and Top Hat |

The reasoning is in the [design](superpowers/specs/2026-12-24-heads-up-design.md).

## Tests

```bash
./gradlew testDebugUnitTest
```

To try the app without a real account, run the debug build against the fake server. It installs as a separate app, **Heads Up (test)**.

```bash
python3 testserver/server.py &
adb reverse tcp:8787 tcp:8787
./gradlew installDebug
adb shell am broadcast -n com.headsup.student.debug/com.headsup.app.DebugReceiver --es server http://localhost:8787/
adb shell am broadcast -n com.headsup.student.debug/com.headsup.app.DebugReceiver --es connect UB_LEARNS,TOP_HAT --ez sync true
```

Add `--el now <milliseconds>` to shift the app's clock, or `--ez realtime true` to put it back.

Never put real course data, join codes, calendar links or session values in tests.

## Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run the tests, then `./gradlew assembleRelease`.
3. Commit, and tag the commit with the version, such as `1.3`.
4. Publish `app/build/outputs/apk/release/app-release.apk` as **HeadsUp.apk**. Keep that name, because the README's download link depends on it.

```bash
git tag -a 1.3 -m "Heads Up 1.3" && git push origin main 1.3
gh release create 1.3 HeadsUp.apk --title "Heads Up 1.3" --notes-file notes.md --latest
```

Releases are signed with the maintainer's local debug key (`~/.android/debug.keystore`). Android only accepts updates signed with the same key, so back that file up and never commit it. An app you build yourself can't update a published one, or the reverse.
