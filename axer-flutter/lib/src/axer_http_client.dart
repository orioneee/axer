import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart';

import 'axer.dart';
import 'capture_stub.dart' if (dart.library.io) 'capture_io.dart';
import 'mock.dart';
import 'recorder.dart';
import 'tap.dart';

/// Records what a `package:http` client with a network stack of its own sends on Android: `cronet_http` or
/// `ok_http`. Clients on top of `dart:io` (the default one, `dio`) are recorded without this, and so is
/// everything on iOS.
///
/// ```dart
/// final client = AxerHttpClient(CronetClient.defaultCronetEngine());
/// ```
class AxerHttpClient extends BaseClient {
  AxerHttpClient(this._inner);

  final Client _inner;

  @override
  Future<StreamedResponse> send(BaseRequest request) async {
    final recorder = Axer.recorder;
    if (recorder == null || defaultTargetPlatform != TargetPlatform.android) return _inner.send(request);
    final isRecorded = recorder.shouldRecord(request.method, request.url);
    // A streamed body can be read only once, so rules don't see it.
    final body = request is Request ? request.bodyBytes : null;
    final mock = await recorder.mock(request.method, request.url, body: body, isBodyKnown: true);
    if (!isRecorded && mock == null) return _inner.send(request);
    final limit = recorder.config.maxBodySize;
    final record = recorder.start(
      request.method,
      request.url,
      request.headers,
      BodyBuffer(limit)..add(body ?? utf8.encode('(streamed request body is not captured)')),
      mock: mock,
      isRecorded: isRecorded,
    );
    try {
      final response = await withoutHttpCapture(() => mock == null ? _inner.send(request) : _follow(mock, request));
      return _TappedResponse(response, record, BodyBuffer(limit));
    } catch (error, stackTrace) {
      record.fail(error, stackTrace);
      rethrow;
    } finally {
      if (mock != null) recorder.mockDone(mock);
    }
  }

  Future<StreamedResponse> _follow(Mock mock, BaseRequest request) async {
    await Future.any([
      Future<void>.delayed(mock.delay),
      if (request case Abortable(:final abortTrigger?))
        abortTrigger.then((_) => throw RequestAbortedException(request.url)),
    ]);
    if (mock.error case final error?) {
      throw ClientException(switch (error) {
        MockError.timeout => 'Connection timed out',
        MockError.noInternet => "Failed host lookup: '${request.url.host}'",
      }, request.url);
    }
    if (mock.answer case final answer?) {
      unawaited(request.finalize().drain<void>());
      return _MockedResponse(answer, Stream.value(answer.body ?? const []), request);
    }
    final target = mock.target;
    final response = await _inner.send(target == null ? request : _RedirectedRequest(request, target));
    if (!mock.editsResponse) return response;
    final (answer, body) = await mock.edit(
      response.stream,
      response.headers['content-type'],
      response.contentLength ?? -1,
    );
    return _MockedResponse(answer, body, request, response);
  }

  @override
  void close() => _inner.close();
}

/// [_inner] on its way to another URL.
class _RedirectedRequest extends BaseRequest implements Abortable {
  _RedirectedRequest(this._inner, Uri url) : _body = _inner.finalize(), super(_inner.method, url) {
    // A multipart request has its content type only once it is finalized.
    headers.addAll(_inner.headers);
    headers.removeWhere((name, _) => name.toLowerCase() == 'host');
    contentLength = _inner.contentLength;
    followRedirects = _inner.followRedirects;
    maxRedirects = _inner.maxRedirects;
    persistentConnection = _inner.persistentConnection;
  }

  final BaseRequest _inner;
  final ByteStream _body;

  @override
  Future<void>? get abortTrigger => switch (_inner) {
    Abortable(:final abortTrigger) => abortTrigger,
    _ => null,
  };

  @override
  ByteStream finalize() {
    super.finalize();
    return _body;
  }
}

class _TappedResponse extends StreamedResponse implements BaseResponseWithUrl {
  _TappedResponse(StreamedResponse inner, RequestRecord record, BodyBuffer body)
    : url = _urlOf(inner),
      super(
        tap(
          inner.stream.map((chunk) => chunk is Uint8List ? chunk : Uint8List.fromList(chunk)),
          onData: body.add,
          onError: record.fail,
          onDone: () => _finish(inner, record, body),
          onCancel: () => _finish(inner, record, body),
        ),
        inner.statusCode,
        contentLength: inner.contentLength,
        request: inner.request,
        headers: inner.headers,
        isRedirect: inner.isRedirect,
        persistentConnection: inner.persistentConnection,
        reasonPhrase: inner.reasonPhrase,
      );

  @override
  final Uri url;

  static void _finish(StreamedResponse response, RequestRecord record, BodyBuffer body) =>
      record.finish(response.statusCode, response.headers, body, contentType: response.headers['content-type']);
}

/// A response a mock rule made, or the one of [server] with its changes.
class _MockedResponse extends StreamedResponse implements BaseResponseWithUrl {
  _MockedResponse(MockAnswer answer, Stream<List<int>> body, BaseRequest request, [StreamedResponse? server])
    : url = server == null ? request.url : _urlOf(server),
      super(
        body,
        answer.status ?? server!.statusCode,
        contentLength: answer.body?.length ?? server?.contentLength,
        request: request,
        headers: _headers(answer, server),
        isRedirect: server?.isRedirect ?? false,
        persistentConnection: server?.persistentConnection ?? true,
        reasonPhrase: answer.reason ?? server?.reasonPhrase,
      );

  @override
  final Uri url;

  static Map<String, String> _headers(MockAnswer answer, StreamedResponse? server) {
    final result = <String, String>{};
    for (final (name, value) in answer.applyTo(server?.headers.entries.map((e) => (e.key, e.value)) ?? const [])) {
      result.update(name.toLowerCase(), (other) => '$other, $value', ifAbsent: () => value);
    }
    return result;
  }
}

Uri _urlOf(StreamedResponse response) =>
    response is BaseResponseWithUrl ? (response as BaseResponseWithUrl).url : response.request!.url;
