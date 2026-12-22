/// What Axer records. The defaults record everything except secure storage.
class AxerConfig {
  const AxerConfig({
    this.requests = true,
    this.errors = true,
    this.logs = true,
    this.databases = true,
    this.storage = true,
    this.secureStorage = false,
    this.notifications = true,
    this.appName,
    this.accessToken,
    this.maxBodySize = 5000000,
    this.redactedHeaders = const {},
    this.shouldRecord,
    this.debugPrint = true,
    this.nativeCrashes = true,
    this.urlSession = true,
    this.osLogSubsystems = const {},
  });

  final bool requests;
  final bool errors;
  final bool logs;
  final bool databases;
  final bool storage;

  /// Keychain items (iOS) and Keystore keys (Android) in the Storage tab. Off by default: Keychain
  /// values are secrets.
  final bool secureStorage;

  /// Local notifications about requests and errors, if the app has permission to show them.
  final bool notifications;

  /// Shown to the remote debugger and AI agents instead of the app's own name.
  final String? appName;

  /// Token that the remote debugger, browsers and AI agents must send to connect. Null keeps the one set in
  /// Axer's server dialog, an empty string removes it. Use letters, digits and `-._~+/=`.
  final String? accessToken;

  /// Larger bodies and WebSocket messages are not stored in full, in bytes.
  final int maxBodySize;

  /// Header names, in any case, whose values are stored as `••••`.
  final Set<String> redactedHeaders;

  /// Return false to leave a request made in Dart out.
  final bool Function(String method, Uri url)? shouldRecord;

  /// Copies what the app prints with `debugPrint` to the Logs tab.
  final bool debugPrint;

  /// Crashes of native code. On iOS they show up in Axer on the next launch.
  final bool nativeCrashes;

  /// iOS: traffic of `URLSession`, which `cupertino_http` and native SDKs use.
  final bool urlSession;

  /// iOS: `os.Logger` subsystems copied to the Logs tab.
  final Set<String> osLogSubsystems;

  Map<String, Object?> toMap() => {
    'requests': requests,
    'errors': errors,
    'logs': logs,
    'databases': databases,
    'storage': storage,
    'secureStorage': secureStorage,
    'notifications': notifications,
    'appName': appName,
    'accessToken': accessToken,
    'maxBodySize': maxBodySize,
    'redactedHeaders': redactedHeaders.toList(),
    'nativeCrashes': nativeCrashes,
    'urlSession': urlSession,
    'osLogSubsystems': osLogSubsystems.toList(),
  };
}

/// In the order the native side numbers them.
enum AxerLogLevel { verbose, debug, info, warning, error }
