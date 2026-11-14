import Foundation
import Network
import FluxShared

@MainActor
final class FluxVpnViewModel: ObservableObject {
    @Published var subscriptionUrl: String {
        didSet { UserDefaults.standard.set(subscriptionUrl, forKey: "flux_vpn_sub_url") }
    }
    @Published var autoBypass: Bool {
        didSet { UserDefaults.standard.set(autoBypass, forKey: "flux_vpn_auto_bypass") }
    }
    @Published var nodes: [SharedVpnNode] = []
    @Published var pingsMs: [String: Int] = [:]
    @Published var isLoading: Bool = false
    @Published var statusMessage: String = ""
    @Published var activeNodeId: String? = nil
    @Published var isVpnEnabled: Bool = false

    private weak var telegram: FluxTelegramClient?

    init() {
        let savedUrl = UserDefaults.standard.string(forKey: "flux_vpn_sub_url")
        self.subscriptionUrl = (savedUrl?.isEmpty == false ? savedUrl! : SharedPlatform.shared.defaultSubscriptionUrl)
        self.autoBypass = UserDefaults.standard.object(forKey: "flux_vpn_auto_bypass") as? Bool ?? true
    }

    func attachTelegram(_ client: FluxTelegramClient) {
        self.telegram = client
    }

    func refreshServers() async {
        guard !isLoading else { return }
        isLoading = true
        statusMessage = "Загрузка подписки…"
        defer { isLoading = false }

        let target = subscriptionUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        let urlStr = target.isEmpty ? SharedPlatform.shared.defaultSubscriptionUrl : target

        let userAgents = [
            "v2rayNG/1.9.16",
            "HiddifyNext/2.0.5",
            "sing-box/1.10.0",
            "clash-verge/v1.7.7"
        ]

        var parsedNodes: [SharedVpnNode] = []
        var lastError: String?

        for ua in userAgents {
            if let body = await fetchRawSubscription(urlString: urlStr, userAgent: ua) {
                let candidate = SharedSubscriptionParser.shared.parseSubscriptionContent(rawBody: body)
                if !candidate.isEmpty {
                    parsedNodes = candidate
                    break
                }
            } else {
                lastError = "Не удалось загрузить \(urlStr)"
            }
        }

        if parsedNodes.isEmpty {
            nodes = []
            pingsMs = [:]
            statusMessage = lastError ?? "Подписка не содержит серверов"
            return
        }

        nodes = parsedNodes
        statusMessage = "Найдено серверов: \(parsedNodes.count). Замер пинга…"

        var measured: [String: Int] = [:]
        await withTaskGroup(of: (String, Int).self) { group in
            for node in parsedNodes {
                let nodeId = node.id
                let host = node.host
                let port = Int(node.port)
                group.addTask {
                    let ping = await Self.measureTcpLatency(host: host, port: port)
                    return (nodeId, ping)
                }
            }
            for await (id, ping) in group {
                measured[id] = ping
            }
        }

        pingsMs = measured
        nodes = parsedNodes.sorted { a, b in
            let pa = measured[a.id] ?? Int.max
            let pb = measured[b.id] ?? Int.max
            if pa != pb { return pa < pb }
            return a.name.localizedCaseInsensitiveCompare(b.name) == .orderedAscending
        }

        let reachable = nodes.filter { (measured[$0.id] ?? Int.max) < Int.max }.count
        statusMessage = "Готово: \(reachable)/\(nodes.count) доступно"
    }

    func togglePower(_ enable: Bool) async {
        if enable {
            if nodes.isEmpty {
                await refreshServers()
            }
            if let best = bestConnectableNode() {
                await connect(node: best)
            } else if let first = nodes.first {
                statusMessage = "\(first.proxyProtocol.label) — скопируйте ссылку для Streisand/V2Box (на iOS системный TUN требует Apple NetworkExtension)"
                isVpnEnabled = false
            } else {
                isVpnEnabled = false
            }
        } else {
            await disconnect()
        }
    }

