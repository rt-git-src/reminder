# Reminder — Implementation Spec

> **2026-12-05 review follow-up:** The accepted privacy, backup resource limits,
> revision ownership, mutation/error handling and platform-lifetime refinements
> are recorded in [REFACTORING.md](REFACTORING.md). Those decisions supersede any
> conflicting behavior in the original implementation specification below.

You are the coder. This document is the single source of truth for building the **Reminder** app from an empty folder into a working Kotlin Multiplatform (Android + iOS) project that opens in Android Studio.

Read the whole spec once before writing any code. Then work milestone by milestone (§15). Do not skip the pre-flight checks (§1).

When this spec and the UI reference images disagree, **the spec wins on behaviour, the images win on visual style**.
When something is not covered here, choose the simplest solution that keeps the module rules (§4) intact, and list the decision in the final report (§16).

---

## 0. Summary

- App name: **Reminder**. Android application id / base package: **`com.github.rtgitsrc.reminder`**.
- Platforms: Android (minSdk 26, target/compile = latest stable SDK) and iOS (deployment target 17.0; AlarmKit used on iOS 26+).
- A single list of reminders, sorted by time and grouped by day.
- Three alert levels: **Normal**, **Important**, **Urgent**.
- Repeating reminders (every N days / weeks on weekdays / months / years / hours).
- **Repeats require acknowledgment:** a series alerts for its current occurrence only. It stays Pending indefinitely until the user presses **Repeat**, which advances it to the next future cycle. Missing a cycle prevents later alerts until Repeat is pressed. No extra editor hint is required.
- Delivery is best-effort. Rescheduling rebuilds future alerts; past reminders remain visible in the Pending group without catch-up or summary notifications. It does not track per-occurrence delivery. An individual delayed alert may be lost, and clock changes can cause duplicate delivery.
- Backup to and restore from a YAML file chosen by the user.
- Visual style: battery-friendly "liquid glass". Light and dark themes follow the system.
- Settings offers curated pastel-like accent colour presets, applied immediately throughout the shared UI. No custom colour picker.

### Non-goals (v1)
Do not build: cloud sync, accounts, widgets, a Wear OS or watchOS app, localization beyond English, history of past occurrences, reminder categories or tags, search, an in-app theme switch, or format versioning of backups.

---

## 1. Pre-flight checks (do these first, before any code)

### 1.1 UI references — hard stop
The folder `ui-references/` next to this file must contain **all** of these files:

```
ui-references/
  main-list-light.png        main-list-dark.png
  edit-reminder-light.png    edit-reminder-dark.png
  repeat-picker-light.png    repeat-picker-dark.png
  settings-light.png         settings-dark.png
  alarm-screen-light.png     alarm-screen-dark.png
  empty-state-light.png      empty-state-dark.png
```

If **any** file is missing: **stop**. Do not scaffold anything. Reply with the list of missing files and nothing else.
If all files exist, open and study every image before starting M3.
The Settings references must include the Theme colour preset selector. Reference colours illustrate the default preset; runtime colour selection uses §11.3 while retaining the reference layout and glass style.

### 1.2 Environment
- Check for an Android SDK and JDK 17+ (needed for Gradle builds).
- Check whether Xcode is installed (`xcodebuild -version`).
  - If it is installed, the iOS build is part of every milestone's verification.
  - If it is not, write the iOS code anyway, skip the iOS build steps, and mark every iOS item as **unverified** in the final report. Do **not** use xtool, Kotlin klib cross-compilation flags, or any other workaround.

---

## 2. Glossary

| Term | Meaning |
|---|---|
| Reminder | One stored record. A one-off reminder, or a repeating series stored as a single row. |
| One-off | A reminder without a repeat rule. |
| Repeating | A reminder with a repeat rule. |
| Occurrence / cycle | One firing time of a repeating reminder. Only the current one is stored (`scheduledAt`). |
| Effective time | `snoozedUntil ?: scheduledAt`. This is the time the reminder fires, sorts and groups by. |
| Pending | Not finished, and the effective time is ≤ now. |
| Upcoming | Not finished, and the effective time is > now. |
| Finished | Struck out (`finished = true`). |
| Level | Normal / Important / Urgent. Stored per reminder. |
| Capability-based level | The level selected before scheduling from available platform capabilities and permissions (§9.4). |
| Scheduling result | Registered level/mechanism, fallback used, or unscheduled with a reason (§9.4). |

---

## 3. Tech stack

Use the **latest stable, mutually compatible** versions available when you start M0, and record them all in `gradle/libs.versions.toml`. Do not use alpha or beta artifacts unless a library has no stable KMP release; if you have to, list it in the final report.

| Concern | Choice |
|---|---|
| Language | Kotlin (K2) |
| Async | kotlinx.coroutines + Flow |
| UI | Compose Multiplatform (JetBrains), Material 3 as the base, custom glass components on top |
| Navigation | JetBrains Compose Multiplatform navigation (`org.jetbrains.androidx.navigation:navigation-compose`), type-safe `@Serializable` routes |
| ViewModel / lifecycle | JetBrains multiplatform `lifecycle-viewmodel-compose` |
| DI | Koin (`koin-core`, `koin-compose`, `koin-compose-viewmodel`, `koin-android`) |
| DB | Room KMP + KSP + `androidx.sqlite:sqlite-bundled` (`BundledSQLiteDriver`) |
| Date/time | kotlinx-datetime. Use `kotlin.time.Instant` / `kotlin.time.Clock` or the kotlinx-datetime equivalents, whichever the chosen versions expect. |
| Serialization | kotlinx.serialization |
| YAML | kaml (`com.charleskorn.kaml:kaml`) |
| Resources/strings | Compose Multiplatform resources (`composeResources/values/strings.xml`) |
| Tests | `kotlin.test`, `kotlinx-coroutines-test` |

Forbidden: Decompose, Hilt/Dagger, RxJava, SQLDelight, WorkManager (for reminders), Haze or any other live backdrop-blur library, xtool.

Follow the current official KMP project structure (the one the JetBrains KMP wizard generates for the versions you use). If the AGP version requires the `com.android.kotlin.multiplatform.library` plugin for KMP library modules, use it.

---

## 4. Project structure and module rules

```
reminder/                       ← this folder (SPEC.md lives here)
  SPEC.md
  ui-references/
  settings.gradle.kts
  build.gradle.kts
  gradle/libs.versions.toml
  gradle/wrapper/…              ← include the Gradle wrapper
  .gitignore                    ← standard Android/KMP/Xcode ignores, incl. local.properties
  domain/                       ← :domain
  data/                         ← :data
  platform/                     ← :platform
  ui/                           ← :ui
  composeApp/                   ← :composeApp (shared composition and iOS framework)
  androidApp/                   ← :androidApp (Android application entry point)
  iosApp/                       ← Xcode project (Swift shell)
```

