import SQLite3
import XCTest
@testable import Axer

/// Axer carries the app's requests out itself, so what matters most is that the app can't tell.
/// `StubProtocol` stands in for the network: Axer keeps the other protocols of a configuration.
final class AxerTests: XCTestCase {
    override func setUp() {
        Axer.start(.init {
            $0.notifications = false
            $0.crashes = false
            $0.networkCapture = .manual
            $0.redactedHeaders = ["authorization"]
        })
        StubProtocol.handler = nil
    }

    private func makeSession(delegate: URLSessionDelegate? = nil) -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubProtocol.self]
        Axer.capture(configuration)
        return URLSession(configuration: configuration, delegate: delegate, delegateQueue: nil)
    }

    func testResponseReachesTheAppUnchanged() async throws {
        let sent = Data((0..<600_000).map { UInt8(truncatingIfNeeded: $0) })
        StubProtocol.handler = { _ in (201, ["X-Test": "yes"], sent) }
        let (data, response) = try await makeSession().data(from: URL(string: "https://example.com/a?b=c")!)
        XCTAssertEqual(data, sent)
        XCTAssertEqual((response as? HTTPURLResponse)?.statusCode, 201)
        XCTAssertEqual((response as? HTTPURLResponse)?.value(forHTTPHeaderField: "X-Test"), "yes")
    }

    func testRequestReachesTheServerUnchanged() async throws {
        var received: URLRequest?
        StubProtocol.handler = { received = $0; return (200, [:], Data()) }
        for body in [Data("small".utf8), Data(repeating: 7, count: 1_000_000)] {
            var request = URLRequest(url: URL(string: "https://example.com/")!)
            request.httpMethod = "PUT"
            request.setValue("Bearer x", forHTTPHeaderField: "Authorization")
            request.httpBody = body
            _ = try await makeSession().data(for: request)
            XCTAssertEqual(received?.httpMethod, "PUT")
            XCTAssertEqual(received?.value(forHTTPHeaderField: "Authorization"), "Bearer x")
            XCTAssertEqual(StubProtocol.lastBody, body)
        }
    }

    func testFailureReachesTheApp() async {
        do {
            _ = try await makeSession().data(from: URL(string: "https://example.com/")!)
            XCTFail("The request must fail")
        } catch {
            XCTAssertEqual((error as? URLError)?.code, .cannotFindHost)
        }
    }

    func testCancellationReachesTheApp() async {
        StubProtocol.handler = { _ in
            Thread.sleep(forTimeInterval: 1)
            return (200, [:], Data())
        }
        let session = makeSession()
        let task = Task { try await session.data(from: URL(string: "https://example.com/")!) }
        task.cancel()
        let result = await task.result
        XCTAssertThrowsError(try result.get()) { XCTAssertEqual(($0 as? URLError)?.code, .cancelled) }
    }

    /// The debugger shows a record as a WebSocket, with its messages, only if the scheme says so.
    func testWebSocketsKeepTheirScheme() {
        for url in ["wss://example.com/raw?a=b", "ws://example.com:8080/"] {
            let task = URLSession.shared.webSocketTask(with: URL(string: url)!)
            XCTAssertEqual(task.originalRequest?.url.map(WebSocketCapture.socketURL), url)
            task.cancel()
        }
    }

    /// AxerCore has its own SQLite. An app bound to it would use one copy while Axer opens the app's
    /// database with the system's, and two copies in one process break each other's file locks.
    func testAppKeepsTheSystemSQLite() throws {
        let system = try XCTUnwrap(dlopen("/usr/lib/libsqlite3.dylib", RTLD_LAZY))
        let address = try XCTUnwrap(dlsym(system, "sqlite3_open"))
        typealias Open = @convention(c) (UnsafePointer<CChar>?, UnsafeMutablePointer<OpaquePointer?>?) -> Int32
        XCTAssertEqual(address, unsafeBitCast(sqlite3_open as Open, to: UnsafeMutableRawPointer.self))
    }

    func testRedactionIgnoresCase() {
        XCTAssertEqual(
            Redaction.apply(to: ["Authorization": "secret", "Accept": "*/*"]),
            ["Authorization": "••••", "Accept": "*/*"]
        )
    }

    func testCrashReportIsParsed() {
        let report = CrashReporter.parse("session=abc\nname=SIGTRAP\ntime=12\n\nFatal error: a\n\nb\n--stack--\n0 one\n1 two\n")
        XCTAssertEqual(
            report,
            .init(session: "abc", name: "SIGTRAP", timeMillis: 12, message: "Fatal error: a\n\nb", stack: ["0 one", "1 two"])
        )
        XCTAssertNil(CrashReporter.parse("cut off"))
    }

    func testFabStaysInItsContainer() {
        let portrait = FabRange(container: CGSize(width: 356, height: 756))
        let dragged = portrait.move(.center, by: CGSize(width: 30, height: -70))
        XCTAssertEqual(portrait.offset(of: dragged).width, 180, accuracy: 0.01)
        XCTAssertEqual(portrait.offset(of: dragged).height, 280, accuracy: 0.01)

        let corner = portrait.move(dragged, by: CGSize(width: 5000, height: 5000))
        XCTAssertEqual(portrait.offset(of: corner), CGSize(width: 300, height: 700))
        // Rotated: still in the corner.
        XCTAssertEqual(FabRange(container: CGSize(width: 756, height: 356)).offset(of: corner), CGSize(width: 700, height: 300))
        XCTAssertEqual(FabRange(container: .zero).offset(of: corner), .zero)
    }

    func testErrorDescriptions() {
        enum Sample: Error { case broken(Int) }
        XCTAssertEqual(ErrorDescription(Sample.broken(3)).message, "broken(3)")
        XCTAssertEqual(ErrorDescription(NSError(domain: "D", code: 7)).name, "D 7")
    }
}

final class StubProtocol: URLProtocol {
    static var handler: ((URLRequest) -> (Int, [String: String], Data))?
    static var lastBody: Data?

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let handler = Self.handler else {
            client?.urlProtocol(self, didFailWithError: URLError(.cannotFindHost))
            return
        }
        Self.lastBody = request.httpBody ?? request.httpBodyStream.map(Self.read)
        let (status, headers, body) = handler(request)
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: body)
        client?.urlProtocolDidFinishLoading(self)
    }

    private static func read(_ stream: InputStream) -> Data {
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        stream.open()
        defer { stream.close() }
        while case let count = stream.read(&buffer, maxLength: buffer.count), count > 0 { data.append(buffer, count: count) }
        return data
    }
}
