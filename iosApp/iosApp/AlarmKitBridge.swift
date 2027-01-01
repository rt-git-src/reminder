import Foundation
import UserNotifications
import AppIntents
import ComposeApp
import SwiftUI
#if canImport(AlarmKit)
import AlarmKit
#endif

/**
 * AlarmKit is a Swift-only API. The Kotlin side only sees IosUrgentAlarmBridge.
 * Every entry point reports success/failure so Kotlin can fall back to a
 * Time Sensitive notification within the 64-notification window.
 */
final class AlarmKitBridge: NSObject, IosUrgentAlarmBridge {

    func isAvailable() -> Bool {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            return true
        }
        #endif
        return false
    }

    func isAuthorized() -> Bool {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            return AlarmKitSupport.shared.isAuthorized
        }
        #endif
        return false
    }

    func requestAuthorization(callback: IosAlarmCompletion) {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            AlarmKitSupport.shared.requestAuthorization { success, error in
                callback.complete(success: success, error: error)
            }
            return
        }
        #endif
        callback.complete(success: false, error: "AlarmKit is unavailable on this iOS version.")
    }

    func schedule(
        id: String,
        revision: String,
        epochMillis: Int64,
        title: String,
        isRepeating: Bool,
        callback: IosAlarmCompletion
    ) {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            AlarmKitSupport.shared.schedule(
                id: id,
                revision: revision,
                epochMillis: epochMillis,
                title: title,
                isRepeating: isRepeating
            ) { success, error in
                callback.complete(success: success, error: error)
            }
            return
        }
        #endif
        callback.complete(success: false, error: "AlarmKit is unavailable on this iOS version.")
    }

    func cancel(id: String) {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            AlarmKitSupport.shared.cancel(id: id)
        }
        #endif
    }

    func scheduledIds() -> [String] {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            return AlarmKitSupport.shared.scheduledIds()
        }
        #endif
        return []
    }

    func alertingIds() -> [String] {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            return AlarmKitSupport.shared.alertingIds()
        }
        #endif
        return []
    }

    func scheduledRevisions() -> [String: String] {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            return AlarmKitSupport.shared.scheduledRevisions()
        }
        #endif
        return [:]
    }
}

/// Resolve localization keys in-process before handing literal text to the
/// system AlarmKit UI. A `.strings` key can otherwise resolve against the wrong
/// bundle/table in the system alert process (especially after a reboot/update).
private func resolvedLocalizedResource(_ key: String) -> LocalizedStringResource {
    LocalizedStringResource(
        stringLiteral: Bundle.main.localizedString(forKey: key, value: nil, table: nil)
    )
}

private let alarmKitRevisionKeyPrefix = "com.github.rtgitsrc.reminder.alarmkit.revision."

private func alarmKitRevisionKey(for id: UUID) -> String {
    alarmKitRevisionKeyPrefix + id.uuidString.lowercased()
}

#if canImport(AlarmKit)
/**
 * Thin wrapper around AlarmKit. Stop leaves the reminder Pending; the secondary
 * button runs an App Intent that calls the shared Kotlin action.
 */
@available(iOS 26.0, *)
final class AlarmKitSupport {
    static let shared = AlarmKitSupport()

    var isAuthorized: Bool { AlarmManager.shared.authorizationState == .authorized }

    func requestAuthorization(completion: @escaping (Bool, String?) -> Void) {
        Task {
            do {
                let state = try await AlarmManager.shared.requestAuthorization()
                completion(
                    state == .authorized,
                    state == .authorized ? nil : "AlarmKit authorization was not granted."
                )
            } catch {
                completion(false, error.localizedDescription)
            }
        }
    }

