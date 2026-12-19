import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'recorder.dart';
import 'tap.dart';

/// The socket `dart:io` gets after a WebSocket handshake. It only sees frames, so they are read here, next
/// to the WebSocket itself; the bytes go through untouched.
final class CapturingSocket extends Stream<Uint8List> implements Socket {
  /// [extensions] is the `Sec-WebSocket-Extensions` header of the response.
  CapturingSocket(this._inner, this._record, String extensions) {
    final options = extensions.toLowerCase().split(';').map((option) => option.trim()).toSet();
    final isCompressed = options.contains('permessage-deflate');
    _incoming = FrameReader(
      limit: _record.limit,
      isCompressed: isCompressed,
      keepsContext: !options.contains('server_no_context_takeover'),
      onMessage: (bytes, size, isText) => _record.message(bytes, size, isText: isText, isOutgoing: false),
      onClose: _record.closed,
    );
    _outgoing = FrameReader(
      limit: _record.limit,
      isCompressed: isCompressed,
      keepsContext: !options.contains('client_no_context_takeover'),
      onMessage: (bytes, size, isText) => _record.message(bytes, size, isText: isText, isOutgoing: true),
      onClose: _record.closeSent,
    );
  }

  final Socket _inner;
  final SocketRecord _record;
  late final FrameReader _incoming;
  late final FrameReader _outgoing;

  /// The app may stop listening and close the WebSocket later. Then nothing reads the answer to that.
  bool _isRead = true;

