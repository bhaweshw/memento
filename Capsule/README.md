# Capsule Android

Capsule 0.1 is an offline Android app for setting a daily focus target, tracking work against a personal weekly best, and starting the next small target. The app stores its data locally in Room.

## Run

Open this folder in an Android Studio version that supports Android Gradle Plugin 8.11. Use JDK 17 and install Android SDK Platform 36. Select an emulator or connected Android 8.0+ device and run the **app** configuration.

From this folder on Windows:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The default build writes a debug APK under `app/build/outputs/apk/debug/`.

## Try the first build

1. Set your first-week focus target, work window, and rest days.
2. Open **Goals**, add a goal, and attach a small target. Use **High stakes** to put urgent work first.
3. Start a countdown from **Today** or use the open timer in **Focus**. Pause, resume, then finish and record the outcome.
4. Open **Insights** to compare expected and confirmed focus. A workday qualifies for the quality streak after the minimum is reached and a session records meaningful progress.
5. Long-press the Android home screen and open its widget picker. Add **Capsule Focus Timer**, **Daily Capsule**, or **Capsule Next Action**.

The 90% marker uses the best tracked, eligible workday earlier in the current week, then falls back to the most recent tracked week. The first-week target covers the initial setup. Saved targets stay stable across the day. In this build, plans support one same-day work window. Countdown widgets show the planned end time while the app shows an advancing countdown. Open timers can tick in the widget itself.

## Implementation map

| Code | Responsibility |
| --- | --- |
| `domain/FocusRules.kt` | Weekly target, pace, quality streak, monotonic timer math, and calendar-day splits |
| `data/CapsuleDatabase.kt` | Room entities, queries, and session, task, and settings persistence |
| `data/CapsuleRepository.kt` | Atomic local timer commands, day snapshots, and task outcomes |
| `MainActivity.kt` and `ui/` | Compose screens, lifecycle, and shared app state |
| `widgets/CapsuleWidgets.kt` | Timer, Daily Capsule, and Next Action launcher widgets |

The next milestones in the development plan cover scheduled notifications, multiple work windows, re-entry coaching and richer forecasts, followed by sync, accounts, friends, rooms, and leaderboards. This build surfaces basic pace guidance in the app and Next Action widget.