    func schedule(
        id: String,
        revision: String,
        epochMillis: Int64,
        title: String,
        isRepeating: Bool,
        completion: @escaping (Bool, String?) -> Void
    ) {
        guard let uuid = UUID(uuidString: id) else {
            completion(false, "Reminder id is not a valid AlarmKit identifier.")
            return
        }
        guard isAuthorized else {
            completion(false, "AlarmKit is not authorized.")
            return
        }

        let trimmedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let alertTitle: LocalizedStringResource = trimmedTitle.isEmpty
            ? resolvedLocalizedResource("notification_no_title")
            : LocalizedStringResource(stringLiteral: trimmedTitle)
        let secondaryTitle = resolvedLocalizedResource(
            isRepeating ? "alarm_repeat" : "alarm_snooze_hour"
        )

        let secondaryButton = AlarmButton(
            text: secondaryTitle,
            textColor: .white,
            systemImageName: isRepeating ? "repeat" : "clock"
        )
        let alert: AlarmPresentation.Alert
        if #available(iOS 26.1, *) {
            // On iOS 26.1+ the system supplies its own stop control and the
            // stopButton initializer is deprecated.
            //
            // The secondary button stays `.custom` because `.countdown` only
            // supports a fixed relative snooze duration, while Repeat must move
            // the series to its absolute next occurrence (and the app has no
            // AlarmKit countdown Live Activity widget). The secondary intent is
            // therefore the only place the alarm can be stopped; both intents
            // call stopRingingAlarm synchronously before any other work. iOS
            // does not run secondary intents until after first unlock, so a
            // custom button cannot stop the alarm before that point; this is a
            // platform limitation to verify on device (system Stop and physical
            // buttons still dismiss the alert).
            alert = AlarmPresentation.Alert(
                title: alertTitle,
                secondaryButton: secondaryButton,
                secondaryButtonBehavior: .custom
            )
        } else {
            alert = AlarmPresentation.Alert(
                title: alertTitle,
                stopButton: AlarmButton(
                    text: resolvedLocalizedResource("alarm_stop"),
                    textColor: .white,
                    systemImageName: "stop.fill"
                ),
                secondaryButton: secondaryButton,
                secondaryButtonBehavior: .custom
            )
        }
        let attributes = AlarmAttributes(
            presentation: AlarmPresentation(alert: alert),
            metadata: ReminderAlarmMetadata(revision: revision),
            tintColor: Color(red: 0.72, green: 0.66, blue: 0.89)
        )

        let secondaryIntent: any LiveActivityIntent
        if isRepeating {
            secondaryIntent = AlarmActionIntent(
                reminderId: id,
                revision: revision,
                action: "repeat"
            )
        } else {
            secondaryIntent = AlarmSnoozeIntent(
                reminderId: id,
                revision: revision
            )
        }

        let date = Date(timeIntervalSince1970: Double(epochMillis) / 1000.0)
        let configuration = AlarmManager.AlarmConfiguration.alarm(
            schedule: .fixed(date),
            attributes: attributes,
            // AlarmKit's Stop control stops the alarm itself. stopIntent is only
            // an additional action, and Stop must leave the reminder Pending, so
            // there is no app work to attach here.
            stopIntent: nil,
            secondaryIntent: secondaryIntent
        )

        Task {
            do {
                // Replace any existing registration deterministically so the old
                // revision cannot alert alongside the new one. stop() silences an
                // already alerting alarm; cancel() removes any remaining schedule.
                removeAlarm(id: uuid)
                _ = try await AlarmManager.shared.schedule(id: uuid, configuration: configuration)
                storeRevision(revision, id: uuid)
                completion(true, nil)
            } catch {
                removeAlarm(id: uuid)
                completion(false, error.localizedDescription)
            }
        }
    }

    func cancel(id: String) {
        guard let uuid = UUID(uuidString: id) else { return }
        removeAlarm(id: uuid)
    }

    private func removeAlarm(id uuid: UUID) {
        try? AlarmManager.shared.stop(id: uuid)
        try? AlarmManager.shared.cancel(id: uuid)
        clearRevision(id: uuid)
    }

    /// AlarmKit's `AlarmManager.alarms` exposes IDs/state/schedule but not the
    /// `AlarmMetadata` payload, so revision trust is persisted alongside the
    /// registration and only reported for alarms the daemon still knows about.
    func scheduledRevisions() -> [String: String] {
        guard let alarms = try? AlarmManager.shared.alarms else { return [:] }
        let liveIds = Set(alarms.map { $0.id.uuidString.lowercased() })
        let defaults = UserDefaults.standard
        // Prune sidecar revisions for alarms the system has already stopped,
        // fired, or otherwise removed from the daemon store.
        let storedKeys = defaults.dictionaryRepresentation().keys.filter {
            $0.hasPrefix(alarmKitRevisionKeyPrefix)
        }
        for key in storedKeys {
            let id = String(key.dropFirst(alarmKitRevisionKeyPrefix.count))
            if !liveIds.contains(id) {
                defaults.removeObject(forKey: key)
            }
        }
        var revisions: [String: String] = [:]
        for alarm in alarms {
            if let revision = storedRevision(id: alarm.id) {
                revisions[alarm.id.uuidString.lowercased()] = revision
            }
        }
        return revisions
    }

    func scheduledIds() -> [String] {
        guard let alarms = try? AlarmManager.shared.alarms else { return [] }
        return alarms.map { $0.id.uuidString.lowercased() }
    }

    func alertingIds() -> [String] {
        guard let alarms = try? AlarmManager.shared.alarms else { return [] }
        return alarms
            .filter { $0.state == .alerting }
            .map { $0.id.uuidString.lowercased() }
    }

    private func storedRevision(id: UUID) -> String? {
        UserDefaults.standard.string(forKey: alarmKitRevisionKey(for: id))
    }

    private func storeRevision(_ revision: String, id: UUID) {
        UserDefaults.standard.set(revision, forKey: alarmKitRevisionKey(for: id))
    }

    private func clearRevision(id: UUID) {
        UserDefaults.standard.removeObject(forKey: alarmKitRevisionKey(for: id))
    }
}

