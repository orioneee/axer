import 'dart:math';
import 'dart:typed_data';

import 'axer_config.dart';
import 'mock.dart';

/// Hands an event to the native side. Never throws and is not waited for.
typedef Send = void Function(String method, Map<String, Object?> arguments);

/// Turns what the capture layers see into events for the native side. Knows nothing about `dart:io`.
final class Recorder {
  Recorder(this._send, this.config, {this._ask})
    : _redacted = {for (final name in config.redactedHeaders) name.toLowerCase()};

  final Send _send;
  final Ask? _ask;
  final AxerConfig config;
  final Set<String> _redacted;

  // Isolates share one native side, so each counts from a random start of its own.
  static int _nextId = Random().nextInt(1 << 30) * 0x400000;

  bool shouldRecord(String method, Uri url) {
    if (!config.requests) return false;
    try {
      return config.shouldRecord?.call(method, url) ?? true;
    } catch (_) {
      return true;
    }
  }

  /// What the mock rules want done with a request. Null to leave it alone. They also apply to requests that
  /// are not recorded.
  Future<Mock?> mock(String method, Uri url, {Uint8List? body, bool isBodyKnown = false}) async {
    final ask = _ask;
    if (ask == null || !config.requests) return null;
    final id = _nextId++;
    final plan = await ask('mock', {
      'id': id,
      'method': method.toUpperCase(),
      'url': url.toString(),
      'body': body,
      'isBodyKnown': isBodyKnown,
    });
    return plan == null ? null : Mock(ask, id, plan);
  }

  /// The native side can forget the rule.
  void mockDone(Mock mock) => _send('mockDone', {'id': mock.id});

  /// Without [isRecorded] the result does nothing.
  RequestRecord start(
    String method,
    Uri url,
    Map<String, String> headers,
    BodyBuffer body, {
    Mock? mock,
    bool isRecorded = true,
  }) {
    if (!isRecorded) return RequestRecord._(this, 0).._isOver = true;
    final id = mock?.id ?? _nextId++;
    _send('requestStart', {
      'id': id,
      'method': method.toUpperCase(),
      'url': url.toString(),
      'headers': redact(headers),
      'body': body.bytes,
      'bodySize': body.size,
      'maxBodySize': config.maxBodySize,
    });
    return RequestRecord._(this, id);
  }

  Map<String, String> redact(Map<String, String> headers) => _redacted.isEmpty
      ? headers
      : {
          for (final MapEntry(:key, :value) in headers.entries)
            key: _redacted.contains(key.toLowerCase()) ? '••••' : value,
        };
}

/// One request. Only its first outcome counts.
final class RequestRecord {
  RequestRecord._(this._recorder, this._id);

  final Recorder _recorder;
  final int _id;
  bool _isOver = false;

  int get limit => _recorder.config.maxBodySize;

  void finish(int status, Map<String, String> headers, BodyBuffer body, {String? contentType}) {
    if (_isOver) return;
    _isOver = true;
    _recorder._send('requestFinish', {
      'id': _id,
      'status': status,
      'headers': _recorder.redact(headers),
      'body': body.bytes,
      'bodySize': body.size,
      'contentType': contentType,
    });
  }

  void fail(Object error, StackTrace stackTrace) {
    if (_isOver) return;
    _isOver = true;
    _recorder._send('requestFail', {'id': _id, ...describeError(error, stackTrace)});
  }

  /// The handshake succeeded: the rest of the record is the connection's messages.
  SocketRecord openSocket(Map<String, String> headers) {
    _isOver = true;
    _recorder._send('socketOpen', {'id': _id, 'headers': _recorder.redact(headers)});
    return SocketRecord._(_recorder, _id);
  }
}

final class SocketRecord {
  SocketRecord._(this._recorder, this._id);

  final Recorder _recorder;
  final int _id;
  int? _sentCode;
  bool _sentClose = false;
  bool _isOver = false;

  int get limit => _recorder.config.maxBodySize;
  bool get isClosing => _sentClose;

  /// [bytes] may be the start of a message of [size] bytes.
  void message(Uint8List bytes, int size, {required bool isText, required bool isOutgoing}) {
    if (_isOver) return;
    _recorder._send('socketMessage', {
      'id': _id,
      'data': bytes,
      'size': size,
      'isText': isText,
      'isOutgoing': isOutgoing,
    });
  }

  void closeSent(int? code, String? reason) {
    if (_isOver || _sentClose) return;
    _sentClose = true;
    _sentCode = code;
    _recorder._send('socketCloseSent', {'id': _id, 'code': code ?? 1005, 'reason': reason});
  }

  void closed(int? code, String? reason) {
    if (_isOver) return;
    _isOver = true;
    _recorder._send('socketClosed', {'id': _id, 'code': code ?? 1005, 'reason': reason});
  }

  /// The transport is gone. After a close frame from the app that is a normal end.
  void disconnected([Object? error]) {
    if (_isOver) return;
    if (_sentClose) return closed(_sentCode, null);
    _isOver = true;
    _recorder._send('socketFail', {
      'id': _id,
      'message': error?.toString() ?? 'The connection was lost without a close frame',
    });
  }
}

/// Keeps the first [limit] bytes of a body and counts all of them.
final class BodyBuffer {
  BodyBuffer(this.limit);

  final int limit;
  final BytesBuilder _bytes = BytesBuilder();
  int size = 0;

  bool get isWhole => _bytes.length == size;
  Uint8List get bytes => _bytes.toBytes();

  void add(List<int> data) {
    size += data.length;
    final room = limit - _bytes.length;
    if (room <= 0) return;
    _bytes.add(data.length <= room ? data : data.sublist(0, room));
  }
}

Map<String, Object?> describeError(Object error, StackTrace stackTrace) {
  String message;
  try {
    message = error.toString();
  } catch (_) {
    message = 'The error has no description: its toString() failed';
  }
  return {'name': error.runtimeType.toString(), 'message': message, 'stackTrace': stackTrace.toString()};
}
