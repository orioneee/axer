import SwiftUI
import UIKit
#if AXER_ENABLED
import AxerCore
#endif

/// Axer for native iOS apps: HTTP traffic, errors, crashes, logs, databases and key-value storage, on the
/// device and over the network.
///
/// Call ``start(_:)`` once, as early as possible (in `App.init` or `didFinishLaunching`), then ``open()``.
/// Everything here can be called from any thread. In Release builds all of it does nothing.
public enum Axer {
    /// False in Release builds and in the `AxerNoOp` product.
    public static var isEnabled: Bool {
        #if AXER_ENABLED
        return true
        #else
        return false
        #endif
    }

    /// Starts recording. Later calls only update the configuration.
    public static func start(_ configuration: Configuration = Configuration()) {
        #if AXER_ENABLED
        Runtime.shared.start(configuration)
        #endif
    }

    // MARK: UI

    /// Shows Axer on top of whatever the app shows now.
    public static func open() {
        #if AXER_ENABLED
        AxerBridge.shared.openUI()
        #endif
    }

    /// Axer's UI, to present or embed yourself. See also ``AxerView``.
    @MainActor
    public static func makeViewController() -> UIViewController {
        #if AXER_ENABLED
        return AxerBridge.shared.viewController()
        #else
        return UIViewController()
        #endif
    }

    // MARK: Logs

    public static func v(_ message: @autoclosure () -> String, tag: String? = nil, error: Error? = nil) {
        log(0, message, tag, error)
    }

    public static func d(_ message: @autoclosure () -> String, tag: String? = nil, error: Error? = nil) {
        log(1, message, tag, error)
    }

    public static func i(_ message: @autoclosure () -> String, tag: String? = nil, error: Error? = nil) {
        log(2, message, tag, error)
    }

    public static func w(_ message: @autoclosure () -> String, tag: String? = nil, error: Error? = nil) {
        log(3, message, tag, error)
    }

    public static func e(_ message: @autoclosure () -> String, tag: String? = nil, error: Error? = nil) {
        log(4, message, tag, error)
    }

    private static func log(_ level: Int32, _ message: () -> String, _ tag: String?, _ error: Error?) {
        #if AXER_ENABLED
        let text = error.map { "\(message())\n\(ErrorDescription($0).text)" } ?? message()
        AxerBridge.shared.log(level: level, tag: tag, message: text)
        #endif
    }

    // MARK: Errors

    /// Records a handled error with the current stack. Crashes are recorded without this.
    public static func record(_ error: Error) {
        #if AXER_ENABLED
        let description = ErrorDescription(error)
        AxerBridge.shared.recordError(
            name: description.name,
            message: description.message,
            stackTrace: StackTrace.current(skipping: 1)
        )
        #endif
    }

    // MARK: Storage

    /// Shows an SQLite file in the Database tab: Core Data, SwiftData, GRDB, FMDB or plain SQLite.
    ///
    /// Don't register a database your app opens with its own copy of SQLite (SQLCipher, a custom GRDB
    /// build): two copies in one process break each other's file locks.
    public static func registerDatabase(at url: URL) {
        #if AXER_ENABLED
        AxerBridge.shared.registerDatabase(path: url.path)
        #endif
    }

    /// Shows a `UserDefaults` suite before its first write, or one shared through an app group.
    /// The standard defaults and suites the app has written to are found without this.
    public static func registerUserDefaults(suiteName: String) {
        #if AXER_ENABLED
        AxerBridge.shared.registerUserDefaults(suiteName: suiteName)
        #endif
    }

    // MARK: Network

    /// Records the sessions created from `configuration`. Only needed with
    /// ``Configuration/NetworkCapture/manual``; call it before creating the session.
    public static func capture(_ configuration: URLSessionConfiguration) {
        #if AXER_ENABLED
        AxerURLProtocol.add(to: configuration)
        #endif
    }

    // MARK: Remote debugger and MCP

    /// This device's address on the local network.
    public static var localAddress: String? {
        #if AXER_ENABLED
        return AxerBridge.shared.localAddress()
        #else
        return nil
        #endif
    }

    /// Lets the Axer remote debugger and browsers (`http://<address>:<port>/`) connect: anyone on the network,
    /// unless ``Configuration/accessToken`` is set. iOS stops it while the app is in the background.
    public static func startServer(port: Int = 53214, readOnly: Bool = false) {
        #if AXER_ENABLED
        AxerBridge.shared.startServer(port: Int32(port), readOnly: readOnly)
        #endif
    }

    public static func stopServer() {
        #if AXER_ENABLED
        AxerBridge.shared.stopServer()
        #endif
    }

    /// Lets AI agents connect over MCP at `http://<address>:<port>/mcp`, with the same conditions as
    /// ``startServer(port:readOnly:)``.
    public static func startMCPServer(port: Int = 53215, readOnly: Bool = false) {
        #if AXER_ENABLED
        AxerBridge.shared.startMcpServer(port: Int32(port), readOnly: readOnly)
        #endif
    }

    public static func stopMCPServer() {
        #if AXER_ENABLED
        AxerBridge.shared.stopMcpServer()
        #endif
    }
}

/// Axer's UI as a SwiftUI view.
public struct AxerView: UIViewControllerRepresentable {
    public init() {}

    public func makeUIViewController(context: Context) -> UIViewController {
        Axer.makeViewController()
    }

    public func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
