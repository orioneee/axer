#if AXER_ENABLED
import AxerCore
import Foundation

/// Records `URLSessionWebSocketTask`s. They bypass `URLProtocol` and their delegate never sees messages,
/// so the task's public methods are wrapped; each wrapper calls the original with the same arguments.
enum WebSocketCapture {
    private static var key: UInt8 = 0

    static func install() {
        // The methods live on a private subclass, which only a real task can tell.
        let session = URLSession(configuration: .ephemeral)
        let sample = session.webSocketTask(with: URL(string: "ws://localhost")!)
        let taskClass: AnyClass = type(of: sample)
        sample.cancel()
        session.invalidateAndCancel()

        wrapResume(taskClass)
        wrapSend(taskClass)
        wrapReceive(taskClass)
        wrapClose(taskClass)
    }

    /// A task reports its `wss` URL as `https`, and Axer tells sockets from requests by the scheme.
    static func socketURL(_ url: URL) -> String {
        url.absoluteString.replacingOccurrences(of: "^http", with: "ws", options: [.regularExpression, .caseInsensitive])
    }

    private static func record(of task: AnyObject) -> WebSocketRecord? {
        objc_getAssociatedObject(task, &key) as? WebSocketRecord
    }

    /// Replaces a method on `taskClass` alone, also when it inherits the method.
    private static func wrap(_ taskClass: AnyClass, _ name: String, _ makeBlock: (Selector, IMP) -> Any) {
        let selector = NSSelectorFromString(name)
        guard let method = class_getInstanceMethod(taskClass, selector) else { return }
        let block = makeBlock(selector, method_getImplementation(method))
        class_replaceMethod(taskClass, selector, imp_implementationWithBlock(block), method_getTypeEncoding(method))
    }

    private static func wrapResume(_ taskClass: AnyClass) {
        wrap(taskClass, "resume") { selector, original in
            typealias Resume = @convention(c) (AnyObject, Selector) -> Void
            let call = unsafeBitCast(original, to: Resume.self)
            let block: @convention(block) (AnyObject) -> Void = { object in
                if record(of: object) == nil, let task = object as? URLSessionWebSocketTask,
                   let started = WebSocketRecord(task) {
                    objc_setAssociatedObject(task, &key, started, .OBJC_ASSOCIATION_RETAIN)
                }
                call(object, selector)
            }
            return block
        }
    }

    private static func wrapSend(_ taskClass: AnyClass) {
        wrap(taskClass, "sendMessage:completionHandler:") { selector, original in
            typealias Completion = @convention(block) (NSError?) -> Void
            typealias Send = @convention(c) (AnyObject, Selector, AnyObject, Completion) -> Void
            let call = unsafeBitCast(original, to: Send.self)
            let block: @convention(block) (AnyObject, AnyObject, @escaping Completion) -> Void = { task, message, done in
                guard let record = record(of: task) else { return call(task, selector, message, done) }
                let completion: Completion = { error in
                    if let error { record.failed(error) } else { record.message(message, isOutgoing: true) }
                    done(error)
                }
                call(task, selector, message, completion)
            }
            return block
        }
    }

    private static func wrapReceive(_ taskClass: AnyClass) {
        wrap(taskClass, "receiveMessageWithCompletionHandler:") { selector, original in
            typealias Completion = @convention(block) (AnyObject?, NSError?) -> Void
            typealias Receive = @convention(c) (AnyObject, Selector, Completion) -> Void
            let call = unsafeBitCast(original, to: Receive.self)
            let block: @convention(block) (AnyObject, @escaping Completion) -> Void = { task, done in
                guard let record = record(of: task) else { return call(task, selector, done) }
                let completion: Completion = { message, error in
                    if let message { record.message(message, isOutgoing: false) } else if let error { record.failed(error) }
                    done(message, error)
                }
                call(task, selector, completion)
            }
            return block
        }
    }

    private static func wrapClose(_ taskClass: AnyClass) {
        wrap(taskClass, "cancelWithCloseCode:reason:") { selector, original in
            typealias Close = @convention(c) (AnyObject, Selector, Int, NSData?) -> Void
            let call = unsafeBitCast(original, to: Close.self)
            let block: @convention(block) (AnyObject, Int, NSData?) -> Void = { task, code, reason in
                record(of: task)?.closeSent(code, reason as Data?)
                call(task, selector, code, reason)
            }
            return block
        }
    }
}

private final class WebSocketRecord: @unchecked Sendable {
    private weak var task: URLSessionWebSocketTask?
    private let request: BridgeRequest
    private let limit = Runtime.shared.configuration.maxBodySize
    private let lock = NSLock()
    private var socket: BridgeWebSocket?
    private var isClosed = false

    init?(_ task: URLSessionWebSocketTask) {
        guard let request = task.originalRequest, let url = request.url,
              Runtime.shared.configuration.shouldRecord?(request) ?? true,
              let record = AxerBridge.shared.startRequest(
                  method: "GET",
                  url: WebSocketCapture.socketURL(url),
                  headers: Redaction.apply(to: request.allHTTPHeaderFields ?? [:]),
                  body: nil,
                  bodySize: 0,
                  maxBodySize: Int64(limit),
                  mock: nil
              )
        else { return nil }
        self.task = task
        self.request = record
    }

    /// There is no event for the handshake here: the first message to get through proves it succeeded.
    private func opened() -> BridgeWebSocket {
        lock.withLock {
            if let socket { return socket }
            var headers: [String: String] = [:]
            for (name, value) in (task?.response as? HTTPURLResponse)?.allHeaderFields ?? [:] {
                headers["\(name)"] = "\(value)"
            }
            let opened = request.openWebSocket(headers: Redaction.apply(to: headers))
            socket = opened
            return opened
        }
    }

    /// `message` is an `NSURLSessionWebSocketMessage`, which Swift only knows as an enum.
    func message(_ message: AnyObject, isOutgoing: Bool) {
        let socket = opened()
        if let text = message.value(forKey: "string") as? String {
            socket.onText(text: text, isOutgoing: isOutgoing)
        } else if let data = message.value(forKey: "data") as? Data {
            socket.onBinary(data: data.prefix(limit), totalSize: Int32(clamping: data.count), isOutgoing: isOutgoing)
        }
    }

    func closeSent(_ code: Int, _ reason: Data?) {
        let socket = opened()
        socket.onCloseSent(code: Int32(code), reason: reason.map { String(decoding: $0, as: UTF8.self) })
        close { socket.onClosed(code: Int32(code), reason: nil) }
    }

    func failed(_ error: NSError) {
        close {
            let description = ErrorDescription(error)
            guard let socket = lock.withLock({ self.socket }) else {
                return request.fail(name: description.name, message: description.message, stackTrace: "\(error)")
            }
            if let task, task.closeCode != .invalid {
                let reason = task.closeReason.map { String(decoding: $0, as: UTF8.self) }
                socket.onClosed(code: Int32(task.closeCode.rawValue), reason: reason)
            } else {
                socket.onFailure(message: description.text)
            }
        }
    }

    private func close(_ action: () -> Void) {
        let isFirst = lock.withLock {
            defer { isClosed = true }
            return !isClosed
        }
        if isFirst { action() }
    }
}
#endif