    func connect(node: SharedVpnNode) async {
        activeNodeId = node.id
        switch node.proxyProtocol {
        case .mtproto, .socks5, .http:
            guard let telegram else {
                statusMessage = "TDLib ещё инициализируется"
                return
            }
            let ok = await telegram.enableTdProxy(node: node)
            if ok {
                isVpnEnabled = true
                statusMessage = "Telegram подключён через \(node.name) (\(node.proxyProtocol.label))"
            } else {
                isVpnEnabled = false
                statusMessage = "Ошибка применения прокси \(node.name)"
            }
        default:
            isVpnEnabled = false
            statusMessage = "\(node.proxyProtocol.label) (\(node.name)): на iOS откройте в Streisand/V2Box — встроенный TDLib-мост работает напрямую для MTProto/SOCKS5/HTTP"
        }
    }

    func disconnect() async {
        isVpnEnabled = false
        activeNodeId = nil
        await telegram?.disableTdProxies()
        statusMessage = "Прокси / VPN отключён"
    }

    func buildShareUri(for node: SharedVpnNode) -> String {
        if !node.rawUri.isEmpty { return node.rawUri }
        let encodedName = node.name.addingPercentEncoding(withAllowedCharacters: .urlFragmentAllowed) ?? node.name
        switch node.proxyProtocol {
        case .vless:
            return "vless://\(node.uuidOrPassword)@\(node.host):\(node.port)?type=\(node.network)&security=\(node.security)&sni=\(node.sni)#\(encodedName)"
        case .trojan:
            return "trojan://\(node.uuidOrPassword)@\(node.host):\(node.port)?type=\(node.network)&security=\(node.security)&sni=\(node.sni)#\(encodedName)"
        case .socks5:
            return "socks5://\(node.host):\(node.port)#\(encodedName)"
        case .mtproto:
            return "tg://proxy?server=\(node.host)&port=\(node.port)&secret=\(node.secret)"
        default:
            return "\(node.host):\(node.port)"
        }
    }

    private func bestConnectableNode() -> SharedVpnNode? {
        let native = nodes.filter {
            $0.proxyProtocol == .mtproto || $0.proxyProtocol == .socks5 || $0.proxyProtocol == .http
        }
        if let reachable = native.first(where: { (pingsMs[$0.id] ?? Int.max) < Int.max }) {
            return reachable
        }
        return native.first
    }

    private func fetchRawSubscription(urlString: String, userAgent: String) async -> String? {
        guard let url = URL(string: urlString) else { return nil }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: 12)
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue("text/plain, application/json, application/yaml, */*", forHTTPHeaderField: "Accept")
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                return nil
            }
            return String(data: data, encoding: .utf8)?
                .replacingOccurrences(of: "\u{FEFF}", with: "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
        } catch {
            return nil
        }
    }

    private final class PingGate: @unchecked Sendable {
        private let lock = NSLock()
        private var finished = false

        func tryClaim() -> Bool {
            lock.lock()
            defer { lock.unlock() }
            if finished { return false }
            finished = true
            return true
        }
    }

    private nonisolated static func measureTcpLatency(host: String, port: Int) async -> Int {
        guard let nwPort = NWEndpoint.Port(rawValue: UInt16(clamping: port)) else { return Int.max }
        return await withCheckedContinuation { continuation in
            let queue = DispatchQueue(label: "com.flux.ping.\(host).\(port)")
            let connection = NWConnection(host: NWEndpoint.Host(host), port: nwPort, using: .tcp)
            let start = DispatchTime.now()
            let gate = PingGate()

            let finish: @Sendable (Int) -> Void = { ms in
                guard gate.tryClaim() else { return }
                connection.cancel()
                continuation.resume(returning: ms)
            }

            connection.stateUpdateHandler = { state in
                switch state {
                case .ready:
                    let elapsedNs = DispatchTime.now().uptimeNanoseconds - start.uptimeNanoseconds
                    finish(max(1, Int(elapsedNs / 1_000_000)))
                case .failed, .cancelled:
                    finish(Int.max)
                default:
                    break
                }
            }
            connection.start(queue: queue)
            queue.asyncAfter(deadline: .now() + 2.5) {
                finish(Int.max)
            }
        }
    }
}
