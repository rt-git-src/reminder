# Reminder

Kotlin Multiplatform reminder app for Android and iOS.

## Run on Android

1. Open **this project folder** in a current Android Studio supporting
   Android Gradle Plugin 9.5.
2. Use JDK 21 for Gradle. Install Android SDK **37.2**, Build Tools **37.0.0**,
   and accept the SDK licenses.
3. Let Gradle sync, select **androidApp**, and run on Android **8.0 / API 26+**.

The Android application ID is `com.github.rtgitsrc.reminder`.

```sh
./gradlew :androidApp:assembleDebug
./gradlew :domain:jvmTest :data:jvmTest
./gradlew :ui:testAndroidHostTest
./gradlew :androidApp:lintDebug
```

Debug APK: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

`local.properties` is machine-local and ignored. Configure `sdk.dir` there, or
set `ANDROID_HOME`, on a different machine.

## Glass design system

The shared glass UI (theme presets, glass surfaces, stroke icons and common
components) lives in the sibling repo `../glass` and is consumed as a Gradle
composite build via `includeBuild("../glass")` in `settings.gradle.kts`.
Clone `rt-git-src/glass` next to this repo; without `../glass` Gradle fails to
resolve `com.github.rtgitsrc:glass`. Kotlin, AGP and Compose Multiplatform
versions in `gradle/libs.versions.toml` are bumped in both repos together.

## Run on iOS

On a Mac with Xcode 26.1 or newer, open `iosApp/iosApp.xcodeproj`, select the **iosApp** scheme, set your signing team, and run. Deployment target is
iOS 17.
The Xcode build phase invokes the Gradle wrapper to build `ComposeApp`.
AlarmKit is conditionally used on iOS 26+.

```sh
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -sdk iphonesimulator -configuration Debug build
```

**iOS compilation and runtime behavior await platform verification:** local
checks ran on an Intel Mac with Xcode 16 (iOS 18 SDK), which cannot compile the
Kotlin/Native Apple targets or exercise iOS 26 AlarmKit. The manual GitHub
Actions workflow below is set up to build the actual `iphoneos` archive with
Xcode 26 (not yet executed here). Runtime checks still need a physical device
or signed simulator build.

### Build an unsigned IPA with GitHub Actions

The **Build iOS IPA (unsigned)** workflow (`.github/workflows/ios-ipa.yml`) is
started manually: open **Actions → Build iOS IPA (unsigned) → Run workflow**.
It runs on GitHub's `macos-26` arm64 runner, prefers the runner's Xcode 26.6
installation when present and otherwise falls back to the newest installed
Xcode (or the current selection), requires Xcode 26.1 or newer (for the iOS
26.1 SDK), checks out the sibling `rt-git-src/glass` repository at the `glass_ref` input (`master` by
default), runs the Xcode archive build, and uploads the artifact
**Reminder-unsigned.ipa** (a standalone IPA, not a zip).

The IPA is unsigned and requires no Apple secrets, but it must be re-signed
with your own signing certificate and provisioning profile before installing
on a device (or use the Xcode Run action for simulator/device builds). The
time-sensitive notification entitlement remains in
`iosApp/iosApp/Reminder.entitlements` for signed builds. AlarmKit on a real
device requires `NSAlarmKitUsageDescription` in `Info.plist` (already present)
and the user granting runtime authorization; when unavailable or not
authorized, the app falls back to a Time Sensitive notification.

## Modules

| Module       | Responsibility                                                                                                         |
|--------------|------------------------------------------------------------------------------------------------------------------------|
| `domain`     | Models, recurrence, atomic action transformations, grouping, boundary calculation, capability decisions and interfaces |
| `data`       | Room KMP database, transactional repository, local settings and lenient YAML codec                                     |
| `platform`   | Android alarms/notifications/sessions, iOS notification scheduling and Swift bridge contracts, backup file access      |
| `ui`         | Shared screens, editor-owned repeat picker, ViewModels and picker launchers                                            |
| `composeApp` | Composition root, Koin setup, navigation and exported iOS framework                                                    |
| `androidApp` | Android application, activities, manifest and entry-point wiring                                                       |
| `iosApp`     | Swift shell, notification delegate, background refresh and AlarmKit/App Intent implementation                          |

Repeating reminders require acknowledgment: **Repeat** advances the current
occurrence to the next future cycle. Checking a repeating reminder finishes the
series. Pending reminders remain visible without catch-up alerts.

Backups contain reminders only. Restore merges by ID and `updatedAt`; a tie
keeps the device copy. Manual backups do not transfer theme/default-level settings.
Import and export support **10 MiB and 10,000 reminders** per file. Oversized
backups are rejected without truncating content or partially merging records.
YAML is readable by its destination/provider, including reminder titles and notes.
Android OS backup includes the database (reminders/settings), excluding runtime
alarm/session preferences; scheduling is rebuilt after restoration.

System notifications and the Android urgent screen show the reminder title and
notes (with localized fallbacks when blank), including over the lock screen.
iOS AlarmKit alerts show the reminder title only (they have no notes/body
field). Snooze / In 1 hour is available without unlocking; Done, Tomorrow and
Repeat require unlocking. Tapping a notification opens the reminder's editor.
Full details are available inside the app on both platforms. On iOS,
AlarmKit's custom secondary App Intent is only delivered after the device's
first unlock following a restart (an OS restriction); until then the system
Stop control and physical buttons can dismiss the alert, but the custom
secondary action cannot stop or run it. That behavior still needs physical
device verification on iOS 26.1+.

If persistence succeeds but scheduling fails, the app preserves the write and
offers **Retry scheduling** on the list. That retries reconciliation, not the write.

## Verification

The host suites contain **121 passing tests**: 71 domain, 44 data, and 6 ViewModel/
lifecycle tests. Android debug/test APK assembly and lint pass. Three instrumented
tests pass on the Android emulator, covering visible notification details, bounded UTF-8
file reads, urgent details while locked and after unlocking, rejection of locked
Done broadcasts, and action access in landscape at 1.8× font scale.

With an Android emulator connected and notifications enabled:

```sh
./gradlew :androidApp:connectedDebugAndroidTest
```

The automatic lock/unlock check requires an emulator without a PIN. It temporarily
enables the swipe lock screen, changes rotation/font scale, and restores those
settings. Use a dedicated test emulator. If Gradle's device connector cannot reach
ADB, the same suite can be run directly:

```sh
./gradlew :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest
adb install -r -g androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r -g androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w com.github.rtgitsrc.reminder.test/androidx.test.runner.AndroidJUnitRunner
```