### 4.1 Dependency graph (enforced)

```
:domain     → (nothing but kotlinx-coroutines-core, kotlinx-datetime)
:data       → :domain
:platform   → :domain
:ui         → :domain
:composeApp → :domain, :data, :platform, :ui
:androidApp → :composeApp (plus direct dependencies needed for entry-point wiring)
iosApp      → ComposeApp.framework (built from :composeApp)
```

- `:ui` **must not** depend on `:data` or `:platform`, and `:data` and `:platform` must not depend on each other. They talk only through interfaces declared in `:domain`.
- All `:domain` production source code lives in **commonMain**, with tests in `commonTest`. Configure the platform targets needed by its consumers and host tests. It has no Android, iOS, Room, Koin, or Compose imports.
- `:androidApp` uses the Android application plugin and owns `MainActivity`, `AlarmActivity`, application startup and the application manifest. `:composeApp` is a KMP library using the Android-KMP library plugin for AGP 9+. Keep Android entry points separate from the shared framework module.
- Each of `:data`, `:platform`, `:ui` exposes one Koin module (`dataModule`, `platformModule`, `uiModule`). `:composeApp` defines `appModule` (use cases, clock) and starts Koin with all four.
- `:composeApp` builds the iOS framework **`ComposeApp`** and **exports** `:platform` (declare it with `api(...)` and `export(...)`), so Swift can see the bridge interfaces from §9.3.

### 4.2 Package layout
Base package `com.github.rtgitsrc.reminder`, plus a module suffix: `.domain`, `.data`, `.platform`, `.ui`, `.app`.
Within modules, use packages by feature or concept (for example `ui.list`, `ui.editor`, `ui.repeat`, `ui.settings`, `ui.alarm`, `ui.theme`, `ui.glass`).

### 4.3 Code rules
- Clean architecture and clean code are the default. You may **bypass them for simplicity** (for example a ViewModel calling a repository directly for a trivial read) only if it creates no circular or cross-layer dependencies and does not make the next feature harder. Never violate §4.1.
- A single `ReminderActions` class holds the business rules (§7), with clearly named methods for each action. Do not create a separate class for each trivial action.
- Platform-specific code uses `expect`/`actual` or interfaces injected through Koin. Prefer interfaces.
- No global mutable state, and no `GlobalScope`. Android receivers use `goAsync()` plus a scope that is cancelled once the work is done.
- All user-facing strings go in string resources. Notification texts are resources too (Compose resources in `:platform`, or Android `res/values/strings.xml` plus iOS-side strings; your choice, but be consistent).
- Inject the clock and time zone (`Clock`, `TimeZoneProvider`) everywhere time is read, so tests can control them.

---

## 5. Domain model (`:domain`)

```kotlin
data class Reminder(
    val id: String,                  // UUID string
    val title: String,               // may be "" (restored data); UI shows "(No title)"
    val notes: String,               // "" if none
    val scheduledAt: Instant,        // the current occurrence's original time (absolute moment)
    val timeZone: TimeZone,          // recurrence zone; preserved on non-scheduling edits
    val snoozedUntil: Instant?,      // one-off only; cleared on scheduling edit/finish
    val level: Level,
    val repeat: RepeatRule?,         // null = one-off
    val finished: Boolean,
    val finishedAt: Instant?,
    val updatedAt: Instant,          // bumped on every user-visible change
    val revision: String,            // device-local UUID token; replaced on each mutation
)

enum class Level { NORMAL, IMPORTANT, URGENT }

data class RepeatRule(
    val unit: RepeatUnit,            // HOURS, DAYS, WEEKS, MONTHS, YEARS
    val interval: Int,               // N ≥ 1 (default 1)
    val localTime: LocalTime,        // wall-clock time in `timeZone`; ignored for HOURS
    val weekdays: Set<DayOfWeek>,    // WEEKS only; non-empty
    val dayOfMonth: Int?,            // MONTHS only; 1..31
    val monthDay: Pair<Month, Int>?, // YEARS only (month, day)
    val until: LocalDate?,           // inclusive end date in `timeZone`; null = never ends
)
```

Use a sealed hierarchy instead of nullable fields if you prefer. The behaviour must stay the same.

Derived state (never stored):
```kotlin
val Reminder.effectiveTime get() = snoozedUntil ?: scheduledAt
fun Reminder.isPending(now: Instant) = !finished && effectiveTime <= now
```

### Interfaces declared in `:domain`
- `ReminderRepository`: reads (`observeAll()`, `get(id)`, `getAll()`); atomic `insert`; `mutate(id, expectedRevision, transform)` that checks the revision and applies a pure domain transformation or deletion inside one transaction; atomic `deleteFinished`; and `merge(imported)` that compares timestamps and writes inside one transaction. Return a small applied/stale/missing result and merge counts. `ReminderActions` supplies the business transformations; transaction bodies never perform platform scheduling. UI edits also supply their loaded revision to avoid silently overwriting concurrent changes.
- `ReminderScheduler`: `reconcile(): ReconciliationResult`, with no reminder snapshot argument. Inject `ReminderRepository`, serialize reconciliation, read current committed data, and replace/cancel registrations idempotently. Results identify each reminder/revision and its scheduling outcome (§9.4). Cancellation and individual platform registration calls are implementation details, not UI mutation APIs.
- `PermissionChecker`: `canPostNotifications()`, `canScheduleExact()`, `canUseFullScreenAlarm()`, `canUseUrgentAlarm()`. The names are a suggestion.
- `BackupCodec`: `encode(list): String`, `decode(text): BackupDecodeResult` (§10).
- `BackupFileStore`: `write(handle, text)`, `read(handle): String`. `handle` is an opaque value produced by the UI file picker.
- `SettingsStore`: `defaultLevel: Flow<Level>`, `setDefaultLevel(level)`, `themeColour: Flow<ThemeColour>`, `setThemeColour(colour)`. `ThemeColour` is a simple preset identifier enum (§11.3), with no Compose colour types in `:domain`. Implement settings in `:data` with a single-row Room table (no extra DataStore dependency).
- `Clock`, `TimeZoneProvider`.

Normalize persisted instants to milliseconds and recurrence `localTime` to whole minutes. Apply the same normalization on editor save and backup import; round-trip equality compares normalized portable fields, excluding `revision`.

---

## 6. Repeat calculation (`:domain`, fully unit-tested)