  @override
  StreamSubscription<Uint8List> listen(
    void Function(Uint8List event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => tap<Uint8List>(
    _inner,
    onData: _incoming.add,
    onError: (error, _) => _record.disconnected(error),
    onDone: _record.disconnected,
    onCancel: () {
      _isRead = false;
      if (_record.isClosing) _record.disconnected();
    },
  ).listen(onData, onError: onError, onDone: onDone, cancelOnError: cancelOnError);

  @override
  void add(List<int> data) {
    _outgoing.add(data);
    _inner.add(data);
  }

  @override
  Future<void> addStream(Stream<List<int>> stream) => _inner.addStream(
    stream.map((data) {
      _outgoing.add(data);
      return data;
    }),
  );

  @override
  void destroy() {
    _record.disconnected();
    _inner.destroy();
  }

  // dart:io writes frames only with add and addStream.
  @override
  void write(Object? object) => _inner.write(object);
  @override
  void writeAll(Iterable<Object?> objects, [String separator = '']) => _inner.writeAll(objects, separator);
  @override
  void writeln([Object? object = '']) => _inner.writeln(object);
  @override
  void writeCharCode(int charCode) => _inner.writeCharCode(charCode);
  @override
  void addError(Object error, [StackTrace? stackTrace]) => _inner.addError(error, stackTrace);
  @override
  Future<void> flush() => _inner.flush();
  @override
  Future<void> close() => _inner.close().whenComplete(() {
    if (!_isRead) _record.disconnected();
  });
  @override
  Future<void> get done => _inner.done;
  @override
  Encoding get encoding => _inner.encoding;
  @override
  set encoding(Encoding value) => _inner.encoding = value;
  @override
  bool setOption(SocketOption option, bool enabled) => _inner.setOption(option, enabled);
  @override
  Uint8List getRawOption(RawSocketOption option) => _inner.getRawOption(option);
  @override
  void setRawOption(RawSocketOption option) => _inner.setRawOption(option);
  @override
  InternetAddress get address => _inner.address;
  @override
  InternetAddress get remoteAddress => _inner.remoteAddress;
  @override
  int get port => _inner.port;
  @override
  int get remotePort => _inner.remotePort;
}

/// Reads one direction of a WebSocket (RFC 6455, with permessage-deflate of RFC 7692) from chunks of any
/// size. Keeps at most [limit] bytes of a message. It never throws: on data it can't read it goes silent.
final class FrameReader {
  FrameReader({
    required this.limit,
    required this.onMessage,
    required this.onClose,
    this.isCompressed = false,
    this.keepsContext = true,
  });

  final int limit;
  final bool isCompressed;

  /// Whether a compressed message may refer to the previous ones.
  final bool keepsContext;

  /// The bytes are cut to [limit], the size is the real one.
  final void Function(Uint8List bytes, int size, bool isText) onMessage;
  final void Function(int? code, String? reason) onClose;

  static const _continuation = 0, _text = 1, _close = 8;

  bool _isBroken = false;
  final _header = <int>[];

  // The current frame.
  bool _inPayload = false;
  bool _isFinal = false;
  int _opcode = 0;
  int _remaining = 0;
  int _position = 0;
  Uint8List? _mask;
  BytesBuilder _control = BytesBuilder();

  // The current message, of one or more frames. Control frames may come between them.
  bool _isText = false;
  bool _isMessageCompressed = false;
  BodyBuffer _message = BodyBuffer(0);
  RawZLibFilter? _inflater;

  void add(List<int> data) {
    if (_isBroken) return;
    try {
      _read(data);
    } catch (_) {
      _isBroken = true;
    }
  }

  void _read(List<int> data) {
    var offset = 0;
    while (offset < data.length || (_inPayload && _remaining == 0)) {
      if (!_inPayload) {
        _header.add(data[offset++]);
        _parseHeader();
        continue;
      }
      final count = _remaining < data.length - offset ? _remaining : data.length - offset;
      if (count > 0) {
        _payload(data, offset, count);
        offset += count;
        _remaining -= count;
      }
      if (_remaining == 0) {
        _inPayload = false;
        _frameEnd();
      }
    }
  }

  void _parseHeader() {
    if (_header.length < 2) return;
    final shortLength = _header[1] & 0x7f;
    final lengthBytes = shortLength == 126 ? 2 : (shortLength == 127 ? 8 : 0);
    final isMasked = _header[1] & 0x80 != 0;
    if (_header.length < 2 + lengthBytes + (isMasked ? 4 : 0)) return;

    var length = shortLength;
    if (lengthBytes > 0) {
      length = 0;
      for (var i = 0; i < lengthBytes; i++) {
        length = length << 8 | _header[2 + i];
      }
    }
    if (length < 0) throw const FormatException('Frame length');
    _mask = isMasked ? Uint8List.fromList(_header.sublist(2 + lengthBytes)) : null;
    _isFinal = _header[0] & 0x80 != 0;
    _opcode = _header[0] & 0x0f;
    _remaining = length;
    _position = 0;
    _inPayload = true;
    if (_opcode >= _close) {
      _control = BytesBuilder();
    } else if (_opcode != _continuation) {
      _isText = _opcode == _text;
      _isMessageCompressed = isCompressed && _header[0] & 0x40 != 0;
      _message = BodyBuffer(limit);
    }
    _header.clear();
  }

  void _payload(List<int> data, int offset, int count) {
    // A copy: the app's bytes must stay as they are.
    final chunk = Uint8List(count)..setRange(0, count, data, offset);
    if (_mask case final mask?) {
      for (var i = 0; i < count; i++) {
        chunk[i] ^= mask[(_position + i) & 3];
      }
    }
    _position += count;
    if (_opcode >= _close) {
      _control.add(chunk);
    } else if (_isMessageCompressed) {
      _inflate(chunk);
    } else {
      _message.add(chunk);
    }
  }

  /// All of a message has to go through, also past [limit]: later messages may refer to it.
  void _inflate(Uint8List chunk) {
    final inflater = _inflater ??= RawZLibFilter.inflateFilter(raw: true);
    inflater.process(chunk, 0, chunk.length);
    for (var out = inflater.processed(); out != null; out = inflater.processed()) {
      _message.add(out);
    }
  }

  void _frameEnd() {
    if (_opcode == _close) {
      final payload = _control.takeBytes();
      final code = payload.length < 2 ? null : payload[0] << 8 | payload[1];
      final reason = payload.length <= 2 ? null : utf8.decode(payload.sublist(2), allowMalformed: true);
      onClose(code, reason);
    } else if (_opcode < _close && _isFinal) {
      if (_isMessageCompressed) {
        // The sender leaves this end of a deflate block out.
        _inflate(Uint8List.fromList(const [0x00, 0x00, 0xff, 0xff]));
        if (!keepsContext) _inflater = null;
      }
      final message = _message;
      _message = BodyBuffer(0);
      onMessage(_isText ? _wholeCharacters(message) : message.bytes, message.size, _isText);
    }
  }

  static Uint8List _wholeCharacters(BodyBuffer text) {
    final bytes = text.bytes;
    if (text.isWhole) return bytes;
    var last = bytes.length - 1;
    while (last > 0 && bytes[last] & 0xc0 == 0x80) {
      last--;
    }
    if (last < 0) return bytes;
    final length = switch (bytes[last]) {
      >= 0xf0 => 4,
      >= 0xe0 => 3,
      >= 0xc0 => 2,
      _ => 1,
    };
    return last + length > bytes.length ? Uint8List.sublistView(bytes, 0, last) : bytes;
  }
}
