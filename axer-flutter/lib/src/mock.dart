import 'dart:async';
import 'dart:typed_data';

/// Asks the native side. Never throws: null when it has no answer.
typedef Ask = Future<Map<Object?, Object?>?> Function(String method, Map<String, Object?> arguments);

enum MockError { timeout, noInternet }

/// What a mock rule wants done with one request. Knows nothing about `dart:io`.
final class Mock {
  Mock(this._ask, this.id, this._plan);

  final Ask _ask;
  final int id;
  final Map<Object?, Object?> _plan;

  /// A rule looks at the body of the request: ask again with it. Nothing else is known until then.
  bool get needsBody => _plan['needsBody'] == true;

  /// How long to wait first.
  Duration get delay => Duration(milliseconds: _plan['delay'] as int? ?? 0);

  MockError? get error =>
      _plan['isTimeout'] == true ? MockError.timeout : (_plan['isNoInternet'] == true ? MockError.noInternet : null);

  /// The URL to call instead of the request's own.
  late final Uri? target = switch (_plan['target']) {
    final String target => Uri.tryParse(target),
    _ => null,
  };

  /// The response, when the server is not to be called.
  late final MockAnswer? answer = switch (_plan['answer']) {
    final Map<Object?, Object?> answer => MockAnswer(answer),
    _ => null,
  };

  bool get editsResponse => _plan['editsResponse'] == true;

  /// What to change in the server's response, and the body the app is to get. [size] is -1 when unknown.
  Future<(MockAnswer, Stream<List<int>>)> edit(Stream<List<int>> body, String? contentType, int size) async {
    Future<Map<Object?, Object?>> ask(int size, [Uint8List? body]) async =>
        await _ask('mockEdit', {'id': id, 'contentType': contentType, 'size': size, 'body': body}) ?? const {};

    final reply = await ask(size);
    final limit = reply['maxBodySize'] as int?;
    if (limit == null) return (MockAnswer(reply), body);

    final chunks = StreamIterator(body);
    final held = BytesBuilder(copy: false);
    while (held.length <= limit && await chunks.moveNext()) {
      held.add(chunks.current);
    }
    final bytes = held.takeBytes();
    // Too large to edit: the app gets it as it is.
    if (bytes.length > limit) return (MockAnswer(await ask(bytes.length)), _resume(bytes, chunks));
    final answer = MockAnswer(await ask(bytes.length, bytes));
    return (answer, Stream.value(answer.body ?? bytes));
  }

  static Stream<List<int>> _resume(Uint8List start, StreamIterator<List<int>> rest) async* {
    try {
      yield start;
      while (await rest.moveNext()) {
        yield rest.current;
      }
    } finally {
      await rest.cancel();
    }
  }
}

/// A response a mock rule makes, or its changes to the server's: what is null stays as the server sent it.
final class MockAnswer {
  MockAnswer(Map<Object?, Object?> answer)
    : status = answer['status'] as int?,
      reason = answer['reason'] as String?,
      body = answer['body'] as Uint8List?,
      _headers = [
        for (final header in answer['headers'] as List<Object?>? ?? const [])
          if (header case [final String name, final String value]) (name, value),
      ];

  final int? status;
  final String? reason;
  final Uint8List? body;
  final List<(String, String)> _headers;

  /// [headers] with the changes. Names are compared without case.
  List<(String, String)> applyTo(Iterable<(String, String)> headers) {
    final replaced = {for (final (name, _) in _headers) name.toLowerCase()};
    return [
      for (final header in headers)
        if (!replaced.contains(header.$1.toLowerCase())) header,
      for (final header in _headers)
        if (header.$2.isNotEmpty) header,
    ];
  }
}