`fun nextOccurrence(rule, zone, current: Instant, after: Instant): Instant?`
returns the first occurrence of the series that is **strictly after** `after`, starting from the occurrence `current`. It returns `null` if that occurrence would fall after `rule.until` (compared as `LocalDate` in `zone`).

Rules:
- **HOURS**: `current + k × N hours` for the smallest k ≥ 1 that gives a time > `after`. Use arithmetic, not a loop (gaps can be years).
- **DAYS**: the local date steps by N days from the local date of `current`, at `localTime`.
- **WEEKS**: the valid weeks are those whose distance from the week of `current` (ISO weeks, Monday start) is a multiple of N. Within a valid week, use every weekday in `weekdays`, in order, at `localTime`.
- **MONTHS**: step by N months. Use day `dayOfMonth`; if the month is shorter, use its last day. The stored `dayOfMonth` never changes, so 31 → Apr 30 → May 31.
- **YEARS**: step by N years on `monthDay`. Feb 29 becomes Feb 28 in non-leap years.
- Calendar units (DAYS/WEEKS/MONTHS/YEARS) are computed in `zone`, which keeps `localTime` the same across DST changes. If `localTime` does not exist on that day (DST gap), use the kotlinx-datetime default resolution (shift forward).
- For a duplicated wall time during a DST overlap, choose the earlier instant.
- Always skip occurrences ≤ `after`. This is how missed cycles get skipped (§7.3 "Repeat").

Creating a repeating reminder or explicitly changing its scheduling fields (date, time or repeat settings):
- WEEKS: if the chosen date's weekday is not in `weekdays`, move `scheduledAt` forward to the first selected weekday on or after the chosen date, at the same time. The editor shows the adjusted date as a hint before saving.
- On creation or explicit date/repeat-type changes, MONTHS uses `dayOfMonth` = day of the chosen date; YEARS uses `monthDay` = month and day of the chosen date. Otherwise preserve the anchors as described below.
- On creation, `localTime` = the chosen time and `timeZone` = the device's current zone. On edits, update them only according to the scheduling-field rules below.
- `until`, if set, must be ≥ the adjusted first occurrence's local date, including the weekly adjustment above. Otherwise saving is disabled and the editor shows an inline error.

On edits to title, notes or level only, preserve `scheduledAt`, `timeZone`, `snoozedUntil` and the complete repeat rule. Never reconstruct a monthly day-31 anchor from a clamped February occurrence, or change its zone merely because the user is travelling. Opening/closing the repeat picker without changing values is not a scheduling edit. For scheduling edits, clear the snooze and recompute only affected rule fields: an explicit date change/new repeat type may establish a new day/month anchor; changing only interval, weekdays or end date preserves existing anchors. Saving still reopens a finished reminder (§7.3).

When date, time or repeat type changes, rebuild the first occurrence from the editor's selected date/time in the device's current zone and set calendar-repeat `localTime` to that selected time. Interval-, weekday- or end-date-only changes preserve the stored zone and repeat wall time. Apply the weekly weekday adjustment afterward, in the resulting schedule zone, then validate `until` against the adjusted occurrence.

---

## 7. Behaviour

### 7.1 States
A reminder is **Upcoming**, **Pending**, or **Finished** (§2). The state is derived from time, so no background job is needed to "move" reminders to Pending.

- A reminder becomes Pending **the moment its effective time passes**, whether or not a notification was shown.
- A Pending reminder does not schedule another alert. An already-registered delayed first alert can still arrive until reconciliation cancels it. The Pending list group is the catch-up mechanism; there is no summary notification, exactly-once delivery guarantee or persisted delivery history.

### 7.2 Time model
- `scheduledAt` and `snoozedUntil` are **absolute moments**. A one-off set for 09:00 in Berlin fires at 08:00 after moving to London.
- Calendar repeats are calculated in the stored `timeZone` (§6).
- All displayed times and day groups use the **device's current** time zone.

### 7.3 User actions (exact semantics)

| Action | Allowed on | Effect |
|---|---|---|
| **Create** | n/a | New UUID. `scheduledAt` = chosen moment, `timeZone` = device zone, level = chosen level (pre-filled from the Settings default), `finished = false`. Schedule it. |
| **Edit** (save in editor) | any | Apply changed fields, preserving schedule/anchors/snooze on non-scheduling edits (§6). Set `finished = false` and `finishedAt = null`, bump `updatedAt`, reconcile. Saving always reopens a finished reminder, even if its fields were unchanged. Use the saved date/time rather than automatically advancing a repeat. A time in the past is allowed (it becomes Pending immediately; the editor shows the hint "This time is in the past"). |
| **Done** | one-off | `finished = true`, `finishedAt = now`, clear `snoozedUntil`, cancel all scheduled work, dismiss the notification and alarm. |
| **In 1 hour** | one-off only | `snoozedUntil = now + 1 h`. Reschedule and dismiss the current notification and alarm. |
| **Tomorrow** | one-off only | `snoozedUntil = scheduledAt + 1 calendar day` (in `timeZone`, same wall time). If that is ≤ now, use **tomorrow's date relative to now** at the wall time of `scheduledAt`. Reschedule and dismiss. |
| **Repeat** | repeating only | `scheduledAt = nextOccurrence(rule, zone, scheduledAt, after = now)`. If the result is `null` (past `until`), set the reminder to Finished instead. Clear `snoozedUntil`, reschedule, dismiss. |
| **Check (strike out)** | any, via the list-row checkbox | `finished = true`, `finishedAt = now`, cancel **all** current and future work (alarms, notifications, ringing). For a repeating reminder this ends the series. |
| **Uncheck** | finished | One-off: clear `finished`/`finishedAt` and keep its time (past times become Pending without an alert). Repeating: retain the current occurrence if it is future and within `until`; otherwise calculate the next valid future occurrence. If none exists, leave the record unchanged and Finished and show "This series has ended. Edit its schedule to reopen it." Otherwise clear `finished`/`finishedAt` and reconcile. |
| **Delete** | any, via swipe or the editor | Confirmation dialog first. Then cancel all work and delete the row. |
| **Delete all finished** | Finished group header | Confirmation dialog ("Delete N finished reminders?"), then delete all of them. |

Postponing a repeating reminder is **not possible** anywhere (notification, alarm screen, or app).
Every transition from unfinished to Finished (Done, Check, or Repeat with no remaining occurrence) sets `finished = true`, `finishedAt = now`, and `snoozedUntil = null`.

Applied user actions set `updatedAt = now`. Restore inserts and replacements preserve the decoded `updatedAt`. Every inserted or changed record receives a fresh local revision; rejected/no-op actions leave both timestamp and revision unchanged.

