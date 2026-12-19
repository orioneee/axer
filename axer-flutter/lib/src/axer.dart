import 'dart:async';
import 'dart:ui';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'axer_config.dart';
import 'capture_stub.dart' if (dart.library.io) 'capture_io.dart';
import 'native_bridge.dart';
import 'recorder.dart';

/// Runs one SQL statement on the app's own connection and returns its rows. Throws when it fails.
typedef AxerQuery = DatabaseQuery;

/// Axer for Flutter apps on Android and iOS.
///
/// Call [start] once, at the beginning of `main`, then [open]. In profile and release builds, and on other
/// platforms, everything here does nothing.
abstract final class Axer {
  /// False in profile and release builds, and anywhere but on Android and iOS.
  static bool get isEnabled =>
      kDebugMode &&
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.android || defaultTargetPlatform == TargetPlatform.iOS);

  static NativeBridge? _bridge;
  static Recorder? _recorder;
  static bool _areErrorsCaptured = false;
  static DebugPrintCallback? _print;
  static bool _isPrintingError = false;

  /// Where requests that don't go through `dart:io` are recorded. Null until [start].
  @internal
  static Recorder? get recorder => _recorder;

  /// Starts recording. Later calls only update the configuration.
  ///
  /// Call it before the app creates HTTP clients, and after code that replaces `FlutterError.onError` or
  /// `HttpOverrides.global`: Axer calls what was there before it.
  static void start([AxerConfig config = const AxerConfig()]) {
    if (!isEnabled) return;
    WidgetsFlutterBinding.ensureInitialized();
    final bridge = _bridge ??= NativeBridge();
    bridge.send('start', config.toMap());
    captureHttp(_recorder = Recorder(bridge.send, config, ask: bridge.ask));
    if (config.errors) _captureErrors();
    if (config.debugPrint) _captureDebugPrint();
  }

  /// Records the requests of a background isolate, which has `dart:io` settings of its own. Call it at the
  /// start of the isolate with the `RootIsolateToken.instance` of the main one, after [start] there.
  static void startInIsolate(RootIsolateToken token, [AxerConfig config = const AxerConfig()]) {
    if (!isEnabled) return;
    BackgroundIsolateBinaryMessenger.ensureInitialized(token);
    // No NativeBridge: only the main isolate can be called back.
    captureHttp(_recorder = Recorder(_sendFromIsolate, config, ask: _askFromIsolate));
  }

  static void _sendFromIsolate(String method, Map<String, Object?> arguments) =>
      unawaited(_askFromIsolate(method, arguments));

  static Future<Map<Object?, Object?>?> _askFromIsolate(String method, Map<String, Object?> arguments) async {
    try {
      return await const MethodChannel('io.github.orioneee/axer').invokeMethod(method, arguments);
    } catch (_) {
      return null;
    }
  }

  /// Shows Axer on top of the app.
  static Future<void> open() async => _bridge?.send('open');

  // Logs

  static void v(Object? message, {String? tag, Object? error, StackTrace? stackTrace}) =>
      _log(AxerLogLevel.verbose, message, tag, error, stackTrace);

  static void d(Object? message, {String? tag, Object? error, StackTrace? stackTrace}) =>
      _log(AxerLogLevel.debug, message, tag, error, stackTrace);

  static void i(Object? message, {String? tag, Object? error, StackTrace? stackTrace}) =>
      _log(AxerLogLevel.info, message, tag, error, stackTrace);

  static void w(Object? message, {String? tag, Object? error, StackTrace? stackTrace}) =>
      _log(AxerLogLevel.warning, message, tag, error, stackTrace);

  static void e(Object? message, {String? tag, Object? error, StackTrace? stackTrace}) =>
      _log(AxerLogLevel.error, message, tag, error, stackTrace);

  static void _log(AxerLogLevel level, Object? message, String? tag, Object? error, StackTrace? stackTrace) {
    if (!isEnabled) return;
    final text = [message, ?error, ?stackTrace].join('\n');
    (_print ?? debugPrint)(tag == null ? text : '[$tag] $text');
    recordLog(level, text, tag: tag);
  }

  /// Only records: for lines another logger has printed, for example `package:logging`.
  static void recordLog(AxerLogLevel level, String message, {String? tag, DateTime? time}) => _bridge?.send('log', {
    'level': level.index,
    'tag': tag,
    'message': message,
    'time': (time ?? DateTime.now()).millisecondsSinceEpoch,
  });

  static void _captureDebugPrint() {
    if (_print != null) return;
    final previous = _print = debugPrint;
    debugPrint = (message, {wrapWidth}) {
      previous(message, wrapWidth: wrapWidth);
      // Flutter prints its errors this way, and they have a tab of their own.
      if (message != null && !_isPrintingError) recordLog(AxerLogLevel.debug, message);
    };
  }

  // Errors

  /// Records a handled error. Uncaught ones are recorded without this.
  static void recordError(Object error, [StackTrace? stackTrace]) =>
      _bridge?.send('error', describeError(error, stackTrace ?? StackTrace.current));

  static void _captureErrors() {
    if (_areErrorsCaptured) return;
    _areErrorsCaptured = true;
    final onFlutterError = FlutterError.onError;
    FlutterError.onError = (details) {
      if (!details.silent) {
        final description = describeError(details.exception, details.stack ?? StackTrace.empty);
        final context = details.context;
        _bridge?.send('error', {
          ...description,
          if (context != null) 'message': '${description['message']}\n\nThrown $context',
        });
      }
      _isPrintingError = true;
      try {
        onFlutterError?.call(details);
      } finally {
        _isPrintingError = false;
      }
    };
    final onError = PlatformDispatcher.instance.onError;
    PlatformDispatcher.instance.onError = (error, stackTrace) {
      recordError(error, stackTrace);
      return onError?.call(error, stackTrace) ?? false;
    };
  }

  // Databases

  /// Shows an SQLite file in the Database tab: one opened by `sqflite`.
  ///
  /// The file is opened with the system's SQLite. A database opened with another copy of SQLite (`drift`,
  /// `sqlite3`, SQLCipher) needs [registerDatabaseConnection]: two copies in one process break each other's
  /// file locks and can corrupt the file.
  static void registerDatabase(String path) => _bridge?.send('registerDatabase', {'path': path});

  /// Shows a database through the app's own connection, whatever SQLite and key it is opened with. Calling
  /// it again with the same [name] replaces the connection.
  ///
  /// [execute] has to return the rows of any statement, also of one that writes. [changes] tells when to
  /// read again; without it the app's writes show up when the table is opened again.
  ///
  /// ```dart
  /// // sqlite3
  /// Axer.registerDatabaseConnection('app', execute: db.select, changes: db.updates);
  /// // drift
  /// Axer.registerDatabaseConnection(
  ///   'app',
  ///   execute: (sql, arguments) async {
  ///     final variables = [for (final argument in arguments) Variable(argument)];
  ///     final rows = await db.customSelect(sql, variables: variables).get();
  ///     return [for (final row in rows) row.data];
  ///   },
  ///   changes: db.tableUpdates(),
  /// );
  /// ```
  static void registerDatabaseConnection(String name, {required AxerQuery execute, Stream<void>? changes}) {
    final bridge = _bridge;
    if (bridge == null) return;
    bridge.databases[name] = execute;
    bridge.send('registerDatabaseConnection', {'name': name});
    unawaited(_databaseChanges.remove(name)?.cancel());
    final subscription = changes?.listen((_) => bridge.send('databaseChanged', {'name': name}), onError: (_) {});
    if (subscription != null) _databaseChanges[name] = subscription;
  }

  static final Map<String, StreamSubscription<void>> _databaseChanges = {};

  // Storage

  /// Shows a key-value store in the Storage tab, with its change history from now on. What the legacy
  /// `SharedPreferences` keeps is found without this.
  ///
  /// Without [write] and [remove] the store is read-only. [changes] tells when to read again; without it the
  /// store is read every [interval].
  ///
  /// ```dart
  /// final preferences = SharedPreferencesAsync();
  /// Axer.registerStore(
  ///   'Preferences',
  ///   read: preferences.getAll,
  ///   write: (key, value) => switch (value) {
  ///     bool() => preferences.setBool(key, value),
  ///     int() => preferences.setInt(key, value),
  ///     double() => preferences.setDouble(key, value),
  ///     _ => preferences.setString(key, '$value'),
  ///   },
  ///   remove: preferences.remove,
  /// );
  /// ```
  static void registerStore(
    String name, {
    required FutureOr<Map<String, Object?>> Function() read,
    FutureOr<void> Function(String key, Object value)? write,
    FutureOr<void> Function(String key)? remove,
    Stream<void>? changes,
    Duration interval = const Duration(seconds: 1),
    String group = 'Flutter',
  }) {
    final bridge = _bridge;
    if (bridge == null) return;
    bridge.stores.remove(name)?.dispose();
    bridge.send('registerStore', {'name': name, 'group': group, 'isEditable': write != null && remove != null});
    bridge.stores[name] = StoreBinding(bridge.send, name, read: read, write: write, remove: remove)
      ..watch(changes, interval);
  }

  // Remote debugger and MCP

  /// This device's address on the local network.
  static Future<String?> localAddress() async => _bridge?.call<String>('localAddress');

  /// Lets the Axer remote debugger and browsers (`http://<address>:<port>/`) connect: anyone on the network,
  /// unless [AxerConfig.accessToken] is set. iOS stops it while the app is in the background.
  static void startServer({int port = 53214, bool readOnly = false}) =>
      _bridge?.send('startServer', {'port': port, 'readOnly': readOnly});

  static void stopServer() => _bridge?.send('stopServer');

  /// Lets AI agents connect over MCP at `http://<address>:<port>/mcp`, with the same conditions as
  /// [startServer].
  static void startMcpServer({int port = 53215, bool readOnly = false}) =>
      _bridge?.send('startMcpServer', {'port': port, 'readOnly': readOnly});

  static void stopMcpServer() => _bridge?.send('stopMcpServer');
}
