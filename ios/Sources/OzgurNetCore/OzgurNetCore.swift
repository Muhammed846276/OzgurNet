import Foundation
import Network

/// OzgurNetCore: yerel (sunucusuz) DPI-bypass proxy çekirdeği.
/// iOS'ta tam uygulama için Network Extension (NEAppProxyProvider / PacketTunnel)
/// yetkisi ve Xcode imzalama gerekir. Bu paket, o extension içinde kullanılabilecek
/// yerel proxy çekirdeğini API olarak sunar.
public final class OzgurNetProxy {
    public struct Config {
        public var host: String
        public var port: UInt16
        public var split: Int
        public init(host: String = "127.0.0.1", port: UInt16 = 8080, split: Int = 1) {
            self.host = host
            self.port = port
            self.split = max(1, split)
        }
    }

    private let config: Config
    private var listener: NWListener?
    private let queue = DispatchQueue(label: "ozgurnet.proxy")
    public private(set) var isRunning: Bool = false

    public init(config: Config = Config()) {
        self.config = config
    }

    public func start() throws {
        guard !isRunning else { return }
        let params = NWParameters.tcp
        let port = NWEndpoint.Port(rawValue: config.port)!
        let listener = try NWListener(using: params, on: port)
        self.listener = listener
        listener.newConnectionHandler = { [weak self] conn in
            self?.handle(connection: conn)
        }
        listener.stateUpdateHandler = { [weak self] state in
            if case .ready = state { self?.isRunning = true }
            if case .failed = state { self?.isRunning = false }
        }
        listener.start(queue: queue)
        isRunning = true
    }

    public func stop() {
        listener?.cancel()
        listener = nil
        isRunning = false
    }

    private func handle(connection: NWConnection) {
        connection.start(queue: queue)
        receiveHeaders(on: connection, buffer: Data())
    }

    private func receiveHeaders(on conn: NWConnection, buffer: Data) {
        conn.receive(minimumIncompleteLength: 1, maximumLength: 4096) { [weak self] data, _, isComplete, error in
            guard let self = self else { return }
            if let error = error { print("recv error: \(error)"); conn.cancel(); return }
            var buf = buffer
            if let data = data { buf.append(data) }
            if let range = buf.range(of: Data("\r\n\r\n".utf8)) {
                let headerData = buf.subdata(in: 0..<range.upperBound)
                let rest = buf.subdata(in: range.upperBound..<buf.count)
                self.processRequest(header: headerData, rest: rest, client: conn)
            } else if isComplete {
                conn.cancel()
            } else if buf.count > 65536 {
                conn.cancel()
            } else {
                self.receiveHeaders(on: conn, buffer: buf)
            }
        }
    }

    private func processRequest(header: Data, rest: Data, client: NWConnection) {
        guard let headerStr = String(data: header, encoding: .isoLatin1) else { client.cancel(); return }
        let lines = headerStr.components(separatedBy: "\r\n")
        guard let first = lines.first else { client.cancel(); return }
        let parts = first.split(separator: " ", maxSplits: 2).map(String.init)
        guard parts.count >= 2 else { client.cancel(); return }
        let method = parts[0].uppercased()
        let target = parts[1]

        if method == "CONNECT" {
            let hp = parseHostPort(target, defaultPort: 443)
            connectRemote(host: hp.host, port: hp.port) { [weak self] remote in
                guard let self = self, let remote = remote else { client.cancel(); return }
                let ok = Data("HTTP/1.1 200 Connection Established\r\n\r\n".utf8)
                client.send(content: ok, completion: .contentProcessed { _ in
                    self.bridge(client: client, remote: remote, splitFirst: true, initial: nil)
                })
            }
        } else {
            // plain HTTP
            var host = ""
            var port: UInt16 = 80
            var path = target
            if target.lowercased().hasPrefix("http://"), let url = URL(string: target), let h = url.host {
                host = h
                port = UInt16(url.port ?? 80)
                path = url.path.isEmpty ? "/" : url.path
                if let q = url.query { path += "?" + q }
            } else {
                for ln in lines.dropFirst() {
                    if ln.lowercased().hasPrefix("host:") {
                        let v = String(ln.dropFirst(5)).trimmingCharacters(in: .whitespaces)
                        let hp = parseHostPort(v, defaultPort: 80)
                        host = hp.host; port = hp.port
                        break
                    }
                }
            }
            guard !host.isEmpty else { client.cancel(); return }
            connectRemote(host: host, port: port) { [weak self] remote in
                guard let self = self, let remote = remote else { client.cancel(); return }
                var req = "\(method) \(path) HTTP/1.1\r\n"
                var hasHost = false
                for ln in lines.dropFirst() {
                    if ln.isEmpty { continue }
                    let low = ln.lowercased()
                    if low.hasPrefix("proxy-connection:") || low.hasPrefix("connection:") { continue }
                    if low.hasPrefix("host:") { hasHost = true }
                    req += ln + "\r\n"
                }
                if !hasHost { req += "Host: \(host)\r\n" }
                req += "Connection: close\r\n\r\n"
                var out = Data(req.utf8)
                out.append(rest)
                remote.send(content: out, completion: .contentProcessed { _ in
                    self.bridge(client: client, remote: remote, splitFirst: false, initial: nil)
                })
            }
        }
    }