### Atomic changes and callback identity
- Every mutation replaces the device-local `revision` token. It is not delivery bookkeeping and is not exported in backups. Inserts and accepted backup replacements receive a fresh token.
- Alarm callbacks, notification actions and AlarmKit App Intents carry the reminder ID and expected revision; urgent timeouts also carry a firing token. Notification and AlarmKit mutation callbacks reject deleted, finished or stale records. Editor and list actions use the action-specific eligibility rules in §7.3, including Edit, Uncheck and Delete on finished records. All record-specific mutations check the expected revision and consume it atomically with an accepted change, so duplicate Repeat actions cannot skip cycles. Fire callbacks check current state but do not consume the revision: without delivery bookkeeping, duplicate fire delivery is not guaranteed to be suppressed. Timeouts act only on their matching active session, without changing reminder state.
- Repository interfaces must support atomic conditional read-modify-write actions and atomic merge comparisons, implemented with Room transactions in `:data`. Do not implement these as separate public get/upsert calls. Serialize scheduler reconciliation and read current committed state rather than scheduling an old snapshot from an earlier action.
- Commit first, then reconcile platform work. If platform scheduling fails, retain the saved reminder, expose the failure, and retry reconciliation on the next lifecycle event. No durable delivery ledger or retry service is required.

### 7.4 Where each action appears

| Surface | One-off | Repeating |
|---|---|---|
| Notification buttons | Done · In 1 hour · Tomorrow | Repeat |
| Android urgent alarm screen | Done · In 1 hour · Tomorrow (large) | Repeat (large) |
| iOS AlarmKit alarm (26+) | Stop + secondary "In 1 hour" | Stop + secondary "Repeat" |
| List row | checkbox | checkbox + a small **Repeat** button shown **only while Pending** |
| Editor | all fields + Delete | all fields + Delete |

- Tapping a notification body opens the app on that reminder's **editor**.
- Swiping a notification away, or pressing Stop on an AlarmKit alarm, changes nothing. The reminder simply stays Pending.

---

## 8. Main list

### 8.1 Groups, top to bottom

1. **Pending**: all Pending reminders, sorted by effective time ascending (oldest first).
2. **Today**: Upcoming reminders whose effective time falls on today's date.
3. **Tomorrow**
4. **Weekday name** (for example "Wednesday"): dates 2–6 days after today.
5. **Date** (for example "Mon, 14 Dec"): dates 7 or more days after today. Add the year ("Mon, 14 Dec 2027") only if it differs from the current year.
6. **Finished**: all finished reminders in **one group**, sorted by `finishedAt` descending (newest first), each item crossed out. The header has a **"Delete all finished"** button.

Within groups 2–5, sort by effective time ascending; break ties by title, then by id.
Empty groups are not shown. If there are no reminders at all, show the **empty state** screen (reference `empty-state-*`).

Implementation: `:domain` returns a list of groups, each with a label model, and the UI formats it with the device locale:
```kotlin
sealed interface GroupLabel {
    data object Pending : GroupLabel
    data object Today : GroupLabel
    data object Tomorrow : GroupLabel
    data class Weekday(val day: DayOfWeek) : GroupLabel
    data class Date(val date: LocalDate, val showYear: Boolean) : GroupLabel
    data object Finished : GroupLabel
}
```

### 8.2 Row content
- Checkbox (strikes out or reopens). For a repeating row, use accessible descriptions "Finish series" / "Reopen series" according to state. Keep the visible action label **Repeat**.
- Title (or "(No title)"), plus the first line of notes, dimmed, if present.
- Time in locale format. Pending rows and Finished rows show date + time.
- Repeat indicator with short text if repeating: "Every day", "Every 3 days", "Weekly on Mon, Wed", "Every 2 weeks on Fri", "Monthly on day 31", "Yearly on 14 Dec", "Every 6 hours", plus ", until 31 Jan 2027" when `until` is set.
- Level indicator: none for Normal, distinct icons for Important and Urgent.
- A warning icon if capability checks or the scheduling result indicate a downgrade or failure (§9.4).
- A **Repeat** button on Pending repeating rows.
- Tap → editor. Swipe (either direction) → delete confirmation.

### 8.3 Keeping the list current without polling
The ViewModel combines the repository flow with a **boundary ticker**. It delays until the earliest of:
- the next effective time of any Upcoming reminder,
- the next local midnight,

then re-emits. It also re-emits and recalculates its delay on app resume, time-zone change, and foreground wall-clock changes (Android time-change broadcasts / iOS significant-time-change notification). Never tick every second or every minute.

---

## 9. Scheduling and alerts (`:platform`)

### 9.1 When to (re)schedule
- After every action in §7.3, through `ReminderScheduler`.
- On app start: `reconcile()`.
- On Android resume, refresh notification, exact-alarm and full-screen capabilities and their warnings. Reconcile if relevant permissions or capabilities changed, including after returning from system settings; unchanged capabilities do not require resume-triggered reconciliation.
- Android: on `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED` (optional), `TIMEZONE_CHANGED`, `TIME_SET`, `MY_PACKAGE_REPLACED`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
- iOS: on app launch and foreground, after any change, and in a background app refresh task (§9.3).
- Reconciliation cancels obsolete future registrations and rebuilds only Upcoming reminders from current committed state. Cancel registrations for Pending reminders too, even if this loses a delayed first delivery. Preserve currently displayed, still-valid individual notifications and ringing sessions; edited, finished or deleted records invalidate theirs. Do not cancel a live urgent timeout merely because its record is now Pending.
- Do not post a Pending summary or individual catch-up notifications. Past reminders remain in the Pending list group, including after boot and restore. No `alertedFor` field or delivery history is required. Do not reconcile merely because the list's boundary ticker runs.
- No exactly-once guarantee is made across clock changes, restarts or rescheduling. This simplicity tradeoff is intentional.

### 9.2 Android

**Notification channels** (created at app start):
| Channel id | Importance | Sound |
|---|---|---|
| `normal` | DEFAULT | default notification sound |
| `important` | HIGH | default notification sound |
| `urgent` | HIGH | default **alarm** sound, `AudioAttributes.USAGE_ALARM`, vibration on |

**Alarm per level** (one current firing `PendingIntent` per reminder, `FLAG_IMMUTABLE`, collision-safe identity as below):
| Capability-based level | AlarmManager call | On fire |
|---|---|---|
| Normal | `setAndAllowWhileIdle(RTC_WAKEUP, t)` | post a notification on `normal` |
| Important | `setExactAndAllowWhileIdle(RTC_WAKEUP, t)` | post a notification on `important` |
| Urgent | `setAlarmClock(AlarmClockInfo(t, showIntent), operation)` | post a notification on `urgent` with a full-screen intent to `AlarmActivity` and `FLAG_INSISTENT` (the sound loops) |

