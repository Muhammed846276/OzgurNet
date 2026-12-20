import Foundation
import Network
import NetworkExtension
import OzgurNetCore

final class PacketTunnelProvider: NEPacketTunnelProvider {
    private var proxy: OzgurNetProxy?

    override func startTunnel(options: [String: Any]? = nil,
                              completionHandler: @escaping (Error?) -> Void) {
        var conf: [String: Any] = options ?? [:]
        if let proto = protocolConfiguration as? NETunnelProviderProtocol,
           let extra = proto.providerConfiguration {
            for (k, v) in extra { conf[k] = v }
        }

        let port = UInt16(conf["port"] as? Int ?? 8080) ?? 8080
        let split = conf["split"] as? Int ?? 1

        let proxy = OzgurNetProxy(config: .init(host: "127.0.0.1", port: port, split: split))
        do {
            try proxy.start()
            self.proxy = proxy
        } catch {
            completionHandler(error)
            return
        }

        let settings = NEPacketTunnelNetworkSettings(tunnelRemoteAddress: "127.0.0.1")

        // Yalnızca kendi tunel alt ağı; diğer trafik doğrudan çıkar.
        let ipv4 = NEIPv4Settings(addresses: ["10.8.0.2"], subnetMasks: ["255.255.255.252"])
        ipv4.includedRoutes = [NEIPv4Route(destinationAddress: "10.8.0.0", subnetMask: "255.255.255.252")]
        settings.ipv4Settings = ipv4

        // HTTP/HTTPS trafiğini yerel DPI-bypass proxy'ye yönlendir.
        let proxySettings = NEProxySettings()
        proxySettings.httpEnabled = true
        proxySettings.httpServer = "127.0.0.1"
        proxySettings.httpPort = Int(port)
        proxySettings.httpsEnabled = true
        proxySettings.httpsServer = "127.0.0.1"
        proxySettings.httpsPort = Int(port)
        proxySettings.excludeSimpleHostnames = true
        settings.proxySettings = proxySettings

        setTunnelNetworkSettings(settings) { error in
            completionHandler(error)
        }
    }

    override func stopTunnel(with reason: NEProviderStopReason,
                             completionHandler: @escaping () -> Void) {
        proxy?.stop()
        proxy = nil
        completionHandler()
    }
}