    private func connectRemote(host: String, port: UInt16, completion: @escaping (NWConnection?) -> Void) {
        guard let nwPort = NWEndpoint.Port(rawValue: port) else { completion(nil); return }
        let remote = NWConnection(host: NWEndpoint.Host(host), port: nwPort, using: .tcp)
        remote.stateUpdateHandler = { state in
            switch state {
            case .ready:
                remote.stateUpdateHandler = nil
                completion(remote)
            case .failed, .cancelled:
                completion(nil)
            default: break
            }
        }
        remote.start(queue: queue)
    }

    private func bridge(client: NWConnection, remote: NWConnection, splitFirst: Bool, initial: Data?) {
        pipe(from: client, to: remote, splitFirst: splitFirst)
        pipe(from: remote, to: client, splitFirst: false)
    }

    private func pipe(from: NWConnection, to: NWConnection, splitFirst: Bool) {
        var first = splitFirst
        func loop() {
            from.receive(minimumIncompleteLength: 1, maximumLength: 16384) { [weak self] data, _, isComplete, error in
                guard let self = self else { return }
                if let data = data, !data.isEmpty {
                    if first {
                        first = false
                        self.sendSplit(data: data, to: to) { loop() }
                        return
                    } else {
                        to.send(content: data, completion: .contentProcessed { _ in loop() })
                        return
                    }
                }
                if isComplete || error != nil {
                    to.send(content: nil, isComplete: true, completion: .contentProcessed { _ in
                        to.cancel()
                    })
                }
            }
        }
        loop()
    }

    private func sendSplit(data: Data, to: NWConnection, done: @escaping () -> Void) {
        var off = 0
        let chunk = config.split
        func step() {
            if off >= data.count { done(); return }
            let end = min(off + chunk, data.count)
            let slice = data.subdata(in: off..<end)
            off = end
            to.send(content: slice, completion: .contentProcessed { _ in step() })
        }
        step()
    }

    private func parseHostPort(_ target: String, defaultPort: UInt16) -> (host: String, port: UInt16) {
        let s = target.trimmingCharacters(in: .whitespaces)
        if s.hasPrefix("[") , let rb = s.firstIndex(of: "]") {
            let host = String(s[s.index(after: s.startIndex)..<rb])
            let rest = String(s[s.index(after: rb)...])
            if rest.hasPrefix(":"), let p = UInt16(rest.dropFirst()) { return (host, p) }
            return (host, defaultPort)
        }
        if let idx = s.lastIndex(of: ":"), s.filter({$0 == ":"}).count == 1 {
            let host = String(s[..<idx])
            if let p = UInt16(s[s.index(after: idx)...]) { return (host, p) }
        }
        return (s, defaultPort)
    }
}
