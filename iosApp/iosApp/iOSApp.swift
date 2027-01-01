import SwiftUI
import UserNotifications
import BackgroundTasks
import UIKit
import ComposeApp

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea(.all)
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    private let alarmKitBridge = AlarmKitBridge()
    private var foregroundRefresh: IosBackgroundWork?
    private var handledInitialActivation = false

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        // Koin, Room, scheduler bridges and action handlers are ready before any
        // launch task, notification response or background task runs.
        MainViewControllerKt.startIosKoin(urgentBridge: alarmKitBridge)
        UNUserNotificationCenter.current().delegate = self
        registerBackgroundRefresh()
        return true
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        MainViewControllerKt.startIosKoin(urgentBridge: alarmKitBridge)
        IosNotificationResponseHandler.shared.handleResponse(response: response) {
            completionHandler()
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound, .list])
    }

    private func registerBackgroundRefresh() {
        BGTaskScheduler.shared.register(
            forTaskWithIdentifier: "com.github.rtgitsrc.reminder.refresh",
            using: nil
        ) { task in
            MainViewControllerKt.startIosKoin(urgentBridge: self.alarmKitBridge)
            let work = IosBackgroundRefresh.shared.run { success in
                task.expirationHandler = nil
                task.setTaskCompleted(success: success.boolValue)
                self.scheduleBackgroundRefresh()
            }
            task.expirationHandler = { work.cancel() }
        }
        scheduleBackgroundRefresh()
    }

    func applicationDidBecomeActive(_ application: UIApplication) {
        MainViewControllerKt.startIosKoin(urgentBridge: alarmKitBridge)
        // The Compose root reconciles on initial launch; refresh on later activations.
        if handledInitialActivation {
            runForegroundRefresh()
        } else {
            handledInitialActivation = true
        }
    }

    func applicationDidEnterBackground(_ application: UIApplication) {
        foregroundRefresh?.cancel()
        foregroundRefresh = nil
    }

    func applicationSignificantTimeChange(_ application: UIApplication) {
        MainViewControllerKt.startIosKoin(urgentBridge: alarmKitBridge)
        runForegroundRefresh()
    }

    private func runForegroundRefresh() {
        foregroundRefresh?.cancel()
        foregroundRefresh = IosBackgroundRefresh.shared.run { _ in }
    }

    private func scheduleBackgroundRefresh() {
        let request = BGAppRefreshTaskRequest(identifier: "com.github.rtgitsrc.reminder.refresh")
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
}

struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(urgentBridge: AlarmKitBridge())
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