- Normal is inexact and subject to idle quotas, batching and device restrictions. There is no maximum lateness promise. Even exact APIs do not provide an unconditional delivery guarantee.
- The fire receiver checks the DB and expected revision first. If the reminder was deleted, finished, or its revision/effective time changed, it does nothing. A matching delayed callback may deliver even though the record is Pending.
- Notification action buttons go to a `BroadcastReceiver` that calls `ReminderActions` (§7.3). Dismiss only the notification belonging to the accepted revision; a stale action must not cancel a newer notification sharing the stable tag. Serialize notification changes with reconciliation.
- Alarm registration identity is stable: use an Intent data URI containing reminder ID and operation, with revision/effective time in extras. Replace using `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`. Notifications use a stable reminder-ID tag plus a constant integer ID. Never rely on an integer hash alone.
- Notification **action** PendingIntent identities include reminder ID, revision and action, so an old displayed action cannot acquire a newer revision through payload updates. Timeout identity includes its firing token. Cancellation of the current alarm/notification uses stable IDs; no history of revision-specific alarm registrations is needed.

**Urgent alarm screen** (`AlarmActivity`, in `:androidApp`, hosting the `AlarmScreen` composable from `:ui`):
- Shows over the lock screen and turns the screen on (`setShowWhenLocked`, `setTurnScreenOn`).
- Vibrates in a pattern while visible. The sound comes from the insistent `urgent` notification.
- Buttons follow §7.4. An accepted action for the active session cancels its notification, stops vibration and closes its screen. Stale actions do not affect a newer session.
- **Auto-stop target: 5 minutes** with no interaction. Cancel the urgent notification, post a silent follow-up with the same actions, and close that alarm's screen. Use a firing-specific `setExactAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, ...)` timeout (Urgent already requires exact permission), and a monotonic timer while the activity is alive. Also set the notification timeout where supported. Validate stopping sound and silent follow-up behaviour on-device; exact-alarm quotas and OS restrictions mean this is not an unconditional hard deadline. Handle revoked permissions without crashing and report any unverified timing behaviour.
- Only **one Android urgent ringing session** is active. When another urgent reminder fires, stop the previous session's sound/vibration, cancel its timeout, replace its notification with a silent actionable notification, and let the newest arrival take over the alarm screen. Both reminders remain Pending until acted on. Do not queue or resume previous ringing sessions.
- Each active session has a firing token. An old timeout or dismissal may stop only its matching session, never the replacement. Dismissing the active urgent notification stops ringing and closes its screen, leaving its reminder Pending; acting on an older silent notification must not stop the active alarm. Serialize takeover and session callbacks. This policy applies to the app-owned Android alarm screen; iOS AlarmKit presentation remains OS-managed.
- `:platform` starts `AlarmActivity` through an intent target supplied by Koin from `:androidApp`. `:platform` must not reference entry-point module classes.

**Permissions**: request at the moment of need only.
- `POST_NOTIFICATIONS` (API 33+): on the first save of any reminder.
- `SCHEDULE_EXACT_ALARM` (API 31+): the first time the user selects Important or Urgent in the editor. Open `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. Do **not** declare `USE_EXACT_ALARM`.
- `USE_FULL_SCREEN_INTENT` (declared). On API 34+ check `canUseFullScreenIntent()`. If it is not granted, urgent still posts the insistent notification, just without the full screen.
- Also declare `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `WAKE_LOCK` if needed.
- Do not add a foreground service.

### 9.3 iOS

**Notifications** (Kotlin, `:platform` iosMain, `UNUserNotificationCenter`):
- Request ordinary alert, sound and badge authorization on the first reminder save. Inspect current authorization and Time Sensitive settings on resume; denial opens the same settings-warning path as Android. Time Sensitive being disabled means standard notification delivery, not guaranteed urgency.
- Categories: `ONE_OFF` (actions: Done, In 1 hour, Tomorrow) and `REPEATING` (action: Repeat). Actions run in the background (no `.foreground` option), except tapping the body, which opens the editor.
- Trigger: a non-repeating `UNCalendarNotificationTrigger` built from the effective time's components in **UTC** (so it is an absolute moment).
- Normal: `interruptionLevel = .active`. Important: `.timeSensitive` (add the Time Sensitive Notifications capability/entitlement).
- **64-notification limit**: schedule up to the soonest 64 Upcoming notification-backed reminders. Use the stable reminder ID as the request identifier and carry revision in `userInfo`. AlarmKit registrations do not consume these slots. Recompute on every change, launch, foreground and background refresh. Background refresh is opportunistic and not guaranteed; reminders beyond the window can miss their alerts entirely if the app is not reopened or interacted with. Show "Open Reminder occasionally to keep all alerts scheduled" only when at least one Upcoming notification-backed reminder is excluded because of this limit. Successfully scheduled AlarmKit reminders do not trigger the window warning; other scheduling failures use their own warnings (§9.4). Accept this limitation; do not silently claim coverage outside the window.
- The `UNUserNotificationCenterDelegate` must be set before app launch finishes. Set it in Swift (`AppDelegate`/`@main App`) and forward responses to a Kotlin `NotificationResponseHandler` exported from `:platform`.
- Background refresh: register a `BGAppRefreshTask` (identifier `com.github.rtgitsrc.reminder.refresh`, listed in Info.plist) that calls Kotlin `reconcile()`.
- Provide an idempotent, UI-independent runtime initializer for Koin, Room, scheduler bridges and action handlers. App launch, notification response handlers, background tasks and App Intents must invoke it before accessing shared services; creating a Compose screen must not be required. Complete background callbacks only after the bounded async action finishes.

**Urgent**:
- iOS 26+: **AlarmKit**. AlarmKit is a Swift-only API, so implement it **in Swift** in `iosApp`. Declare a Kotlin interface in `:platform` iosMain, for example:
  ```kotlin
  interface IosUrgentAlarmBridge {
      fun isAvailable(): Boolean
      fun isAuthorized(): Boolean
      fun requestAuthorization(callback: (Boolean) -> Unit)
      fun schedule(id: String, revision: String, epochMillis: Long, title: String, isRepeating: Boolean)
      fun cancel(id: String)
  }
  ```
  Swift implements it and passes it to Kotlin at startup (for example `MainViewControllerKt.MainViewController(urgentBridge: …)` or an `initKoin(urgentBridge:)` function).
  - Stop button: just stops; the reminder stays Pending.
  - Secondary button: an App Intent that calls the Kotlin action "In 1 hour" (one-off) or "Repeat" (repeating).
  - Add `NSAlarmKitUsageDescription` to Info.plist. Ask for authorization the first time Urgent is selected.
