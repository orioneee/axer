#if AXER_ENABLED
import Axer
import AxerCore
import Flutter
import UserNotifications

/// Runs on the channel's serial queue.
final class AxerHandler: @unchecked Sendable {
    private let dart: Dart
    private var requests: [Int64: BridgeRequest] = [:]
    private var mocks: [Int64: BridgeMock] = [:]
    private var sockets: [Int64: BridgeWebSocket] = [:]
    private var stores: [String: BridgeStore] = [:]
    private var notifications = false

    init(_ channel: FlutterMethodChannel) {
        dart = Dart(channel)
    }

    func handle(_ call: FlutterMethodCall, _ result: FlutterResult) {
        let arguments = Arguments(call.arguments)
        if call.method == "localAddress" {
            result(Axer.localAddress)
        } else if call.method == "mock" {
            result(mock(arguments))
        } else if call.method == "mockEdit" {
            result(editResponse(arguments))
        } else if handle(call.method, arguments) || handleTraffic(call.method, arguments) {
            result(nil)
        } else {
            result(FlutterMethodNotImplemented)
        }
    }

    private func handle(_ method: String, _ arguments: Arguments) -> Bool {
        let axer = AxerBridge.shared
        switch method {
        case "start":
            start(arguments)
        case "open":
            if notifications { requestNotificationPermission() }
            Axer.open()
        case "startServer":
            Axer.startServer(port: arguments.int("port"), readOnly: arguments.bool("readOnly"))
        case "stopServer":
            Axer.stopServer()
        case "startMcpServer":
            Axer.startMCPServer(port: arguments.int("port"), readOnly: arguments.bool("readOnly"))
        case "stopMcpServer":
            Axer.stopMCPServer()
        case "log":
            axer.recordLog(
                level: arguments.int32("level"), tag: arguments.optionalString("tag"),
                message: arguments.string("message"), timeMillis: arguments.int64("time")
            )
        case "error":
            axer.recordError(
                name: arguments.string("name"), message: arguments.string("message"),
                stackTrace: arguments.string("stackTrace")
            )
        case "registerDatabase":
            Axer.registerDatabase(at: URL(fileURLWithPath: arguments.string("path")))
        case "registerDatabaseConnection":
            let name = arguments.string("name")
            axer.registerDatabase(name: name, database: DartDatabase(dart, name))
        case "databaseChanged":
            axer.onDatabaseChanged(name: arguments.string("name"))
        case "registerStore":
            let name = arguments.string("name")
            stores[name] = axer.registerStore(
                name: name, group: arguments.string("group"), isEditable: arguments.bool("isEditable"),
                writer: DartStoreWriter(dart, name)
            )
        case "storeUpdate":
            let entries = arguments["entries"] as? [String: Any] ?? [:]
            stores[arguments.string("name")]?.update(entries: entries.mapValues(unwrapData))
        default:
            return false
        }
        return true
    }

    private func handleTraffic(_ method: String, _ arguments: Arguments) -> Bool {
        let id = arguments.int64("id")
        switch method {
        case "requestStart":
            requests[id] = AxerBridge.shared.startRequest(
                method: arguments.string("method"), url: arguments.string("url"), headers: arguments.headers,
                body: arguments.data("body"), bodySize: arguments.int64("bodySize"),
                maxBodySize: arguments.int64("maxBodySize"),
                mock: mocks[id]
            )
        case "mockDone":
            mocks[id] = nil
        case "requestFinish":
            requests.removeValue(forKey: id)?.finish(
                status: arguments.int32("status"), headers: arguments.headers, body: arguments.data("body"),
                bodySize: arguments.int64("bodySize"), contentType: arguments.optionalString("contentType")
            )
        case "requestFail":
            requests.removeValue(forKey: id)?.fail(
                name: arguments.string("name"), message: arguments.string("message"),
                stackTrace: arguments.string("stackTrace")
            )
        case "socketOpen":
            sockets[id] = requests.removeValue(forKey: id)?.openWebSocket(headers: arguments.headers)
        case "socketMessage":
            guard let socket = sockets[id], let data = arguments.data("data") else { break }
            let size = arguments.int32("size"), isOutgoing = arguments.bool("isOutgoing")
            if arguments.bool("isText") {
                socket.onText(data: data, totalSize: size, isOutgoing: isOutgoing)
            } else {
                socket.onBinary(data: data, totalSize: size, isOutgoing: isOutgoing)
            }
        case "socketCloseSent":
            sockets[id]?.onCloseSent(code: arguments.int32("code"), reason: arguments.optionalString("reason"))
        case "socketClosed":
            sockets.removeValue(forKey: id)?
                .onClosed(code: arguments.int32("code"), reason: arguments.optionalString("reason"))
        case "socketFail":
            sockets.removeValue(forKey: id)?.onFailure(message: arguments.string("message"))
        default:
            return false
        }
        return true
    }

