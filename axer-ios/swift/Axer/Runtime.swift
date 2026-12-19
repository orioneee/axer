#if AXER_ENABLED
import AxerCore
import Foundation

/// What ``Axer/start(_:)`` set up.
final class Runtime: @unchecked Sendable {
    static let shared = Runtime()

    private let lock = NSLock()
    private var current = Axer.Configuration()
    private var isStarted = false

    var configuration: Axer.Configuration { lock.withLock { current } }

    func start(_ configuration: Axer.Configuration) {
        let isFirst = lock.withLock {
            defer { isStarted = true }
            current = configuration
            return !isStarted
        }

        let config = BridgeConfig()
        config.requests = configuration.requests
        config.exceptions = configuration.exceptions
        config.logs = configuration.logs
        config.databases = configuration.databases
        config.storage = configuration.storage
        config.secureStorage = configuration.secureStorage
        config.notifications = configuration.notifications
        config.appName = configuration.appName
        config.accessToken = configuration.accessToken
        AxerBridge.shared.configure(config: config)

        guard isFirst else { return }
        if configuration.crashes { CrashReporter.install() }
        if configuration.networkCapture == .automatic {
            AxerURLProtocol.captureAllSessions()
            WebSocketCapture.install()
        }
        if !configuration.osLogSubsystems.isEmpty {
            OSLogReader.start(subsystems: configuration.osLogSubsystems)
        }
    }
}

/// An error as Axer shows it. Swift errors have no message of their own, so their cases are the message.
struct ErrorDescription {
    let name: String
    let message: String

    init(_ error: Error) {
        let bridged = error as NSError
        let isSwiftType = !(type(of: error) is NSError.Type)
        name = isSwiftType ? String(reflecting: type(of: error)) : "\(bridged.domain) \(bridged.code)"
        let details = String(describing: error)
        let localized = bridged.localizedDescription
        message = isSwiftType && !(error is LocalizedError) ? details : localized
    }

    var text: String { "\(name): \(message)" }
}

enum StackTrace {
    static func current(skipping frames: Int) -> String {
        Thread.callStackSymbols.dropFirst(frames + 1).map(demangle).joined(separator: "\n")
    }

    private typealias Demangle = @convention(c) (
        UnsafePointer<CChar>?, Int, UnsafeMutablePointer<CChar>?, UnsafeMutablePointer<Int>?, UInt32
    ) -> UnsafeMutablePointer<CChar>?

    private static let swiftDemangle = dlsym(UnsafeMutableRawPointer(bitPattern: -2), "swift_demangle")
        .map { unsafeBitCast($0, to: Demangle.self) }

    /// Makes the Swift symbol in a line of a backtrace readable.
    static func demangle(_ line: String) -> String {
        guard let swiftDemangle,
              let symbol = line.split(separator: " ").first(where: { $0.hasPrefix("$s") }),
              let name = swiftDemangle(String(symbol), symbol.utf8.count, nil, nil, 0)
        else { return line }
        defer { free(name) }
        return line.replacingOccurrences(of: symbol, with: String(cString: name))
    }
}
#endif
