import SwiftUI
import NetworkExtension
import OzgurNetCore

@main
struct OzgurNetApp: App {
    @StateObject private var vpn = VPNModel()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(vpn)
        }
    }
}

@MainActor
final class VPNModel: ObservableObject {
    @Published var isOn = false
    @Published var status = "Bağlantı kapalı"
    @Published var warning: String?

    private var manager: NETunnelProviderManager?
    private let providerId = "com.buddyapps.ozgurnet.tunnel"

    init() {
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(statusChanged(_:)),
            name: .NEVPNStatusDidChange,
            object: nil
        )
        load()
    }

    private func load() {
        NETunnelProviderManager.loadAllFromPreferences { [weak self] managers, _ in
            guard let self = self else { return }
            let m = managers?.first ?? NETunnelProviderManager()
            let cfg = NETunnelProviderProtocol()
            cfg.providerBundleIdentifier = self.providerId
            cfg.serverAddress = "ÖzgürNet"
            cfg.providerConfiguration = ["port": 8080, "split": 1]
            m.protocolConfiguration = cfg
            m.localizedDescription = "ÖzgürNet"
            m.isEnabled = true
            m.saveToPreferences { error in
                Task { @MainActor in
                    self.manager = m
                    if let error = error { self.warning = error.localizedDescription }
                    self.sync(m.connection.status)
                }
            }
        }
    }

    func toggle() {
        guard let manager = manager else { return }
        if manager.connection.status == .disconnected {
            status = "Açılıyor..."
            do {
                try manager.connection.startVPNTunnel()
            } catch {
                warning = error.localizedDescription
                status = "Hata"
            }
        } else {
            status = "Kapatılıyor..."
            manager.connection.stopVPNTunnel()
        }
    }

    @objc private func statusChanged(_ note: Notification) {
        guard let connection = note.object as? NEVPNConnection else { return }
        Task { @MainActor in self.sync(connection.status) }
    }

    @MainActor
    private func sync(_ state: NEVPNStatus) {
        switch state {
        case .connected:
            isOn = true
            status = "Bağlantı açık"
        case .connecting:
            isOn = false
            status = "Açılıyor..."
        case .disconnecting:
            isOn = false
            status = "Kapatılıyor..."
        case .disconnected:
            isOn = false
            status = "Bağlantı kapalı"
        case .invalid, .reasserting:
            isOn = false
            status = "Hata"
        @unknown default:
            break
        }
    }
}
