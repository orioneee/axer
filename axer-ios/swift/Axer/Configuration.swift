import Foundation

extension Axer {
    /// What Axer records. The defaults record everything except the Keychain.
    public struct Configuration {
        /// How `URLSession` traffic reaches Axer.
        public enum NetworkCapture {
            /// `URLSession.shared` and every session created after ``Axer/start(_:)``, Alamofire's included.
            case automatic
            /// Only configurations passed to ``Axer/capture(_:)``.
            case manual
            case off
        }

        public var requests = true
        public var exceptions = true
        public var logs = true
        public var databases = true
        public var storage = true
        /// Keychain items in the Storage tab. Off by default: their values are secrets.
        public var secureStorage = false
        /// Local notifications about requests and crashes, if the app has permission to show them.
        public var notifications = true
        /// Shown to the remote debugger and AI agents instead of the bundle name.
        public var appName: String?
        /// Token that the remote debugger, browsers and AI agents must send to connect. `nil` keeps the one set
        /// in Axer's server dialog, an empty string removes it. Use letters, digits and `-._~+/=`.
        public var accessToken: String?

        public var networkCapture = NetworkCapture.automatic
        /// Larger bodies are not stored.
        public var maxBodySize = 5_000_000
        /// Header names, in any case, whose values are stored as `••••`.
        public var redactedHeaders: Set<String> = []
        /// Return false to leave a request out.
        public var shouldRecord: ((URLRequest) -> Bool)?

        /// Uncaught `NSException`s and fatal signals (`fatalError`, bad memory access). They show up in
        /// Axer on the next launch.
        public var crashes = true

        /// `os.Logger` subsystems copied to the Logs tab, for example `[Bundle.main.bundleIdentifier!]`.
        public var osLogSubsystems: Set<String> = []

        public init() {}

        public init(_ configure: (inout Configuration) -> Void) {
            configure(&self)
        }
    }
}
