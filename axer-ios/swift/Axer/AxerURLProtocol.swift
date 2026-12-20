#if AXER_ENABLED
import AxerCore
import Foundation

/// Records `URLSession` requests by carrying them out itself, on a copy of the app's session.
///
/// Axer must not change how the app's requests behave, unless a mock rule asks for it, so the copy keeps the session's configuration
/// (cookies, cache, timeouts, proxies, other protocols), and the decisions and progress a session
/// delegate may handle (redirects, certificates, upload progress) go to the app's own delegate.
/// Background sessions and WebSockets never reach a `URLProtocol`.
final class AxerURLProtocol: URLProtocol, @unchecked Sendable {
    private static let handledKey = "io.github.orioneee.axer.handled"
    private static let defaultTimeout = URLRequest(url: URL(fileURLWithPath: "/")).timeoutInterval

    /// Response bodies: stored up to the limit, counted in full.
    private var body = Data()
    private var bodySize: Int64 = 0
    private var response: URLResponse?
    private var record: BridgeRequest?
    private var forwarding: ForwardingSession?
    private var forwardedTask: URLSessionDataTask?
    private var mock: BridgeMock?
    /// The server's body, held back until it is complete because a mock rule edits it.
    private var heldBody: Data?

    // The client must be called on the thread that called startLoading().
    private var clientRunLoop: CFRunLoop?
    private var isStopped = false

    private let limit = Runtime.shared.configuration.maxBodySize

    /// The app's task. Kept here because iOS 16.0 declares `URLProtocol.task` but doesn't implement it.
    private weak var appTask: URLSessionTask?

    @objc(initWithTask:cachedResponse:client:)
    convenience init(task: URLSessionTask, cachedResponse: CachedURLResponse?, client: URLProtocolClient?) {
        self.init(request: task.currentRequest!, cachedResponse: cachedResponse, client: client)
        appTask = task
    }

    // MARK: Installation

    static func add(to configuration: URLSessionConfiguration) {
        let classes = configuration.protocolClasses ?? []
        guard !classes.contains(where: { $0 == AxerURLProtocol.self }) else { return }
        configuration.protocolClasses = [AxerURLProtocol.self] + classes
    }

    /// `URLSession.shared` takes registered classes; other sessions only what their configuration
    /// lists, so the two standard configurations are handed out with Axer in them.
    static func captureAllSessions() {
        URLProtocol.registerClass(AxerURLProtocol.self)
        for name in ["defaultSessionConfiguration", "ephemeralSessionConfiguration"] {
            let selector = NSSelectorFromString(name)
            guard let method = class_getClassMethod(URLSessionConfiguration.self, selector) else { continue }
            typealias Getter = @convention(c) (AnyObject, Selector) -> URLSessionConfiguration
            let original = unsafeBitCast(method_getImplementation(method), to: Getter.self)
            let replacement: @convention(block) (AnyObject) -> URLSessionConfiguration = { owner in
                let configuration = original(owner, selector)
                add(to: configuration)
                return configuration
            }
            method_setImplementation(method, imp_implementationWithBlock(replacement))
        }
    }

    // MARK: URLProtocol

    override class func canInit(with request: URLRequest) -> Bool {
        guard let url = request.url, let scheme = url.scheme?.lowercased(), scheme == "http" || scheme == "https",
              property(forKey: handledKey, in: request) == nil,
              // Axer looking for another Axer server on this device.
              url.path != "/isAxerServer",
              AxerBridge.shared.isRecordingRequests
        else { return false }
        // Mock rules apply to requests that are not recorded too.
        return shouldRecord(request)
            || AxerBridge.shared.mayMock(method: request.httpMethod ?? "GET", url: url.absoluteString)
    }

    private static func shouldRecord(_ request: URLRequest) -> Bool {
        Runtime.shared.configuration.shouldRecord?(request) ?? true
    }

    override class func canInit(with task: URLSessionTask) -> Bool {
        guard !(task is URLSessionWebSocketTask), let request = task.currentRequest else { return false }
        return canInit(with: request)
    }

    /// The app's task can't see the forwarded one sending a body, and would take a long upload for a dead
    /// connection. So only the forwarded task times out, after the same interval.
    override class func canonicalRequest(for request: URLRequest) -> URLRequest {
        var patient = request
        patient.timeoutInterval = .greatestFiniteMagnitude
        return patient
    }

