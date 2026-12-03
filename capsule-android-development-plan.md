# Capsule Android Development Plan

Capsule helps people see how today’s focused work compares with their own weekly best, notice a shortfall while there is still time to act, and start a small task that moves a real goal forward. The first release should deliver that entire loop offline. Add personalized forecasts and shared accountability on top of the same session data.

## 1. Product rules

- **The capsule is a daily work-time meter.** The full scale represents the reference best day. Mark 90% as the daily minimum and label both values in hours and minutes. Show live session time provisionally and confirm the counted time when the user finishes or reviews the session.
- **Freeze each day’s target.** At the start of a scheduled workday, take the highest eligible total from completed workdays in the current local week. If none exist, use the most recent completed week with an eligible day, then the user’s first-week target as a fallback. On an untracked first week the user sets the target directly. A personal best today can update tomorrow’s minimum. Store the reference, formula version, and any user adjustment so historical results remain explainable.
- **Separate weekly best from sustainable capacity.** Keep the requested weekly-best reference visible. Offer a lower, explicitly labeled target when a peak looks unusual relative to longer-term history or the user schedules a shorter day. Rest days are neutral for streaks and pause pace alerts. Preserve the original plan when a user edits today’s target so the edit is visible in the review.
- **Connect time to outcomes.** A big goal contains milestones and tasks. Tasks can carry a high-stakes label, deadline, estimate, and one or more small targets. A focus session can attach to a small target or task. A session outcome records meaningful progress while a task completion records the deliverable.
- **Compare the same part of comparable days.** A split schedule keeps its break. Recompute forecast and next action after a session change, work-hours edit, or goal update. Evaluate pace roughly hourly in planned work windows, with background delivery subject to Android scheduling.

Example with a **6 h weekly best**. The minimum is **5 h 24 m**. At 2 PM the expected total is 3 h 30 m and confirmed work is 2 h 50 m. The gap to pace is 40 m and the gap to the day’s target is 2 h 34 m. If 3 h of usable work time remain, suggest the next 25-minute high-stakes task and show what would still be needed afterward. If only 90 m remain, prioritize the deliverable and offer to revise today’s plan.

## 2. Android and backend architecture