    /// What the mock rules want done with a request, or nil to leave it alone.
    private func mock(_ arguments: Arguments) -> [String: Any]? {
        let axer = AxerBridge.shared
        let method = arguments.string("method"), url = arguments.string("url")
        if !arguments.bool("isBodyKnown"), axer.mockReadsBody(method: method, url: url) { return ["needsBody": true] }
        guard let mock = axer.mock(method: method, url: url, body: arguments.data("body")) else { return nil }
        mocks[arguments.int64("id")] = mock
        var reply: [String: Any] = [
            "delay": mock.delayMillis, "isTimeout": mock.isTimeout, "isNoInternet": mock.isNoInternet,
            "editsResponse": mock.editsResponse,
        ]
        reply["target"] = mock.target
        if let answer = mock.answer { reply["answer"] = describe(answer) }
        return reply
    }

    /// Changes to the server's response, or how much of its body is needed to make them.
    private func editResponse(_ arguments: Arguments) -> [String: Any]? {
        let id = arguments.int64("id")
        guard let mock = mocks[id] else { return nil }
        let contentType = arguments.optionalString("contentType"), body = arguments.data("body")
        if body == nil, mock.needsBody(contentType: contentType, size: arguments.int64("size")) {
            return ["maxBodySize": mock.maxEditedBody]
        }
        let answer = mock.changes(contentType: contentType, body: body)
        if let problem = answer.problem { requests[id]?.onMockProblem(problem: problem) }
        return describe(answer)
    }

    private func describe(_ answer: BridgeAnswer) -> [String: Any] {
        var result: [String: Any] = ["headers": answer.headers]
        result["status"] = answer.status
        result["reason"] = answer.reason
        result["body"] = answer.body.map(FlutterStandardTypedData.init(bytes:))
        return result
    }

    /// iOS shows the prompt once per install. It covers the app's own notifications too, so ask for all they may need.
    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { _, _ in }
    }

    private func start(_ arguments: Arguments) {
        // Dart starts again after a hot restart, and what the previous run was waiting for never comes.
        for request in requests.values {
            request.fail(name: "HotRestart", message: "The app was restarted", stackTrace: "")
        }
        for socket in sockets.values { socket.onFailure(message: "The app was restarted") }
        requests = [:]
        mocks = [:]
        sockets = [:]

        notifications = arguments.bool("notifications")
        Axer.start(.init {
            $0.requests = arguments.bool("requests")
            $0.exceptions = arguments.bool("errors")
            $0.logs = arguments.bool("logs")
            $0.databases = arguments.bool("databases")
            $0.storage = arguments.bool("storage")
            $0.secureStorage = arguments.bool("secureStorage")
            $0.notifications = notifications
            $0.appName = arguments.optionalString("appName")
            $0.accessToken = arguments.optionalString("accessToken")
            $0.networkCapture = arguments.bool("urlSession") ? .automatic : .off
            $0.maxBodySize = arguments.int("maxBodySize")
            $0.redactedHeaders = Set(arguments["redactedHeaders"] as? [String] ?? [])
            $0.crashes = arguments.bool("nativeCrashes")
            $0.osLogSubsystems = Set(arguments["osLogSubsystems"] as? [String] ?? [])
        })
    }
}

