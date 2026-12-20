import Foundation

struct RealtimePostgresEvent {
    let table: String
    let eventType: String
    let record: [String: Any]
}

struct RealtimeBroadcastEvent {
    let event: String
    let payload: [String: Any]
}

final class SupabaseRealtimeSubscription {
    let topic: String
    let table: String?
    let filter: String?
    private let accessTokenProvider: () -> String?
    private var webSocketTask: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var heartbeatTask: Task<Void, Never>?
    private var refCounter: Int = 1
    private var isClosed = false
    private var isJoined = false
    private var pendingBroadcasts: [String] = []

    var onPostgresChange: ((RealtimePostgresEvent) -> Void)?
    var onBroadcast: ((RealtimeBroadcastEvent) -> Void)?

    init(
        topic: String,
        table: String? = nil,
        filter: String? = nil,
        accessTokenProvider: @escaping () -> String?
    ) {
        self.topic = topic
        self.table = table
        self.filter = filter
        self.accessTokenProvider = accessTokenProvider
    }

    func connect() {
        isClosed = false
        guard webSocketTask == nil else { return }

        var wsBase = HomEaseConfig.supabaseURL
            .replacingOccurrences(of: "https://", with: "wss://")
            .replacingOccurrences(of: "http://", with: "ws://")
        wsBase += "/realtime/v1/websocket?apikey=\(HomEaseConfig.supabaseAnonKey)&vsn=1.0.0"
        if let token = accessTokenProvider(), !token.isEmpty {
            wsBase += "&token=\(token)"
        }
        guard let url = URL(string: wsBase) else { return }

        let task = URLSession.shared.webSocketTask(with: url)
        self.webSocketTask = task
        task.resume()
        sendJoin(on: task)
        startHeartbeat(on: task)
        startReceiving(on: task)
    }

    func disconnect() {
        isClosed = true
        isJoined = false
        heartbeatTask?.cancel()
        receiveTask?.cancel()
        webSocketTask?.cancel(with: .normalClosure, reason: nil)
        webSocketTask = nil
    }

    func sendBroadcast(event: String, payload: [String: Any]) {
        let channelTopic = topic.hasPrefix("realtime:") ? topic : "realtime:\(topic)"
        refCounter += 1
        let envelope: [String: Any] = [
            "topic": channelTopic,
            "event": "broadcast",
            "payload": [
                "type": "broadcast",
                "event": event,
                "payload": payload
            ],
            "ref": "\(refCounter)"
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: envelope),
              let text = String(data: data, encoding: .utf8) else { return }

        if let task = webSocketTask, isJoined {
            task.send(.string(text)) { _ in }
        } else {
            pendingBroadcasts.append(text)
            connect()
        }
    }

    private func sendJoin(on task: URLSessionWebSocketTask) {
        let channelTopic = topic.hasPrefix("realtime:") ? topic : "realtime:\(topic)"
        var config: [String: Any] = [
            "broadcast": ["ack": true, "self": false]
        ]
        if let table {
            var change: [String: Any] = [
                "event": "*",
                "schema": "public",
                "table": table
            ]
            if let filter, !filter.isEmpty {
                change["filter"] = filter
            }
            config["postgres_changes"] = [change]
        }

        var joinPayload: [String: Any] = ["config": config]
        if let token = accessTokenProvider(), !token.isEmpty {
            joinPayload["access_token"] = token
        }

        refCounter += 1
        let msg: [String: Any] = [
            "topic": channelTopic,
            "event": "phx_join",
            "payload": joinPayload,
            "ref": "\(refCounter)"
        ]
        if let data = try? JSONSerialization.data(withJSONObject: msg),
           let text = String(data: data, encoding: .utf8) {
            task.send(.string(text)) { _ in }
        }
    }

    private func startHeartbeat(on task: URLSessionWebSocketTask) {
        heartbeatTask?.cancel()
        heartbeatTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 25_000_000_000)
                guard let self, !self.isClosed else { break }
                self.refCounter += 1
                let hb: [String: Any] = [
                    "topic": "phoenix",
                    "event": "heartbeat",
                    "payload": [:],
                    "ref": "\(self.refCounter)"
                ]
                if let data = try? JSONSerialization.data(withJSONObject: hb),
                   let text = String(data: data, encoding: .utf8) {
                    task.send(.string(text)) { _ in }
                }
            }
        }
    }

    private func startReceiving(on task: URLSessionWebSocketTask) {
        receiveTask?.cancel()
        receiveTask = Task { [weak self] in
            while !Task.isCancelled {
                do {
                    let message = try await task.receive()
                    switch message {
                    case .string(let text):
                        self?.handleMessage(text)
                    case .data(let data):
                        if let text = String(data: data, encoding: .utf8) {
                            self?.handleMessage(text)
                        }
                    @unknown default:
                        break
                    }
                } catch {
                    guard let self, !self.isClosed else { return }
                    self.isJoined = false
                    self.webSocketTask = nil
                    try? await Task.sleep(nanoseconds: 3_000_000_000)
                    if !self.isClosed {
                        self.connect()
                    }
                    return
                }
            }
        }
    }

    private func handleMessage(_ text: String) {
        guard let data = text.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let event = json["event"] as? String else { return }

        let payload = json["payload"] as? [String: Any] ?? [:]

        if event == "phx_reply" {
            let status = payload["status"] as? String
            if status == "ok" {
                isJoined = true
                let queued = pendingBroadcasts
                pendingBroadcasts.removeAll()
                for q in queued {
                    webSocketTask?.send(.string(q)) { _ in }
                }
            }
            return
        }

        if event == "broadcast" {
            let broadcastName = payload["event"] as? String ?? ""
            let inner = payload["payload"] as? [String: Any] ?? [:]
            onBroadcast?(RealtimeBroadcastEvent(event: broadcastName, payload: inner))
            return
        }

        if event == "postgres_changes" {
            let dataObj = payload["data"] as? [String: Any] ?? payload
            let tableName = (dataObj["table"] as? String) ?? table ?? ""
            let typeName = (dataObj["type"] as? String) ?? "UPDATE"
            let record = (dataObj["record"] as? [String: Any]) ?? (dataObj["new"] as? [String: Any]) ?? [:]
            if !record.isEmpty {
                onPostgresChange?(RealtimePostgresEvent(table: tableName, eventType: typeName, record: record))
            }
        }
    }
}