| Layer | Proposed implementation |
| --- | --- |
| Android app | Kotlin, Jetpack Compose, Material 3, Navigation Compose, ViewModels with StateFlow, coroutines, and Hilt. Use feature modules for Today, Focus, Goals, Insights, and Social. Share the design system and timer commands across entry points. |
| Local data | Room is the app’s read source for the timer, goals, capsule, and widget snapshots. DataStore holds display preferences. A Room transaction stores each local change and a sync outbox record together. WorkManager sends pending changes with network constraints, retries, and backoff. [Android offline-first guidance](https://developer.android.com/topic/architecture/data-layer/offline-first) |
| Widgets | Jetpack Glance for compact and expanded snapshots. Use a dedicated RemoteViews Chronometer widget for the active timer where a ticking display is needed. Widget commands go through the same timer or task use cases as the app. [Glance updates](https://developer.android.com/develop/ui/compose/glance/glance-app-widget), [RemoteViews Chronometer](https://developer.android.com/reference/android/widget/RemoteViews#setChronometer(int,long,java.lang.String,boolean)) |
| API and identity | Start with a FastAPI modular monolith on Cloud Run and Firebase Auth. Verify the user token, then enforce resource ownership, friendship, room membership, blocks, and visibility in the API. Publish an OpenAPI contract for the Android client. |
| Storage and jobs | Managed PostgreSQL stores sessions, goals, authorization, and derived views. Commit an outbox event alongside each accepted write. A scheduled worker claims events, recalculates affected days, and updates insight and ranking snapshots. Use job keys and transactional claims so retries are safe. |
| Adaptive alerts | The server schedules eligible reminder candidates. Android rechecks them against local timer state, progress, and quiet hours before posting. Firebase Cloud Messaging can carry an expiring candidate ID or a refresh signal. The widget still surfaces cached reminders when push is delayed. [FCM Android delivery](https://firebase.google.com/docs/cloud-messaging/android-message-priority) |
| Social updates | Foreground screens fetch versioned room and friend snapshots. Add authenticated streaming presence only after validating demand. Presence expires unless refreshed explicitly. Widgets use cached aggregates and last-updated timestamps. |

**Ownership.** The device owns the running timer. PostgreSQL owns reconciled history, visibility, room membership, and leaderboard results. Kotlin computes the local pace and rules fallback. Python rebuilds canonical analytics and serves later models. Keep shared fixtures for rules such as target rounding, day boundaries, and eligibility so both sides agree.

**Core records.** `FocusSession` and `FocusSegment` capture UTC times, session state, timestamps used for attribution, task links, outcome, and revision. `WorkSchedule` stores the user’s time zone and planned windows. `DailyPlan` stores a frozen target and its reference. `DailyAggregate`, `InsightSnapshot`, and `ReminderCandidate` carry calculation version, timestamp, and reason codes. `Goal`, `Milestone`, and `Task` store deadlines and estimates. `Friendship`, `RoomMembership`, `ShareSettings`, and `LeaderboardEntry` govern social visibility.

| API | Behavior |
| --- | --- |
| `POST /v1/sync/events` and `GET /v1/sync?cursor=...` | Upload uniquely keyed changes and return confirmed revisions, rejected writes, incremental changes, and deletions. Snapshot refresh repairs invalid cursors. |
| `GET /v1/insights/today` and `GET /v1/goals/{id}/forecast` | Return estimates, reasons, confidence state, freshness, and suggested actions. Suggestions refer to valid task IDs or present an editable draft. |
| `GET /v1/social/progress` and `GET /v1/leaderboards/weekly` | Return only shared fields and permitted users. Scope rows by room or friend set and include computation time. |
| `POST /v1/reminders/{id}/actions` | Record open, snooze, dismiss, or completed action. Use the same stable reminder key across server and device. |

**Synchronization.** Assign client IDs to offline sessions and idempotency keys to writes. Send a base revision on edits and return a conflict for changes that overwrite newer data. Merge verified work intervals as a union to prevent double counting across devices. Keep original session records for review and assign each overlapping segment to one task for goal credit. Rebuild affected day and goal aggregates when a session is corrected or removed. Keep work dates stable with an explicit plan time zone for each day. Apply travel-related schedule changes prospectively. Use a fixed competition time zone per leaderboard season and a published cutoff for late sync.

## 3. Focus timer and launcher widgets

**Timer.** Support count-up and countdown, plus start, pause, resume, finish, and discard. Store accumulated active time, the running segment’s monotonic start, its wall-clock anchor, and the current boot marker. Use `SystemClock.elapsedRealtime()` within a boot and wall-clock anchors to assign segments to calendar days. Reconstruct the display after process death. After reboot or an ambiguous clock change, ask the user to confirm the uncertain interval. Use an atomic per-device session transition so rapid actions from multiple surfaces cannot open duplicate segments. Count down to zero, cap credited time at the chosen endpoint, and reconcile expiry on resume. Lock-screen controls and a requested end chime need a device-level spike. Evaluate Android notification permission and whether exact alarms or a foreground service fit the feature and Play policy. General coaching and widgets use best-effort background schedules. [Android timekeeping](https://developer.android.com/reference/android/os/SystemClock), [Alarm scheduling](https://developer.android.com/develop/background-work/services/alarms), [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)

| Widget | Compact and expanded behavior |
| --- | --- |
| **Focus Timer** | Start the selected small target or open the picker. When running, show elapsed or remaining time with Pause and Finish. Refresh on commands and state transitions. The launcher draws the ticking chronometer locally. |
| **Daily Capsule** | Show confirmed time, optional live time, the 90% marker, and target. Expanded view adds the pace gap and the next focus action. |
| **Reminders** | Show the highest-priority actionable reminder, due time, and Start or Snooze. Expired cards turn into a neutral state until refreshed. Expand to show the next deadline and scheduled focus block. |
| **Friends’ Progress** | Show a small set of selected friends’ shared capsule percentages, qualifying streaks, or status. Add a timestamp. Default to a privacy-friendly view with names and details optional. |
| **Goals and Tasks** | Show a high-stakes task, next milestone, and forecast status. Deep link to the relevant goal or start its small target. |
| **Streak and Rank** | Show the user’s streak and weekly room rank if participating. Expanded view can show the user’s neighborhood in the standings and the next qualifying action. |
| **Next Focus** | Show the next power hour or an optional restart session. Expanded view can include the sustainable capacity range and a recommended next action. Keep friction reasons inside the app. |

Use responsive layouts and persist each widget’s selection. Refresh local widgets immediately after a timer or task change. Refresh network-backed snapshots after a successful sync, when the app opens, or via best-effort background work. Periodic WorkManager has a 15-minute minimum interval and its execution can be deferred. Verify stale, empty, revoked-access, expired-login, offline, and compact-size states. Clear social widget caches on sign-out and on known permission changes, enforce a short expiry, and keep detailed personal data out of launcher snapshots. [Glance widget scheduling](https://developer.android.com/develop/ui/compose/glance/glance-app-widget), [WorkManager periods](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)

## 4. AI features and decision logic

Capture timestamps, schedule, planned duration, task category, deadline changes, reschedules, session outcomes, optional energy, and explicit reminder feedback. Distinguish observed zero work from incomplete logging. Version predictions and record only features available at decision time. Personal text and private task titles stay outside model training by default.

| Feature | First implementation | Personalization and fallback |
| --- | --- | --- |
| **Sustainable capacity score** | Show a focus-time range from eligible planned days over the last 28 days. Start with the median for typical effort and the 75th percentile for a sustainable stretch reference. Calculate the score as the percentage of observed scheduled days that reached the user’s sustainable floor. | Use comparable day types when there is enough data. Label the score provisional during cold start and show the manual schedule and weekly best. Log a suggested target change and require the user to apply it. |
| **Personal power-hour map** | Group sessions by local start hour and task category. Show completion or meaningful progress per session, alongside sample count and optional energy. Attribute worked minutes to the actual hourly bins for the separate hour-by-hour trend. | Shrink sparse estimates toward the user’s overall rate. Recommend high-stakes work in strong available windows. Show “still learning” for sparse hours and give the user’s chosen schedule precedence. |
| **Finish-risk prediction** | Compare confirmed time with expected cumulative work, then estimate the focus time still available within today’s planned windows. Show On track, At risk, or Unlikely today with the main reason and a task that fits. Build initial pace from how planned minutes are distributed across the day. | Learn the cumulative progress curve from comparable days and scale it to today’s schedule. Later fit a calibrated model using pace gap, observed start patterns, remaining windows, and recent completion pace. Show probabilities after they pass calibration checks. |
| **Procrastination and friction detector** | Flag a possible blocker after repeated deferrals, repeated early stops, or a high-stakes task remaining untouched across planned work windows. Ask what is in the way and offer to split, reschedule, request input, or switch tasks. | Rank suggestions using the user’s reported blocker and previous actions. Exclude intentionally deferred tasks and user-declared waits. Treat missing logs as uncertainty and show the pattern that led to the suggestion. |
| **Goal health forecast** | Estimate remaining effort from incomplete milestone tasks. Compare it with the focus time actually available to the goal before its deadline, after accounting for other commitments. Show the projected finish range and the next milestone at risk. | Replace generic estimates with the user’s historical task durations by category when available. Surface missing estimates as a separate state. Offer a smaller scope, a new focus block, or a revised deadline. |
| **Quality-based streak** | Award one qualifying day for the saved focus commitment plus at least one meaningful recorded outcome, such as a completed small target or a concrete milestone step. Pause the streak on scheduled rest days. | Derive streaks from reconciled records and show why a day qualifies. Session outcomes are user-reported evidence. Keep scoring deterministic and visible. |
| **Re-entry mode** | After a missed planned day or an extended gap, offer an editable 15–30 minute restart session tied to the highest useful priority. Preserve prior streak history and propose the next two work blocks. | Learn which restart durations and recommendations users finish. Show re-entry as an optional plan and let users resume their usual schedule immediately. |

**Reminder decision.** Start with a configurable pace trigger such as a 20-minute gap after the first scheduled work block. Before accounts launch, evaluate on-device on app resume, timer or task changes, and a best-effort work-window job. After accounts launch, server-side candidates use the same local eligibility check. Check that the gap is actionable, the data is fresh, and a suitable block remains. Prioritize a near-deadline task over a generic pace nudge. Suppress during an active session, planned break, rest period, snooze, or quiet hours. Use a daily cap and cooldown, and expire each candidate when its suggested action ceases to be useful. If the data is stale, update the in-app status when available. The recommended action should fit the window and show the task, duration, and reason.

**Training and evaluation.** Start with transparent rules and replay them on consented beta data. For daily risk, label whether the frozen target was missed using reconciled history. Split evaluation chronologically and hold out users to test cold start. Compare to the rules baseline on alert precision, forecast calibration, warning lead time, and false alerts. For goals, measure date error and forecast interval coverage. For friction, measure user-confirmed relevance and whether the task subsequently starts. Deploy candidate models behind feature flags in shadow mode first, with a rollback to the rules. An optional language model may suggest editable milestones or reminders from user-selected text. Use validated structured responses and keep all credit, rank, and alert timing in application logic.

## 5. Matiks-inspired UI and UX

Borrow the quick-start energy, visible streaks, and friendly competition of Matiks. Give Capsule its own visual identity using dark ink surfaces, warm coral for the primary action, soft lime for target reached, and a vertical capsule with a labeled minimum line. Use large timer numerals, compact game-style cards, and brief optional celebrations. Start from a 16 dp screen margin and 48 dp touch targets, with room for large text to reflow. Support light mode, screen readers, reduced motion, and progress labels that work without color. [Matiks Android listing](https://play.google.com/store/apps/details?id=com.matiks.app)

```text
 TODAY                          FOCUS
 ┌─────────────────────────┐    ┌─────────────────────────┐
 │ Today       4-day streak│    │ High stakes       25 min│
 │                         │    │ Draft the proposal     │
 │  ▕ ▏  6 h weekly best   │    │                         │
 │  ▕─▏  5 h 24 m minimum  │    │          24:18          │
 │  ▕█▏  2 h 50 m logged   │    │                         │
 │                         │    │     Pause     Finish    │
 │  40 m behind pace       │    │                         │
 │  Draft the proposal     │    │ Outcome after finishing │
 │      Start 25 min       │    │ Progress · Done · Blocked│
 └─────────────────────────┘    └─────────────────────────┘
```

| Screen | Main decisions and actions |
| --- | --- |
| **Onboarding** | Choose work windows and rest days, enter an initial focus target, add a goal, and start a short first session. Ask for notifications when the user enables reminders. Offer widgets after their first useful session. |
| **Today** | See the capsule, 90% line, pace status, and one recommended action. Tap the target to see how it was calculated. Keep weekly rank secondary to today’s work. |
| **Focus** | Show one task, the timer, Pause and Finish, then a short outcome check. Maintain access to the running timer while browsing other tabs. |
| **Goals** | Group big goals, milestones, high-stakes tasks, and small targets. Show the next deadline and forecast, with an editable recovery action. |
| **Insights** | Show today’s actual versus expected progress, a weekly capacity range, the hour map, and explanations for suggestions. Let the user correct a session or adjust availability. |
| **Social** | Show friends, room cards, recent shared progress, and weekly rankings. Join a shared focus block with an optional status and task label. Make the audience for each shared field visible. |

Bottom navigation uses **Today, Goals, Insights, and Social**. Focus opens from one-tap actions, with a persistent timer control while active. Design explicit empty, learning, rest-day, stale, and permission-off states. After a miss, Today gives the user a restart action alongside the normal capsule.

## 6. Social progress, scoring, and privacy

Sharing is private by default. Let a user share capsule completion percentage, current status, and streak selectively with friends, a room, or an opt-in public profile. Allow generic work labels and keep goal details, raw schedules, task notes, and model reasons private unless the owner explicitly shares a supported field. Provide unfriend, leave, block, and report actions. Recheck authorization on every social read and invalidate snapshots when the device learns of a revocation.

Start with room and friend leaderboards. Award one point per qualifying day, cap credit at one point on each competition day, and share the rank on ties. Rank users within the same time-zone season cutoff. Define how late offline data can update that season and show scores as provisional until the cutoff. Preserve qualifying streaks separately from rank. Room status is explicit and expires, and leaderboard rows are reconciled server-side. Work duration beyond the target earns no extra ranking point.

Use TLS, secret management, database backups, scoped credentials, API rate limiting, and access-control tests for every social endpoint. Send opaque push identifiers and redact task content and identity tokens from logs. Provide account export and deletion, including a path to remove social views and recompute affected standings. Keep personally identifying logs out of product analytics.

## 7. Build sequence and release gates

| Order | Deliverable | Exit gate |
| --- | --- | --- |
| **A. Core Android** | Timer state machine, sessions, goal hierarchy, Today and Focus screens, Room, work schedule, 90% target, Timer and Capsule widgets. | Timer works offline. Process loss, screen lock, pause and resume, countdown expiry, and midnight attribution behave consistently. Today and the widget agree. |
| **B. Coaching** | Pace and finish-risk rules, Reminder and Goals widgets, reminder preferences, basic forecasts, quality streaks, and re-entry. | A reminder explains its reason, offers a feasible action, deduplicates, and respects the schedule, notification settings, and expiry. |
| **C. Accounts and social** | Sync, identity, friends and rooms, progress sharing, ranking, and social widgets. | Offline edits sync safely, overlapping sessions count once, blocked users cannot retrieve shared data, and stale widgets display their update state. |
| **D. Personalization** | Capacity score, power-hour map, friction handling, historical goal estimates, and model evaluation. | Personal suggestions show supporting data and a reason. Evaluate forecast candidates against rules before a gradual release. |
| **E. Android release** | Signed App Bundle, internal and closed testing, staged rollout, crash and performance dashboards, backup restore drill, and rollback flags. | Verify current Play target API and permissions, device compatibility, accessibility, battery impact, and privacy controls. [Google Play target API requirements](https://developer.android.com/google/play/requirements/target-sdk) |

Run Kotlin clock and scoring tests with injected clocks, Room migration and offline sync tests, Compose accessibility checks, API authorization and idempotency tests, and Python replay tests on shared scoring fixtures. Cover time-zone changes, daylight saving, overlapping sessions from two devices, missing logs, launcher resizing, reboot, Doze, denied notifications, and delayed push on real devices. Start with separate staging and production environments. CI runs lint, builds, migrations, and contract checks before publishing to Play testing.

Measure the share of planned workdays with a meaningful goal outcome, whether a reminder led to its suggested action, forecast error, timer discrepancies, widget freshness, mute and dismissal rates, and session recovery failures. Assign separate dashboards for timer integrity, reminder delivery, analytics quality, and social access. Use beta results to tune the suggested thresholds and model gates.

## Architecture diagram verification

The standalone architecture diagram passed all 9 Archify checks with zero errors and warnings. Browser containment passed at four desktop sizes. Both themes were visually reviewed at the smallest and largest tested sizes after one visual correction round.

| Verification field | Value |
| --- | --- |
| Specification SHA-256 | `6acad880c07d0b788dc660f70a1d4dbc58cbe4fff72713219b9a932a8872e0cd` |
| HTML SHA-256 | `858962357773fbee29b6ad533d911fe69018cdf07819ad2b637d96afad05aace` |