- iOS 17–25, or AlarmKit not authorized: fall back to a `.timeSensitive` notification with the default sound, and show the downgrade warning (§9.4). Do not request Critical Alerts.
- Surface AlarmKit scheduling errors through the bridge (the sketch above must be extended with completion/error reporting). On rejection or system capacity limits, cancel any partial registration and try the notification fallback within its window; show a warning if neither mechanism is registered. Switching mechanisms cancels the previous registration so both cannot alert for the same revision. Do not assume AlarmKit has unlimited capacity.

**Database file**: in the app's Documents directory, via the Room iOS database builder and `BundledSQLiteDriver`.

### 9.4 Capability-based level, scheduling results and warnings
Put a pure function in `:domain` (unit-tested):
```kotlin
fun capabilityLevel(requested: Level, caps: AlertCapabilities): Level
```
- Android: Important and Urgent need `canScheduleExact`; without it → Normal. Urgent without full-screen permission stays Urgent (insistent notification), with no downgrade.
- iOS: Urgent needs AlarmKit available and authorized; otherwise → Important, or Normal if Time Sensitive delivery is disabled. Important also falls back to Normal when Time Sensitive is disabled. This pure decision does not depend on scheduling success.
- If notifications are not allowed at all, the editor and list show "Notifications are off" with a button that opens the system settings.

The scheduler first attempts the capability-based level. Return a small `SchedulingResult`: `Scheduled(level, mechanism)`, `Fallback(level, mechanism, reason)`, or `Unscheduled(reason)`. AlarmKit failure can cause a notification fallback; window exclusion or denied notification permission can leave a reminder unscheduled. Results are keyed by reminder ID/revision, separate from global capabilities, and refreshed by reconciliation. No elaborate state machine or delivery history is required.

Show a warning when capabilities or the current scheduling result indicate downgrade/failure. The editor shows a reason and, where applicable, a settings button, for example "May arrive late — allow exact alarms". The **stored** level is never changed by a downgrade. Normal's description may say "May arrive a few minutes late, saves battery", but must also disclose that battery restrictions can delay it longer; never state a maximum delay.

---

## 10. Backup and restore

### 10.1 Format
- File name suggested by the save picker: `reminder-backup-YYYY-MM-DD-HH-MM-SS.yaml` (device local time, 24-hour clock).
- Android: SAF `CreateDocument("application/yaml")`. The open picker accepts `application/yaml`, `application/x-yaml`, `text/*`, and `application/octet-stream`.
- iOS: `UIDocumentPickerViewController` (export and import).
- UTF-8. **Only reminders** are written: no settings, no format version.

```yaml
reminders:
  - id: "6f1c2a4e-2b9e-4a35-9a43-0e4b0c7f2d11"
    title: "Dentist"
    notes: "Bring the card"
    scheduledAt: "2026-12-01T09:00:00+01:00"   # ISO-8601 with offset
    timeZone: "Europe/Berlin"
    snoozedUntil: null
    level: important                             # normal | important | urgent
    repeat:                                      # omit or null for one-off
      unit: weeks                                # hours | days | weeks | months | years
      interval: 1
      localTime: "09:00"
      weekdays: [mon, wed]
      dayOfMonth: null
      month: null
      day: null
      until: "2027-01-31"
    finished: false
    finishedAt: null
    updatedAt: "2026-11-29T18:22:05+01:00"
```

### 10.2 Lenient decoding
Parse with kaml into a `YamlNode` tree and map fields by hand. A single bad field must never fail the whole entry.

- **Warning + nothing restored**, only when: the text is not valid YAML, or the root is neither a map with a `reminders` list nor a bare list of maps.
- Entries that are not maps are skipped silently.
- Unknown keys are ignored.
- A field that is missing, null, or of the wrong type or unparseable gets a fallback:

| Field | Fallback |
|---|---|
| `id` | new UUID (so the entry is added as new) |
| `title`, `notes` | `""` |
| `scheduledAt` | the moment of restore (so it shows as Pending) |
| `timeZone` | the device's current zone |
| `snoozedUntil`, `finishedAt` | null (if `finished` is true and `finishedAt` is missing: use `updatedAt`, or else the moment of restore) |
| `level` | the current Settings default level |
| `repeat` (missing or invalid as a whole) | null (one-off) |
| `repeat.interval` | 1 |
| `repeat.localTime` | the local time of `scheduledAt` in `timeZone` |
| `repeat.weekdays` (weeks, empty or invalid) | the weekday of `scheduledAt` |
| `repeat.dayOfMonth` / `month` / `day` | taken from `scheduledAt` |
| `repeat.until` | null |
| `finished` | false |
| `updatedAt` | `Instant.DISTANT_PAST` (oldest, so the device copy wins the merge) |

### 10.3 Merge (the only restore mode)
Normalize decoded entries silently before merging:
- Clear `snoozedUntil` on repeating or finished reminders, and clear `finishedAt` on unfinished reminders.
- Validate interval/day/month ranges and impossible yearly dates; use the corresponding §10.2 fallback rather than rejecting the file. February 29 is a valid yearly rule.
- Normalize timestamps to milliseconds and repeat wall times to minutes. Generate a fresh local revision on insert/replacement; never export or trust an imported revision.
- For duplicate IDs in the file, keep the entry with the newest `updatedAt`; on a tie keep the first entry. Count each ID once in the result.

For each decoded entry:
- the id is not in the DB → insert it;
- the id exists → keep whichever has the newer `updatedAt` (on a tie, keep the device copy);
- reminders that exist only on the device are untouched.

Run comparisons and writes through atomic `merge`, then `reconcile()`. Restored reminders whose time has passed show as Pending without catch-up notifications. Concurrent edits/actions and merges must use the same transactional repository boundary.
Afterwards show a snackbar: "Restored: X added, Y updated". Parse failures show a dialog: "Couldn't read this file. Nothing was changed."

Encoding writes all reminders, finished ones included, excluding local revision and platform registration/session metadata. Neither local metadata nor a revision token is backup format versioning.

---

## 11. UI