/// The arguments of a call. What is missing reads as empty.
private struct Arguments {
    private let values: [String: Any]

    init(_ arguments: Any?) { values = arguments as? [String: Any] ?? [:] }

    subscript(name: String) -> Any? { values[name] }
    func optionalString(_ name: String) -> String? { values[name] as? String }
    func string(_ name: String) -> String { optionalString(name) ?? "" }
    func bool(_ name: String) -> Bool { values[name] as? Bool ?? false }
    func int64(_ name: String) -> Int64 { (values[name] as? NSNumber)?.int64Value ?? 0 }
    func int(_ name: String) -> Int { Int(int64(name)) }
    func int32(_ name: String) -> Int32 { Int32(clamping: int64(name)) }
    func data(_ name: String) -> Data? { (values[name] as? FlutterStandardTypedData)?.data }
    var headers: [String: String] { values["headers"] as? [String: String] ?? [:] }
}

private func unwrapData(_ value: Any) -> Any { (value as? FlutterStandardTypedData)?.data ?? value }

private func wrapData(_ value: Any) -> Any { (value as? Data).map(FlutterStandardTypedData.init(bytes:)) ?? value }

/// Calls Dart and waits. Axer asks from its own threads, never from the main one, where Dart runs.
private final class Dart: @unchecked Sendable {
    private static let timeout = 10
    private let channel: FlutterMethodChannel

    init(_ channel: FlutterMethodChannel) { self.channel = channel }

    struct Failure: Error { let message: String }

    func ask(_ method: String, _ arguments: [String: Any]) -> Result<Any?, Failure> {
        let answered = DispatchSemaphore(value: 0)
        let lock = NSLock()
        var reply: Any?
        DispatchQueue.main.async { [channel] in
            channel.invokeMethod(method, arguments: arguments) { value in
                lock.withLock { reply = value }
                answered.signal()
            }
        }
        guard answered.wait(timeout: .now() + .seconds(Self.timeout)) == .success else {
            return .failure(Failure(message: "The app didn't answer in \(Self.timeout) seconds"))
        }
        let value = lock.withLock { reply }
        if let error = value as? FlutterError {
            return .failure(Failure(message: error.message ?? error.code))
        }
        if let object = value as? NSObject, object === FlutterMethodNotImplemented {
            return .failure(Failure(message: "The app doesn't answer"))
        }
        return .success(value)
    }
}

private final class DartDatabase: NSObject, BridgeDatabase {
    private let dart: Dart
    private let name: String

    init(_ dart: Dart, _ name: String) {
        self.dart = dart
        self.name = name
    }

    func execute(sql: String, arguments: [Any]) -> BridgeRows {
        switch dart.ask("databaseQuery", ["name": name, "sql": sql, "arguments": arguments.map(wrapData)]) {
        case .success(let value):
            let reply = value as? [String: Any]
            let rows = reply?["rows"] as? [[Any]] ?? []
            return BridgeRows(
                columns: reply?["columns"] as? [String] ?? [], rows: rows.map { $0.map(unwrapData) }, error: nil
            )
        case .failure(let failure):
            return BridgeRows(columns: [], rows: [], error: failure.message)
        }
    }
}

private final class DartStoreWriter: NSObject, BridgeStoreWriter {
    private let dart: Dart
    private let name: String

    init(_ dart: Dart, _ name: String) {
        self.dart = dart
        self.name = name
    }

    func set(key: String, value: Any) -> String? {
        ask("storeSet", ["name": name, "key": key, "value": wrapData(value)])
    }

    func remove(key: String) -> String? { ask("storeRemove", ["name": name, "key": key]) }

    private func ask(_ method: String, _ arguments: [String: Any]) -> String? {
        if case .failure(let failure) = dart.ask(method, arguments) { return failure.message }
        return nil
    }
}
#endif
