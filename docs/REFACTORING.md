# Code-review follow-up

Agreed and implemented: 2026-12-05.

## Design decisions

Preserve the domain/data/platform/UI modules. Favor explicit contracts and small
ownership boundaries over a new job framework or project-wide restructuring.

### Correctness first — findings 4, 5 and 8

- The repository alone generates persisted revisions, including accepted restores.
  Insert returns the persisted reminder. Actions and test fakes follow that contract.
- Reconciliation reports scheduling problems independently of persistence. A thrown
  operational scheduling failure does not turn an accepted mutation/restore into a
  reported failed write. Cancellation still propagates.
- A global scheduling warning offers full reconciliation retry without repeating
  the mutation. Existing per-reminder outcomes remain revision-matched.
- Editor deletion closes only after acceptance. A stale editor preserves its draft
  and offers explicit reload/discard; missing records and validation errors have
  distinct handling. List mutations explain stale/missing/rejected outcomes.
- Save/delete/backup operations guard against repeated calls and clear transient
  state in `finally`. Expected failures are handled without swallowing cancellation.

### Privacy — finding 1

- Android notifications use private visibility and a generic public version.
  Their primary content is also generic, so enabling system previews does not
  expose titles or notes. Open the unlocked app for details.
- Android urgent activities show generic content while locked and reveal the real
  title/note preview after unlocking. Content is hidden again when the screen stops
  or turns off. Secure-window handling prevents sensitive activity snapshots.
- Snooze is available without unlocking. Done, Tomorrow and Repeat pass through
  device authentication; the broadcast receiver also rejects those actions while
  locked.
- iOS notifications and AlarmKit presentations remain generic, including after
  unlocking. The unlocked app shows the real details. Notification actions other
  than Snooze require authentication. AlarmKit uses separate authenticated repeat
  and unauthenticated snooze intents.

### Backups — findings 2, 3, 9 and 10

- Maximum UTF-8 file size: **10 MiB**. Maximum records: **10,000**. Import/export
  apply the same budgets. Export refusal leaves stored data intact; import refusal
  happens before the transactional merge. No truncation or partial restore.
- Readers enforce the byte limit without trusting provider size metadata. Codec
  work and file I/O run off Main; picker presentation remains on Main.
- YAML aliases are forbidden. An iterative event pass bounds nesting to 32 and
  structure to 500,000 events before Kaml builds its recursive tree. The event
  budget accommodates the maximum record count with full repeat rules; a test
  verifies that exported case is importable. The event parser is Kaml's existing
  SnakeYAML dependency, declared explicitly because it is used directly.
- No new title/notes editor limits. The total file budget bounds scalar input.
- iOS imports request a provider-managed copy (`asCopy=true`), so the file store
  reads an app-owned file rather than reconstructing a security-scoped provider URL.
  Imported copies are removed after reading.
- iOS export waits for completion/cancellation before deleting its staging file.
  Delegates are retained explicitly. Foreground/background refresh and subsequent
  exports sweep up to 100 old staging files per pass, removing files older than
  24 hours left by interruptions.
- Android OS backup explicitly includes the database (reminders/settings) and
  omits runtime preference stores. Manual YAML remains readable and reminders-only.

### Lifecycle and platform reliability — findings 6, 7 and 11

- Android reconciliation runs on IO, checks cancellation between reminders and
  retains the full-rebuild recovery algorithm.
- The list owns one reminder subscription. Its boundary timer and refresh-bus
  collection stop with subscription-controlled state. Grouping runs in the
  background; capability/warning changes reuse already-computed groups. Screen
  state collection is lifecycle-aware. Redundant upcoming-group sorting is removed.
- Android receiver work uses one completion/error policy with an eight-second
  cooperative budget and content-free operational logs. Alarm delivery remains a
  separate path from full recovery reconciliation.
- iOS action dispatch is shared. Background refresh returns an accurate result
  and cancellation handle; Swift connects task expiration and completes the OS
  task once. Work has a twenty-second cooperative budget.
- These budgets cannot interrupt an individual blocking OS call. Failed/cancelled
  passes recover through existing reconciliation triggers or the explicit retry.

### Urgent-screen usability

Descriptive content scrolls independently of actions. Actions grow with text and
can scroll within a reserved area on short screens. Existing action visuals share
their repeated icon/text content.

## Verification performed on Linux

```sh
./gradlew :domain:jvmTest :data:jvmTest :ui:testAndroidHostTest \
  :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :androidApp:lintDebug
```

**121 host tests passed; Android APKs built; lint reported no issues.** New coverage
includes real Room/actions revision consumption, scheduler failure after insert/
restore, cancellation propagation, stale deletion preserving drafts, rapid save
requests, UI cleanup after storage failure, single list-subscription lifetime,
backup cancellation, excessive byte/count input, aliases/deep nesting, Unicode
round-trips and maximum-count exports.

The three `PrivacyAndBackupTest` instrumented tests passed through `adb am
instrument` on the connected emulator. They verify notification payload redaction,
UTF-8 file round-trip and byte rejection, urgent redaction/reveal, rejection of a
locked Done broadcast, and action access in landscape with 1.8× text. Gradle's
connected-test device discovery could not reach its ADB server in this environment;
the test APK was installed and the same AndroidJUnitRunner invoked directly.

An initial APK build encountered stale build artifacts referring to a previous
checkout path. A Gradle clean resolved that; no source workaround was needed.

## Awaiting platform verification

iOS source changes **have not been compiled or run** here. Completion requires a
Mac with Xcode 26+ and physical-device checks where appropriate:

1. Compile the shared framework and Swift app on simulator/device.
2. Verify generic notifications/AlarmKit with previews enabled and disabled;
   verify authenticated Repeat and unauthenticated Snooze while locked.
3. Import from local Files, offloaded iCloud and a third-party provider. Confirm
   copying/downloading, UTF-8 reading, oversized-file rejection and copy cleanup.
4. Export, cancel, leave/reopen the app, and interrupt an export. Check delegate
   completion, staging cleanup and the stale-file sweep.
5. Exercise background task expiration, a scheduler failure and a timeout. Confirm
   cancellation reaches Kotlin and Swift reports failure exactly once.

Android physical-device/PIN authentication, OS-backup extraction/restoration and
receiver-deadline failure injection still need targeted validation. Emulator checks
do not establish OEM lock-screen behavior or restore transport contents.

## Deferred until evidence justifies complexity

Incremental alarm registrations, broader formatter/row-state caching, pagination,
stability annotations and general file splitting. Measure representative release
workloads before choosing these changes. A durable scheduling retry queue and
encrypted backup format would be separate product/reliability features.