### 11.1 Screens and navigation
| Route | Reference | Notes |
|---|---|---|
| `ListRoute` (start) | `main-list-*`, `empty-state-*` | Top bar with the title "Reminder" and a Settings icon. Floating "+" button to create. |
| `EditorRoute(id: String?)` | `edit-reminder-*` | **Full screen**. Fields: title (required to save; trimmed), notes (multi-line), date, time, level selector (3 options with a one-line description each), a repeat row that opens the repeat picker, and Delete (existing reminders only). Save and Cancel/back. New reminder defaults: time = next full hour, level = the Settings default. |
| Editor-owned repeat picker (not a route) | `repeat-picker-*` | Full-screen presentation owned by editor state. Options: None / Hours / Days / Weeks / Months / Years; interval N (1–999); weekday chips (Weeks); optional until date. Done applies draft values to the editor; Cancel discards them. Back closes the picker before leaving the editor. No navigation result passing or separate navigation-scoped ViewModel. |
| `SettingsRoute` | `settings-*` | Default level, Theme colour (preset selector, §11.3), Back up, Restore, About (app name + version). |
| `AlarmActivity` (Android) | `alarm-screen-*` | §9.2. Not part of the nav graph. |

Notification taps deep-link into `EditorRoute(id)`.
Level descriptions: Normal: "May arrive a few minutes late, saves battery" (with the longer-delay disclosure from §9.4). Important: "Precise timing where supported". Urgent: "Rings like an alarm where supported". Show capability and permission limitations without promising unconditional exact delivery.

### 11.2 Liquid glass, battery-friendly (mandatory rules)
- **No live backdrop blur.** The "frosted" look is simulated:
  - a **static** background: a few large, soft radial-gradient blobs drawn once (no animation). It must look blurred without any blur effect.
  - glass surfaces: a translucent fill (light theme: white about 55–70% alpha; dark theme: white about 6–12% alpha over a dark background), a 1 dp gradient hairline border (lighter at the top-left), and a subtle top highlight gradient. Use large corner radii (20–28 dp).
  - Use gradients consistently on both platforms; no `Modifier.blur` or platform-specific blur path.
- Share glass styling through reusable theme values, modifiers and a small set of components as needed. Screens must not duplicate styling; six distinct custom component implementations are not required.
- **No looping or infinite animations**, including on the alarm screen. Transitions are short springs or fades of 250 ms or less.
- The dark theme is the strongest power saver on OLED screens, so make it truly dark (near-black base).
- Light and dark themes follow the system. There is no in-app switch.
- Match colours, spacing, typography and shapes to the reference images. Where a reference shows behaviour that contradicts this spec, follow the spec.
- Respect system font scaling. Content descriptions on all icon-only buttons.

### 11.3 Theme colour presets
- Offer six curated pastel-like presets. Store stable IDs, not display names or raw RGB values:

  | ID | Display name | Palette seed / swatch |
  |---|---|---|
  | `lavender` | Lavender (default) | `#B8A9E3` |
  | `sky` | Sky | `#9CC9E8` |
  | `mint` | Mint | `#A4D6BE` |
  | `peach` | Peach | `#E8B79C` |
  | `rose` | Rose | `#DFA8BC` |
  | `sand` | Sand | `#D8C69B` |

- Show labelled colour swatches in a wrapping grid on Settings. Mark the selected preset with a checkmark and selected accessibility state, not colour alone. Tapping a swatch saves it and immediately updates the app, including Settings itself; no Apply button or restart. Labels go in string resources. No custom picker, sliders or hex input.
- Define paired light/dark theme tokens for each preset in `:ui`. The seed values above express the desired pastel character, not mandatory foreground/button colours: use darker/lighter companion tones as needed for readable text, icons and control boundaries (normal text contrast at least 4.5:1). Keep semantic error/warning colours distinct.
- Apply the preset consistently to buttons, selected controls, accent highlights and the glass background. Preserve the near-black dark-theme base and existing translucency rules. System light/dark mode remains automatic; there is no mode override. Do not use system dynamic colours to override the selected preset.
- Observe the stored preset at the shared theme root so all Compose screens, including the Android alarm screen, use it. iOS system notifications and AlarmKit surfaces remain subject to OS styling. No animated colour loops or extra blur effects.
- Persist the choice across restarts. Missing or unknown stored IDs fall back to Lavender. This is a device-local setting and is excluded from YAML backups, which continue to contain reminders only.

---

## 12. Data layer (`:data`)
- Room database `ReminderDatabase`, version 1, `exportSchema = true` (schemas directory under `data/schemas`). No destructive migration fallback.
- `ReminderEntity` columns: `id TEXT PK`, `title`, `notes`, `scheduledAtMillis`, `timeZoneId`, `snoozedUntilMillis?`, `level TEXT`, the repeat columns (`repeatUnit?`, `repeatInterval?`, `repeatLocalTimeMinutes?`, `repeatWeekdaysMask?`, `repeatDayOfMonth?`, `repeatMonth?`, `repeatDay?`, `repeatUntilEpochDay?`), `finished`, `finishedAtMillis?`, `updatedAtMillis`. Add an index on (`finished`, `scheduledAtMillis`).
- `SettingsEntity`: a single row (`id = 0`, `defaultLevel`, `themeColourId`). Defaults: NORMAL and `lavender`. This is part of the initial schema for the new project.
- Mappers entity ↔ domain live in `:data`. Platform database builders use expect/actual in `:data` (androidMain / iosMain).
- The kaml `BackupCodec` implementation lives in `:data`.
- Add a `revision TEXT NOT NULL` column for atomic stale-action protection. Platform registration/session metadata may be stored locally behind an injected domain interface if needed for cancellation after process death; it must not become a delivery history. Keep this storage minimal.

---

## 13. Testing
Required unit tests (all must pass):

`:domain` commonTest:
- grouping and labels: every group boundary (today / tomorrow / +2 / +6 / +7, a year change, Pending vs Today at the exact `now`, ordering of the Finished group);
- `nextOccurrence` for every unit, intervals > 1, weeks with several weekdays, month-end clamping (31 → Feb, Apr, May), Feb 29, DST forward and backward days in `Europe/Berlin` and `America/New_York`, `until` inclusive and exclusive, and skipping many missed cycles;
- the §7.3 actions (use a fake repository and scheduler): Done, In 1 hour, Tomorrow (both branches), Repeat (normal, missed cycles, past `until`), Check/Uncheck for one-off and repeating, and that postponing a repeating reminder is rejected;
- `capabilityLevel` for every capability combination, independently of scheduling results;
- the boundary-ticker "next boundary" calculation.
- saving finished one-off and repeating reminders reopens them at the saved time; weekly first-date adjustment beyond `until` is rejected; DST overlaps choose the earlier instant.
- title/notes/level edits preserve recurrence anchors, stored zone and snooze; a monthly day-31 rule remains day-31 after editing a clamped February occurrence. Uncheck retains a valid future occurrence, advances a past one, and leaves an exhausted series Finished.

