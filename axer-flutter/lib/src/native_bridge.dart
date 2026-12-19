import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Answers a statement of the inspector; see `Axer.registerDatabaseConnection`.
typedef DatabaseQuery = FutureOr<List<Map<String, Object?>>> Function(String sql, List<Object?> arguments);

/// The channel to the native side. Recording goes one way and silently; the native side calls back to read
/// and change what only Dart can reach.
final class NativeBridge {
  NativeBridge() {
    _channel.setMethodCallHandler(_onCall);
  }

  static const _channel = MethodChannel('io.github.orioneee/axer');

  /// As many rows as the inspector shows for a query.
  static const _maxRows = 5000;

  final Map<String, DatabaseQuery> databases = {};
  final Map<String, StoreBinding> stores = {};

  void send(String method, [Map<String, Object?>? arguments]) => unawaited(_send(method, arguments));

  Future<void> _send(String method, Map<String, Object?>? arguments) async {
    try {
      await _channel.invokeMethod<void>(method, arguments);
    } catch (error) {
      // A debugging tool must not break the app it looks at.
      debugPrintSynchronously('Axer: $method failed: $error');
    }
  }

  Future<Map<Object?, Object?>?> ask(String method, Map<String, Object?> arguments) async {
    try {
      return await _channel.invokeMethod<Map<Object?, Object?>>(method, arguments);
    } catch (error) {
      debugPrintSynchronously('Axer: $method failed: $error');
      return null;
    }
  }

  Future<T?> call<T>(String method, [Map<String, Object?>? arguments]) => _channel.invokeMethod<T>(method, arguments);

  Future<Object?> _onCall(MethodCall call) async {
    final arguments = (call.arguments as Map<Object?, Object?>).cast<String, Object?>();
    final name = arguments['name']! as String;
    switch (call.method) {
      case 'databaseQuery':
        final query = databases[name];
        if (query == null) throw PlatformException(code: 'closed', message: "The app has closed '$name'");
        final values = arguments['arguments'] as List<Object?>? ?? const [];
        final rows = await query(arguments['sql']! as String, values.toList());
        final columns = rows.isEmpty ? const <String>[] : rows.first.keys.toList();
        return {
          'columns': columns,
          'rows': [
            for (final row in rows.take(_maxRows)) [for (final column in columns) encodeValue(row[column])],
          ],
        };
      case 'storeSet':
        await stores[name]?.write?.call(arguments['key']! as String, arguments['value']!);
        await stores[name]?.refresh();
        return null;
      case 'storeRemove':
        await stores[name]?.remove?.call(arguments['key']! as String);
        await stores[name]?.refresh();
        return null;
      default:
        throw MissingPluginException(call.method);
    }
  }
}

/// A value the channel can carry.
Object? encodeValue(Object? value) => switch (value) {
  null || bool() || int() || double() || String() || Uint8List() => value,
  List<int>() => Uint8List.fromList(value),
  List<String>() => value,
  Iterable<Object?>() => [for (final item in value) '$item'],
  _ => value.toString(),
};

/// Keeps the native side up to date with a key-value store.
final class StoreBinding {
  StoreBinding(this._send, this.name, {required this.read, this.write, this.remove});

  final void Function(String method, Map<String, Object?> arguments) _send;
  final String name;
  final FutureOr<Map<String, Object?>> Function() read;
  final FutureOr<void> Function(String key, Object value)? write;
  final FutureOr<void> Function(String key)? remove;

  Map<String, Object?>? _sent;
  Timer? _timer;
  StreamSubscription<void>? _changes;

  void watch(Stream<void>? changes, Duration interval) {
    unawaited(refresh());
    if (changes != null) {
      _changes = changes.listen((_) => refresh(), onError: (_) {});
    } else {
      _timer = Timer.periodic(interval, (_) => refresh());
    }
  }

  Future<void> refresh() async {
    try {
      final entries = {for (final MapEntry(:key, :value) in (await read()).entries) key: encodeValue(value)};
      if (_isSame(_sent, entries)) return;
      _sent = entries;
      _send('storeUpdate', {'name': name, 'entries': entries});
    } catch (error) {
      debugPrintSynchronously("Axer: the store '$name' can't be read: $error");
      dispose();
    }
  }

  void dispose() {
    _timer?.cancel();
    unawaited(_changes?.cancel());
  }

  static bool _isSame(Map<String, Object?>? a, Map<String, Object?> b) =>
      a != null &&
      a.length == b.length &&
      a.entries.every((entry) {
        final other = b[entry.key];
        final value = entry.value;
        if (value is List && other is List) return listEquals(value, other);
        return value == other && (value != null || b.containsKey(entry.key));
      });
}
