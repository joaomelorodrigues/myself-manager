import SwiftUI
import UIKit
import Shared

@main
struct iOSApp: App {
    init() {
        // Background-task handlers and the notification delegate must exist before
        // the app finishes launching.
        IosApp.shared.onLaunch()
    }

    var body: some Scene {
        WindowGroup {
            ComposeView()
                // Compose draws edge to edge and handles insets and the keyboard itself.
                .ignoresSafeArea()
                // An invite's link (myselfmanager://join?…), from a message or a QR code.
                .onOpenURL { url in IosApp.shared.open(url: url.absoluteString) }
        }
    }
}

/// The whole app UI, written in Compose Multiplatform (`shared` module).
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
