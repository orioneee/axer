import Axer
import Foundation
import OSLog
import SQLite3

enum Samples {
    static let subsystem = Bundle.main.bundleIdentifier!
    private static let logger = Logger(subsystem: subsystem, category: "sample")
    private static let session = URLSession(configuration: .default)

    // MARK: Network

    static func get() async {
        _ = try? await URLSession.shared.data(from: URL(string: "https://httpbin.org/get?from=axer")!)
    }

    static func post() async {
        var request = URLRequest(url: URL(string: "https://httpbin.org/post")!)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer secret", forHTTPHeaderField: "Authorization")
        request.httpBody = Data(#"{"name": "Axer", "native": true}"#.utf8)
        _ = try? await session.data(for: request)
    }

    static func redirect() async {
        _ = try? await session.data(from: URL(string: "https://httpbin.org/redirect/2")!)
    }

    static func image() async {
        _ = try? await session.data(from: URL(string: "https://httpbin.org/image/png")!)
    }

    static func failure() async {
        _ = try? await session.data(from: URL(string: "https://does-not-exist.invalid/")!)
    }

    static func webSocket() async {
        let socket = session.webSocketTask(with: URL(string: "wss://ws.postman-echo.com/raw")!)
        socket.resume()
        try? await socket.send(.string("hello"))
        _ = try? await socket.receive()
        socket.cancel(with: .normalClosure, reason: nil)
    }

    // MARK: Logs, errors, storage

    static func logs() {
        Axer.d("Written with Axer.d", tag: "sample")
        Axer.w("Something looks odd", tag: "sample")
        logger.info("Written with os.Logger")
        logger.error("An error from os.Logger")
    }

    enum SampleError: Error { case notFound(id: Int) }

    static func handledError() {
        do { throw SampleError.notFound(id: 42) } catch { Axer.record(error) }
    }

    static func userDefaults() {
        UserDefaults.standard.set(Int.random(in: 0..<100), forKey: "lucky_number")
        UserDefaults.standard.set(["theme": "dark"], forKey: "appearance")
    }

    // MARK: SQLite

    static let databaseURL = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        .appendingPathComponent("notes.sqlite")

    private static let database: OpaquePointer? = {
        var connection: OpaquePointer?
        sqlite3_open(databaseURL.path, &connection)
        sqlite3_exec(connection, "PRAGMA journal_mode = WAL", nil, nil, nil)
        sqlite3_exec(
            connection, "CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY, text TEXT, created REAL)", nil, nil, nil
        )
        return connection
    }()

    static func insertRow() {
        sqlite3_exec(
            database, "INSERT INTO notes(text, created) VALUES('From Swift', \(Date().timeIntervalSince1970))", nil, nil, nil
        )
    }

    // MARK: Crashes

    static func crash() { fatalError("Crashed on purpose") }

    static func raise() {
        NSException(name: .rangeException, reason: "Raised on purpose", userInfo: nil).raise()
    }
}