@available(iOS 26.0, *)
struct ReminderAlarmMetadata: AlarmMetadata {
    let revision: String
}
#endif

struct AlarmActionIntent: LiveActivityIntent {
    static var title: LocalizedStringResource {
        resolvedLocalizedResource("alarm_action_intent_title")
    }
    static var authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: resolvedLocalizedResource("alarm_param_reminder_id"))
    var reminderId: String

    @Parameter(title: resolvedLocalizedResource("alarm_param_revision"))
    var revision: String

    @Parameter(title: resolvedLocalizedResource("alarm_param_action"))
    var action: String

    init() {}

    init(reminderId: String, revision: String, action: String) {
        self.reminderId = reminderId
        self.revision = revision
        self.action = action
    }

    func perform() async throws -> some IntentResult {
        stopRingingAlarm(id: reminderId)
        MainViewControllerKt.startIosKoin(urgentBridge: AlarmKitBridge())
        await withCheckedContinuation { continuation in
            IosAppIntentHandler.shared.perform(
                reminderId: reminderId,
                revision: revision,
                action: action
            ) { continuation.resume() }
        }
        return .result()
    }
}

// Snoozing is deliberately the only unauthenticated reminder mutation.
struct AlarmSnoozeIntent: LiveActivityIntent {
    static var title: LocalizedStringResource {
        resolvedLocalizedResource("alarm_snooze_intent_title")
    }
    static var authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed

    @Parameter(title: resolvedLocalizedResource("alarm_param_reminder_id"))
    var reminderId: String
    @Parameter(title: resolvedLocalizedResource("alarm_param_revision"))
    var revision: String

    init() {}
    init(reminderId: String, revision: String) {
        self.reminderId = reminderId
        self.revision = revision
    }

    func perform() async throws -> some IntentResult {
        stopRingingAlarm(id: reminderId)
        MainViewControllerKt.startIosKoin(urgentBridge: AlarmKitBridge())
        await withCheckedContinuation { continuation in
            IosAppIntentHandler.shared.perform(
                reminderId: reminderId, revision: revision, action: "snooze_hour"
            ) { continuation.resume() }
        }
        return .result()
    }
}

/// A custom AlarmKit secondary button does not automatically stop the alert,
/// so its App Intent must silence the ringing alarm synchronously before
/// anything else can fail or suspend. This runs only once iOS invokes the
/// intent (after first unlock following a restart).
private func stopRingingAlarm(id: String) {
    #if canImport(AlarmKit)
    if #available(iOS 26.0, *), let uuid = UUID(uuidString: id) {
        try? AlarmManager.shared.stop(id: uuid)
        UserDefaults.standard.removeObject(forKey: alarmKitRevisionKey(for: uuid))
    }
    #endif
}