    override func startLoading() {
        clientRunLoop = CFRunLoopGetCurrent()
        let forwarding = ForwardingSession.copy(of: appSession)
        self.forwarding = forwarding

        var request = self.request
        // A request without a timeout of its own reports the default, and the session's applies.
        let timeout = appTask?.originalRequest?.timeoutInterval ?? Self.defaultTimeout
        request.timeoutInterval = timeout == Self.defaultTimeout
            ? forwarding.session.configuration.timeoutIntervalForRequest : timeout
        let sent = takeBody(of: &request)
        let method = request.httpMethod ?? "GET"
        let url = request.url?.absoluteString ?? ""
        mock = AxerBridge.shared.mock(method: method, url: url, body: sent.size > 0 ? sent.data : nil)
        if Self.shouldRecord(self.request) {
            record = AxerBridge.shared.startRequest(
                method: method,
                url: url,
                headers: Redaction.apply(to: forwarding.defaultHeaders.merging(request.allHTTPHeaderFields ?? [:]) { $1 }),
                body: sent.data,
                bodySize: sent.size,
                maxBodySize: Int64(limit),
                mock: mock
            )
        }

        guard let mock else { return forward(request, through: forwarding) }
        after(milliseconds: mock.delayMillis) { [self, request] in
            if let answer = mock.response {
                deliver(head(answer, url: request.url))
                if let body = answer.body { deliver(body) }
                didComplete(nil)
            } else if mock.isTimeout || mock.isNoInternet {
                let info = [NSURLErrorFailingURLErrorKey: request.url as Any]
                didComplete(URLError(mock.isTimeout ? .timedOut : .notConnectedToInternet, userInfo: info))
            } else {
                var request = request
                if let target = mock.target.flatMap(URL.init(string:)) {
                    request.url = target
                    request.setValue(nil, forHTTPHeaderField: "Host")
                }
                forward(request, through: forwarding)
            }
        }
    }

    private func forward(_ request: URLRequest, through forwarding: ForwardingSession) {
        let marked = (request as NSURLRequest).mutableCopy() as! NSMutableURLRequest
        URLProtocol.setProperty(true, forKey: Self.handledKey, in: marked)
        let task = forwarding.session.dataTask(with: marked as URLRequest)
        task.priority = appTask?.priority ?? URLSessionTask.defaultPriority
        forwardedTask = task
        forwarding.router.add(self, for: task)
        task.resume()
    }

    override func stopLoading() {
        isStopped = true
        if let forwardedTask {
            forwardedTask.cancel()
        } else if record != nil {
            // Cancelled while a mock rule was holding it back.
            didComplete(URLError(.cancelled))
        }
    }

    /// The app's body arrives as a stream that can be read once. One that fits the limit is read here and
    /// sent as data; a larger one, or one of unknown size, goes through untouched and is not recorded.
    private func takeBody(of request: inout URLRequest) -> (data: Data?, size: Int64) {
        if let data = request.httpBody { return (data, Int64(data.count)) }
        guard let stream = request.httpBodyStream else { return (nil, 0) }
        let known = max(
            appTask?.countOfBytesExpectedToSend ?? -1,
            request.value(forHTTPHeaderField: "Content-Length").flatMap(Int64.init) ?? -1
        )
        guard known > 0 else {
            return (Data("(streamed request body is not captured)".utf8), 0)
        }
        guard known <= Int64(limit) else {
            // Without it the copy would switch to chunked encoding.
            request.setValue(String(known), forHTTPHeaderField: "Content-Length")
            return (nil, known)
        }
        let data = Data(reading: stream)
        request.httpBody = data
        return (data, Int64(data.count))
    }

    // MARK: The app's session

    /// `URLSessionTask` knows its session but has no public property for it. Without it the request
    /// still goes through, on a session with the default configuration.
    private var appSession: URLSession? {
        guard let task = appTask, task.responds(to: NSSelectorFromString("session")) else { return nil }
        return task.value(forKey: "session") as? URLSession
    }

    private func appDelegate(implementing selector: Selector) -> (URLSessionTaskDelegate, URLSession, URLSessionTask)? {
        guard let task = appTask, let session = appSession else { return nil }
        for delegate in [task.delegate, session.delegate as? URLSessionTaskDelegate] {
            if let delegate, delegate.responds(to: selector) { return (delegate, session, task) }
        }
        return nil
    }

    private func onDelegateQueue(of session: URLSession, _ action: @escaping () -> Void) {
        session.delegateQueue.addOperation(action)
    }

    private func onClient(_ action: @escaping (URLProtocolClient) -> Void) {
        onClientThread { [self] in
            if let client { action(client) }
        }
    }

    /// Does nothing once the request is stopped.
    private func onClientThread(_ action: @escaping () -> Void) {
        guard let clientRunLoop else { return }
        CFRunLoopPerformBlock(clientRunLoop, CFRunLoopMode.commonModes.rawValue) { [self] in
            if !isStopped { action() }
        }
        CFRunLoopWakeUp(clientRunLoop)
    }

