import Foundation
import UserNotifications
import AppIntents
import ComposeApp
import AlarmKit
import SwiftUI

/**
 * AlarmKit is a Swift-only API. The Kotlin side only sees IosUrgentAlarmBridge.
 * Every entry point reports success/failure so Kotlin can fall back to a
 * Time Sensitive notification within the 64-notification window.
 */
final class AlarmKitBridge: NSObject, IosUrgentAlarmBridge {

    func isAvailable() -> Bool {
        if #available(iOS 26.0, *) {
            return true
        }
        return false
    }

    func isAuthorized() -> Bool {
        guard #available(iOS 26.0, *) else { return false }
        return AlarmKitSupport.shared.isAuthorized
    }

    func requestAuthorization(callback: IosAlarmCompletion) {
        guard #available(iOS 26.0, *) else {
            callback.complete(success: false)
            return
        }
        AlarmKitSupport.shared.requestAuthorization { callback.complete(success: $0) }
    }

    func schedule(
        id: String,
        revision: String,
        epochMillis: Int64,
        title: String,
        isRepeating: Bool,
        callback: IosAlarmCompletion
    ) {
        guard #available(iOS 26.0, *) else {
            callback.complete(success: false)
            return
        }
        AlarmKitSupport.shared.schedule(
            id: id,
            revision: revision,
            epochMillis: epochMillis,
            title: title,
            isRepeating: isRepeating,
            callback: { callback.complete(success: $0) }
        )
    }

    func cancel(id: String) {
        guard #available(iOS 26.0, *) else { return }
        AlarmKitSupport.shared.cancel(id: id)
    }

    func scheduledIds() -> [String] {
        guard #available(iOS 26.0, *) else { return [] }
        return (try? AlarmManager.shared.alarms.map { $0.id.uuidString.lowercased() }) ?? []
    }
}

/**
 * Thin wrapper around AlarmKit. Stop leaves the reminder Pending; the secondary
 * button runs an App Intent that calls the shared Kotlin action.
 */
@available(iOS 26.0, *)
final class AlarmKitSupport {
    static let shared = AlarmKitSupport()

    var isAuthorized: Bool { AlarmManager.shared.authorizationState == .authorized }

    func requestAuthorization(callback: @escaping (Bool) -> Void) {
        Task {
            do {
                callback(try await AlarmManager.shared.requestAuthorization() == .authorized)
            } catch {
                callback(false)
            }
        }
    }

    func schedule(
        id: String,
        revision: String,
        epochMillis: Int64,
        title: String,
        isRepeating: Bool,
        callback: @escaping (Bool) -> Void
    ) {
        guard let uuid = UUID(uuidString: id), isAuthorized else {
            callback(false)
            return
        }
        Task {
            do {
                let alert = AlarmPresentation.Alert(
                    title: "Reminder",
                    stopButton: AlarmButton(text: "Stop", textColor: .white, systemImageName: "stop.fill"),
                    secondaryButton: AlarmButton(
                        text: isRepeating ? "Repeat" : "In 1 hour",
                        textColor: .white,
                        systemImageName: isRepeating ? "repeat" : "clock"
                    ),
                    secondaryButtonBehavior: .custom
                )
                let attributes = AlarmAttributes(
                    presentation: AlarmPresentation(alert: alert),
                    metadata: ReminderAlarmMetadata(),
                    tintColor: Color(red: 0.72, green: 0.66, blue: 0.89)
                )
                let secondary = AlarmActionIntent(
                    reminderId: id,
                    revision: revision,
                    action: isRepeating ? "repeat" : "snooze_hour"
                )
                if isRepeating {
                    let configuration = AlarmManager.AlarmConfiguration(
                        schedule: .fixed(Date(timeIntervalSince1970: Double(epochMillis) / 1000)),
                        attributes: attributes,
                        secondaryIntent: secondary
                    )
                    _ = try await AlarmManager.shared.schedule(id: uuid, configuration: configuration)
                } else {
                    let configuration = AlarmManager.AlarmConfiguration(
                        schedule: .fixed(Date(timeIntervalSince1970: Double(epochMillis) / 1000)),
                        attributes: attributes,
                        secondaryIntent: AlarmSnoozeIntent(reminderId: id, revision: revision)
                    )
                    _ = try await AlarmManager.shared.schedule(id: uuid, configuration: configuration)
                }
                callback(true)
            } catch {
                try? AlarmManager.shared.cancel(id: uuid)
                callback(false)
            }
        }
    }

    func cancel(id: String) {
        guard let uuid = UUID(uuidString: id) else { return }
        try? AlarmManager.shared.cancel(id: uuid)
    }
}

@available(iOS 26.0, *)
struct ReminderAlarmMetadata: AlarmMetadata {}

struct AlarmActionIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Reminder action"
    static var authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Reminder id")
    var reminderId: String

    @Parameter(title: "Revision")
    var revision: String

    @Parameter(title: "Action")
    var action: String

    init() {}

    init(reminderId: String, revision: String, action: String) {
        self.reminderId = reminderId
        self.revision = revision
        self.action = action
    }

    func perform() async throws -> some IntentResult {
        MainViewControllerKt.initIosKoin(urgentBridge: AlarmKitBridge())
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
    static var title: LocalizedStringResource = "Snooze reminder"
    static var authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed

    @Parameter(title: "Reminder id") var reminderId: String
    @Parameter(title: "Revision") var revision: String

    init() {}
    init(reminderId: String, revision: String) {
        self.reminderId = reminderId
        self.revision = revision
    }

    func perform() async throws -> some IntentResult {
        MainViewControllerKt.initIosKoin(urgentBridge: AlarmKitBridge())
        await withCheckedContinuation { continuation in
            IosAppIntentHandler.shared.perform(
                reminderId: reminderId, revision: revision, action: "snooze_hour"
            ) { continuation.resume() }
        }
        return .result()
    }
}
