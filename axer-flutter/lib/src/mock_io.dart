import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'mock.dart';

/// What `dart:io` throws in the same situation. Clients recognise it by the text.
SocketException mockException(MockError error, Uri url) => switch (error) {
  MockError.timeout => SocketException(
    'Connection timed out',
    osError: OSError('Connection timed out', Platform.isIOS ? 60 : 110),
    port: url.port,
  ),
  MockError.noInternet => SocketException(
    "Failed host lookup: '${url.host}'",
    osError: Platform.isIOS
        ? const OSError('nodename nor servname provided, or not known', 8)
        : const OSError('No address associated with hostname', 7),
  ),
};

/// A request of `dart:io`, with the headers it has at first, on a connection that leads nowhere.
Future<HttpClientRequest> openNowhere(String method, Uri url, {String? userAgent}) =>
    (_NoOverrides().createHttpClient(null)
          ..userAgent = userAgent
          ..findProxy = ((_) => 'DIRECT')
          ..connectionFactory = (_, _, _) async => ConnectionTask.fromSocket(Future.value(_Nowhere()), () {}))
        .openUrl(method, url);

final class _NoOverrides extends HttpOverrides {}

final class _Nowhere extends Stream<Uint8List> implements Socket {
  final _incoming = StreamController<Uint8List>();

  @override
  StreamSubscription<Uint8List> listen(
    void Function(Uint8List event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => _incoming.stream.listen(onData, onError: onError, onDone: onDone, cancelOnError: cancelOnError);

  @override
  InternetAddress get address => InternetAddress.loopbackIPv4;
  @override
  bool setOption(SocketOption option, bool enabled) => true;
  @override
  void destroy() => unawaited(_incoming.close());

  /// Nothing is ever written to it.
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

/// Makes [to] what the app has made of [from]. [defaults] are the headers [from] had at first: one that is
/// missing now was removed by the app. Others may be missing because only the real client knows them.
void copyRequest(HttpClientRequest from, HttpClientRequest to, Iterable<String> defaults) {
  for (final name in defaults) {
    if (from.headers[name] == null) to.headers.removeAll(name);
  }
  final isSameHost = from.uri.authority == to.uri.authority;
  from.headers.forEach((name, values) {
    if (isSameHost || name != HttpHeaders.hostHeader) to.headers.set(name, values, preserveHeaderCase: true);
  });
  to
    ..followRedirects = from.followRedirects
    ..maxRedirects = from.maxRedirects
    ..bufferOutput = from.bufferOutput
    ..cookies.addAll(from.cookies);
}

/// A response made or changed by a mock rule.
final class MockedResponse extends Stream<List<int>> implements HttpClientResponse {
  MockedResponse._(this._answer, this._body, this.headers, this._server);

  final MockAnswer _answer;
  final Stream<List<int>> _body;

  /// What the rule has changed. Null when the server was not called.
  final HttpClientResponse? _server;

  @override
  final HttpHeaders headers;

  static Future<MockedResponse> create(MockAnswer answer, Stream<List<int>> body, [HttpClientResponse? server]) async {
    // `HttpHeaders` can't be created, and those of a response can't be changed.
    final blank = await openNowhere('GET', Uri.http('localhost'));
    final headers = blank.headers..clear();
    final original = <(String, String)>[];
    server?.headers.forEach((name, values) => original.addAll(values.map((value) => (name, value))));
    for (final (name, value) in answer.applyTo(original)) {
      try {
        headers.add(name, value);
      } on FormatException {
        // `dart:io` reads values it refuses to write.
      }
    }
    return MockedResponse._(answer, body, headers, server);
  }

  @override
  StreamSubscription<List<int>> listen(
    void Function(List<int> event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => _body.listen(onData, onError: onError, onDone: onDone, cancelOnError: cancelOnError);

  @override
  int get statusCode => _answer.status ?? _server!.statusCode;
  @override
  String get reasonPhrase => _answer.reason ?? _server?.reasonPhrase ?? '';
  @override
  int get contentLength => _answer.body?.length ?? _server?.contentLength ?? -1;
  @override
  HttpClientResponseCompressionState get compressionState => _answer.body == null && _server != null
      ? _server.compressionState
      : HttpClientResponseCompressionState.notCompressed;
  @override
  bool get persistentConnection => _server?.persistentConnection ?? true;
  @override
  bool get isRedirect =>
      const {301, 302, 303, 307, 308}.contains(statusCode) && headers[HttpHeaders.locationHeader] != null;
  @override
  List<RedirectInfo> get redirects => _server?.redirects ?? const [];
  @override
  List<Cookie> get cookies => [
    for (final value in headers[HttpHeaders.setCookieHeader] ?? const <String>[]) Cookie.fromSetCookieValue(value),
  ];
  @override
  X509Certificate? get certificate => _server?.certificate;
  @override
  HttpConnectionInfo? get connectionInfo => _server?.connectionInfo;
  @override
  Future<Socket> detachSocket() => _server?.detachSocket() ?? (throw StateError(_noServer));
  @override
  Future<HttpClientResponse> redirect([String? method, Uri? url, bool? followLoops]) =>
      _server?.redirect(method, url, followLoops) ?? (throw StateError(_noServer));

  static const _noServer = 'A mock rule in Axer made this response: there is no connection';
}