    private func after(milliseconds: Int64, _ action: @escaping () -> Void) {
        guard milliseconds > 0 else { return action() }
        DispatchQueue.global().asyncAfter(deadline: .now() + .milliseconds(Int(milliseconds))) { [self] in
            onClientThread(action)
        }
    }

    // MARK: Events of the forwarded task

    func didReceive(_ response: URLResponse) {
        guard let mock, mock.editsResponse, let http = response as? HTTPURLResponse else { return deliver(response) }
        if mock.needsBody(contentType: http.value(forHTTPHeaderField: "Content-Type"), size: http.expectedContentLength) {
            self.response = response
            heldBody = Data()
        } else {
            deliverEdited(http, body: nil)
        }
    }

    func didReceive(_ data: Data) {
        guard heldBody != nil, let http = response as? HTTPURLResponse else { return deliver(data) }
        heldBody?.append(data)
        if let held = heldBody, let mock, held.count > mock.maxEditedBody {
            // Too large to edit: the app gets it as it is.
            heldBody = nil
            deliverEdited(http, body: nil)
            deliver(held)
        }
    }

    /// Without `body` only the status and headers can change.
    private func deliverEdited(_ http: HTTPURLResponse, body: Data?) {
        guard let mock else { return }
        let edited = mock.edited(
            status: Int32(http.statusCode),
            headers: headers(of: http),
            contentType: http.value(forHTTPHeaderField: "Content-Type"),
            body: body
        )
        if let problem = edited.problem {
            record?.onMockProblem(problem: problem)
            deliver(http)
        } else {
            deliver(head(edited, url: http.url))
        }
        if let body = edited.body ?? body { deliver(body) }
    }

    private func head(_ response: BridgeResponse, url: URL?) -> URLResponse {
        let url = url ?? URL(fileURLWithPath: "/")
        return HTTPURLResponse(
            url: url, statusCode: Int(response.status), httpVersion: "HTTP/1.1", headerFields: response.headers
        ) ?? URLResponse(url: url, mimeType: nil, expectedContentLength: -1, textEncodingName: nil)
    }

    private func deliver(_ response: URLResponse) {
        self.response = response
        // An event stream may never end: show it as soon as it opens.
        if response.mimeType == "text/event-stream" { finishRecord() }
        onClient { $0.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed) }
    }

    private func deliver(_ data: Data) {
        bodySize += Int64(data.count)
        if body.count < limit { body.append(data.prefix(limit - body.count)) }
        onClient { $0.urlProtocol(self, didLoad: data) }
    }

    func didComplete(_ error: Error?) {
        if let held = heldBody, let http = response as? HTTPURLResponse {
            heldBody = nil
            if error == nil { deliverEdited(http, body: held) }
        }
        if let error {
            let description = ErrorDescription(error)
            record?.fail(name: description.name, message: description.message, stackTrace: String(describing: error))
            record = nil
            onClient { $0.urlProtocol(self, didFailWithError: error) }
        } else {
            finishRecord()
            onClient { $0.urlProtocolDidFinishLoading(self) }
        }
    }

    private func finishRecord() {
        let http = response as? HTTPURLResponse
        record?.finish(
            status: Int32(http?.statusCode ?? 0),
            headers: Redaction.apply(to: http.map(headers) ?? [:]),
            body: body,
            bodySize: bodySize,
            contentType: http?.value(forHTTPHeaderField: "Content-Type")
        )
        record = nil
    }

    private func headers(of response: HTTPURLResponse) -> [String: String] {
        var headers: [String: String] = [:]
        for (name, value) in response.allHeaderFields { headers["\(name)"] = "\(value)" }
        return headers
    }

    func willRedirect(
        with response: HTTPURLResponse,
        to request: URLRequest,
        _ completion: @escaping (URLRequest?) -> Void
    ) {
        let selector = #selector(URLSessionTaskDelegate.urlSession(_:task:willPerformHTTPRedirection:newRequest:completionHandler:))
        guard let (delegate, session, task) = appDelegate(implementing: selector) else { return completion(request) }
        onDelegateQueue(of: session) {
            delegate.urlSession?(
                session, task: task, willPerformHTTPRedirection: response, newRequest: request, completionHandler: completion
            )
        }
    }

    func didReceive(
        _ challenge: URLAuthenticationChallenge,
        _ completion: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        let taskSelector = #selector(URLSessionTaskDelegate.urlSession(_:task:didReceive:completionHandler:))
        if let (delegate, session, task) = appDelegate(implementing: taskSelector) {
            return onDelegateQueue(of: session) {
                delegate.urlSession?(session, task: task, didReceive: challenge, completionHandler: completion)
            }
        }
        let sessionSelector = #selector(URLSessionDelegate.urlSession(_:didReceive:completionHandler:))
        if let session = appSession, let delegate = session.delegate, delegate.responds(to: sessionSelector) {
            return onDelegateQueue(of: session) {
                delegate.urlSession?(session, didReceive: challenge, completionHandler: completion)
            }
        }
        completion(.performDefaultHandling, nil)
    }

    func didSend(_ bytes: Int64, total: Int64, expected: Int64) {
        let selector = #selector(
            URLSessionTaskDelegate.urlSession(_:task:didSendBodyData:totalBytesSent:totalBytesExpectedToSend:)
        )
        guard let (delegate, session, task) = appDelegate(implementing: selector) else { return }
        onDelegateQueue(of: session) {
            delegate.urlSession?(
                session, task: task, didSendBodyData: bytes, totalBytesSent: total, totalBytesExpectedToSend: expected
            )
        }
    }
}

