import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart';

import 'axer.dart';
import 'capture_stub.dart' if (dart.library.io) 'capture_io.dart';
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
    if (recorder == null ||
        defaultTargetPlatform != TargetPlatform.android ||
        !recorder.shouldRecord(request.method, request.url)) {
      return _inner.send(request);
    }
    final limit = recorder.config.maxBodySize;
    final record = recorder.start(
      request.method,
      request.url,
      request.headers,
      BodyBuffer(limit)
        ..add(request is Request ? request.bodyBytes : utf8.encode('(streamed request body is not captured)')),
    );
    try {
      return _TappedResponse(await withoutHttpCapture(() => _inner.send(request)), record, BodyBuffer(limit));
    } catch (error, stackTrace) {
      record.fail(error, stackTrace);
      rethrow;
    }
  }

  @override
  void close() => _inner.close();
}

class _TappedResponse extends StreamedResponse implements BaseResponseWithUrl {
  _TappedResponse(StreamedResponse inner, RequestRecord record, BodyBuffer body)
    : url = inner is BaseResponseWithUrl ? (inner as BaseResponseWithUrl).url : inner.request!.url,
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