`:data` tests (commonTest or a platform test source set that can run on the JVM/host; in-memory Room with `BundledSQLiteDriver`):
- repository CRUD, `deleteFinished`, and the flow emitting on change;
- backup round-trip (encode → decode preserves normalized portable reminder fields; local revisions are regenerated);
- every fallback in §10.2, invalid YAML → error, wrong root → error, unknown keys ignored;
- the merge rules in §10.3 (inserted, newer wins, older loses, tie keeps the device copy, device-only reminders kept).
- normalization of contradictory fields, duplicate imported IDs, precision and local revisions; atomic stale/duplicate action rejection and concurrent merge/edit behaviour.

Platform acceptance cases (manual checks; add focused adapter tests where practical):
- Reschedule while a Normal alert is delayed: its individual callback may be cancelled; the record stays Pending in the list and no catch-up/summary notification appears. Verify the same after restore and reboot.
- Stale/duplicate Repeat and old timeout callbacks do not alter the current revision or stop a new ringing session.
- A new Android urgent alarm takes over the single ringing session, leaving the old one as a silent actionable notification; old actions/timeouts cannot stop the new session. Check notification dismissal with the alarm screen open and the five-minute timeout with the screen closed.
- Stable registration replacement/cancellation after edits and process restart; an old notification action retains its original revision and cannot act on or cancel a newer one.
- Permission revocation and restoration, foreground clock changes, and iOS window exhaustion; scheduling success, fallback and failure are reported separately from capabilities.
- iOS notification/App Intent actions with no UI initialized; AlarmKit failure, switching to fallback, Time Sensitive disabled, and locked-device behaviour.
- Clock rollback can cause repeated individual delivery: record this as the accepted simple reconciliation limitation, not an exactly-once test requirement.

No UI tests or instrumented tests in v1.

---

## 14. Do NOT
- Do not hand reminders to the system Clock app (`AlarmClock.ACTION_SET_ALARM`).
- Do not declare `USE_EXACT_ALARM`. Do not add foreground services. Do not use WorkManager for reminders.
- Do not schedule catch-up alerts or summary notifications for Pending reminders; the Pending list group is the catch-up mechanism. No delivery ledger or exactly-once promise.
- Do not allow postponing repeating reminders anywhere.
- Do not delete anything without a confirmation dialog.
- Do not add blur effects, looping animations, or per-second or per-minute tickers.
- Do not let `:ui` import `:data` or `:platform`, or let `:domain` import platform or framework code.
- Do not add a format version or settings to backup files, and do not refuse files over missing fields.
- Do not invent a visual design if references are missing (§1.1).
- Do not add features listed in the non-goals.
- Do not use Decompose, xtool, Haze, or Hilt.

---

## 15. Milestones
Finish each milestone fully, including its checks, before starting the next one. Verification commands:
- Android: `./gradlew :androidApp:assembleDebug` plus the relevant host test tasks for the configured modules. Discover task names for the selected plugin versions; do not require Apple-target tasks on hosts without Xcode.
- iOS (only if Xcode is present): `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64`, then `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -configuration Debug build`.

Only mark a device/emulator checklist item passed if it was actually executed and its result observed. Compilation alone does not verify alert delivery. Report unavailable runtime checks as **unverified**, including the device/OS and any build-only evidence. Final completion may be build-verified with runtime checks outstanding; do not invent successful manual checks.

**M0 — Pre-flight and scaffold**
- §1 checks pass (or stop).
- All modules from §4 exist with the correct dependencies, a version catalog, the Gradle wrapper, `.gitignore`, the iOS Xcode project, and an empty glass-background screen running on both platforms.
- Done when: the Android build passes, and the iOS build passes if Xcode is present.

**M1 — Domain**
- §5 models and interfaces, §6 repeat calculation, §7.3 `ReminderActions`, §8.1 grouping, §8.3 boundary calculation, §9.4 capability-based level and scheduling result types.
- Done when: all `:domain` tests from §13 pass.

**M2 — Data**
- Room entities, DAO, database, repository, settings store, and Koin `dataModule`.
- Done when: the repository tests pass.

**M3 — UI**
- Theme, shared glass styling (§11.2), pastel preset selector and theme persistence (§11.3), list (§8), editor, repeat picker, settings (without backup), and navigation.
- Wire a `ReminderScheduler` that does nothing, temporarily, in `:composeApp`.
- Done when: a user can create, edit, check, uncheck, delete and delete-all-finished on Android, and the screens match the references in both themes. The Repeat button on Pending repeating rows works.
- Also verify that every colour preset applies immediately, remains selected after restart, and is readable in both system themes. The settings references must show the selector; no additional reference filenames are required.

**M4 — Android alerts**
- Channels, scheduler, fire and action receivers, reschedule receivers, `AlarmActivity` with the 5-minute auto-stop, permission flow, and downgrade warnings.
- Done when: the build passes and the manual checklist below is noted as checked in the report:
  - Normal, Important and Urgent each fire;
  - every notification action behaves as in §7.3;
  - the alarm shows over the lock screen; measure the five-minute auto-stop behaviour with the activity visible and closed, reporting any OS-induced delay;
  - reminders are rescheduled after a reboot and after a time-zone change;
  - denying exact alarms downgrades the level and shows the warning.
  - the Android platform acceptance cases from §13 are exercised, or explicitly marked unverified with the reason.

**M5 — iOS alerts**
- Notification categories and actions, the 64-window scheduler, the Swift delegate forwarding, BG refresh, the AlarmKit Swift bridge with an App Intent, and the iOS 17–25 fallback.
- Build verification: the iOS build passes if Xcode is present. Runtime verification additionally checks normal/time-sensitive delivery, locked-device AlarmKit ringing, Stop and secondary actions, cold-start background actions, denied permissions, fallback switching and notification-window exhaustion (§13). Mark each unavailable check unverified. Without Xcode, every M5 item is unverified.

**M6 — Backup and restore**
- The kaml codec (§10), `BackupFileStore` on both platforms, picker launchers in `:ui` (expect/actual), and the Settings entries with snackbars and dialogs.
- Done when: the `:data` backup tests pass and a manual save → restore round-trip works on Android.

**M7 — Polish**
- Empty state, content descriptions, font scaling check, both themes reviewed against every reference, warnings cleaned up, and no unused code.
- Done when: all runnable required tests and available builds pass, with runtime acceptance results and unavailable iOS checks explicitly reported.

---

## 16. Final report (your last message)
1. Library versions used.
2. Each milestone: done / partially done (what is missing).
3. **Unverified items**, including every iOS item if Xcode was not available.
4. Decisions you made that this spec did not cover.
5. Known issues or limitations.
6. How to run: open in Android Studio, run `androidApp`; open `iosApp/iosApp.xcodeproj` in Xcode.