/// A copy of one of the app's sessions without Axer in it, kept for as long as the app keeps its own.
private final class ForwardingSession {
    let session: URLSession
    let router = Router()
    let defaultHeaders: [String: String]

    private static let lock = NSLock()
    private static let copies = NSMapTable<URLSession, ForwardingSession>.weakToStrongObjects()
    private static let fallback = ForwardingSession(.default)

    static func copy(of session: URLSession?) -> ForwardingSession {
        guard let session else { return fallback }
        return lock.withLock {
            if let copy = copies.object(forKey: session) { return copy }
            let copy = ForwardingSession(session.configuration)
            copies.setObject(copy, forKey: session)
            return copy
        }
    }

    private init(_ configuration: URLSessionConfiguration) {
        configuration.protocolClasses = configuration.protocolClasses?.filter { $0 != AxerURLProtocol.self }
        var headers: [String: String] = [:]
        for (name, value) in configuration.httpAdditionalHeaders ?? [:] { headers["\(name)"] = "\(value)" }
        defaultHeaders = headers
        session = URLSession(configuration: configuration, delegate: router, delegateQueue: nil)
    }

    // A session holds its delegate until it is invalidated.
    deinit { session.finishTasksAndInvalidate() }
}

/// Hands the events of a forwarding session to the protocol instance behind each task.
private final class Router: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private let lock = NSLock()
    private var loaders: [Int: AxerURLProtocol] = [:]

    func add(_ loader: AxerURLProtocol, for task: URLSessionTask) {
        lock.withLock { loaders[task.taskIdentifier] = loader }
    }

    private func loader(for task: URLSessionTask) -> AxerURLProtocol? {
        lock.withLock { loaders[task.taskIdentifier] }
    }

    func urlSession(
        _ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        loader(for: dataTask)?.didReceive(response)
        completionHandler(.allow)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        loader(for: dataTask)?.didReceive(data)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        lock.withLock { loaders.removeValue(forKey: task.taskIdentifier) }?.didComplete(error)
    }

    func urlSession(
        _ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void
    ) {
        guard let loader = loader(for: task) else { return completionHandler(request) }
        loader.willRedirect(with: response, to: request, completionHandler)
    }

    func urlSession(
        _ session: URLSession, task: URLSessionTask, didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        guard let loader = loader(for: task) else { return completionHandler(.performDefaultHandling, nil) }
        loader.didReceive(challenge, completionHandler)
    }

    func urlSession(
        _ session: URLSession, task: URLSessionTask, didSendBodyData bytesSent: Int64,
        totalBytesSent: Int64, totalBytesExpectedToSend: Int64
    ) {
        loader(for: task)?.didSend(bytesSent, total: totalBytesSent, expected: totalBytesExpectedToSend)
    }
}

enum Redaction {
    static func apply(to headers: [String: String]) -> [String: String] {
        let names = Set(Runtime.shared.configuration.redactedHeaders.map { $0.lowercased() })
        guard !names.isEmpty else { return headers }
        return Dictionary(uniqueKeysWithValues: headers.map { ($0, names.contains($0.lowercased()) ? "••••" : $1) })
    }
}

extension Data {
    fileprivate init(reading stream: InputStream) {
        self.init()
        stream.open()
        defer { stream.close() }
        var buffer = [UInt8](repeating: 0, count: 16 * 1024)
        while true {
            let count = stream.read(&buffer, maxLength: buffer.count)
            guard count > 0 else { return }
            append(buffer, count: count)
        }
    }
}
#endif
