import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'recorder.dart';
import 'tap.dart';
import 'web_socket_capture.dart';

const _uncaptured = #axerUncaptured;

/// Records every `HttpClient` created from now on in this isolate.
void captureHttp(Recorder recorder) {
  final current = HttpOverrides.current;
  HttpOverrides.global = AxerHttpOverrides(
    recorder,
    // After Axer.start() is called again: don't record twice.
    current is AxerHttpOverrides ? current.previous : current,
  );
}

/// For a request that is recorded elsewhere.
T withoutHttpCapture<T>(T Function() action) => runZoned(action, zoneValues: {_uncaptured: true});

final class AxerHttpOverrides extends HttpOverrides {
  AxerHttpOverrides(this._recorder, this.previous);

  final Recorder _recorder;

  /// What the app has set, for example to accept a test certificate.
  final HttpOverrides? previous;

  @override
  HttpClient createHttpClient(SecurityContext? context) =>
      CapturingHttpClient(previous?.createHttpClient(context) ?? super.createHttpClient(context), _recorder);

  @override
  String findProxyFromEnvironment(Uri url, Map<String, String>? environment) =>
      previous?.findProxyFromEnvironment(url, environment) ?? super.findProxyFromEnvironment(url, environment);
}

final class CapturingHttpClient implements HttpClient {
  CapturingHttpClient(this._inner, this._recorder);

  final HttpClient _inner;
  final Recorder _recorder;

  Future<HttpClientRequest> _open(String method, Uri url, Future<HttpClientRequest> Function() open) async {
    if (Zone.current[_uncaptured] == true || !_recorder.shouldRecord(method, url)) return open();
    try {
      return _CapturingRequest(await open(), _recorder);
    } catch (error, stackTrace) {
      // The connection could not be made, so there is no request to wrap.
      _recorder.start(method, url, const {}, BodyBuffer(0)).fail(error, stackTrace);
      rethrow;
    }
  }

  @override
  Future<HttpClientRequest> open(String method, String host, int port, String path) => _open(
    method,
    Uri.parse('http://$host:$port${path.startsWith('/') ? path : '/$path'}'),
    () => _inner.open(method, host, port, path),
  );

  @override
  Future<HttpClientRequest> openUrl(String method, Uri url) => _open(method, url, () => _inner.openUrl(method, url));

  @override
  Future<HttpClientRequest> get(String host, int port, String path) => open('GET', host, port, path);
  @override
  Future<HttpClientRequest> getUrl(Uri url) => openUrl('GET', url);
  @override
  Future<HttpClientRequest> post(String host, int port, String path) => open('POST', host, port, path);
  @override
  Future<HttpClientRequest> postUrl(Uri url) => openUrl('POST', url);
  @override
  Future<HttpClientRequest> put(String host, int port, String path) => open('PUT', host, port, path);
  @override
  Future<HttpClientRequest> putUrl(Uri url) => openUrl('PUT', url);
  @override
  Future<HttpClientRequest> delete(String host, int port, String path) => open('DELETE', host, port, path);
  @override
  Future<HttpClientRequest> deleteUrl(Uri url) => openUrl('DELETE', url);
  @override
  Future<HttpClientRequest> patch(String host, int port, String path) => open('PATCH', host, port, path);
  @override
  Future<HttpClientRequest> patchUrl(Uri url) => openUrl('PATCH', url);
  @override
  Future<HttpClientRequest> head(String host, int port, String path) => open('HEAD', host, port, path);
  @override
  Future<HttpClientRequest> headUrl(Uri url) => openUrl('HEAD', url);

  @override
  Duration get idleTimeout => _inner.idleTimeout;
  @override
  set idleTimeout(Duration value) => _inner.idleTimeout = value;
  @override
  Duration? get connectionTimeout => _inner.connectionTimeout;
  @override
  set connectionTimeout(Duration? value) => _inner.connectionTimeout = value;
  @override
  int? get maxConnectionsPerHost => _inner.maxConnectionsPerHost;
  @override
  set maxConnectionsPerHost(int? value) => _inner.maxConnectionsPerHost = value;
  @override
  bool get autoUncompress => _inner.autoUncompress;
  @override
  set autoUncompress(bool value) => _inner.autoUncompress = value;
  @override
  String? get userAgent => _inner.userAgent;
  @override
  set userAgent(String? value) => _inner.userAgent = value;

  @override
  set authenticate(Future<bool> Function(Uri url, String scheme, String? realm)? f) => _inner.authenticate = f;
  @override
  set authenticateProxy(Future<bool> Function(String host, int port, String scheme, String? realm)? f) =>
      _inner.authenticateProxy = f;
  @override
  set badCertificateCallback(bool Function(X509Certificate cert, String host, int port)? callback) =>
      _inner.badCertificateCallback = callback;
  @override
  set connectionFactory(Future<ConnectionTask<Socket>> Function(Uri url, String? proxyHost, int? proxyPort)? f) =>
      _inner.connectionFactory = f;
  @override
  set findProxy(String Function(Uri url)? f) => _inner.findProxy = f;
  @override
  set keyLog(Function(String line)? callback) => _inner.keyLog = callback;
  @override
  void addCredentials(Uri url, String realm, HttpClientCredentials credentials) =>
      _inner.addCredentials(url, realm, credentials);
  @override
  void addProxyCredentials(String host, int port, String realm, HttpClientCredentials credentials) =>
      _inner.addProxyCredentials(host, port, realm, credentials);
  @override
  void close({bool force = false}) => _inner.close(force: force);
}

Map<String, String> _flatten(HttpHeaders headers) {
  final result = <String, String>{};
  headers.forEach((name, values) => result[name] = values.join(', '));
  return result;
}

/// The record starts when the app closes the request: only then its headers and body are final.
final class _CapturingRequest implements HttpClientRequest {
  _CapturingRequest(this._inner, this._recorder) : _body = BodyBuffer(_recorder.config.maxBodySize);

  final HttpClientRequest _inner;
  final Recorder _recorder;
  final BodyBuffer _body;
  _CapturingResponse? _response;

  late final bool _isWebSocket = headers.value(HttpHeaders.upgradeHeader)?.toLowerCase() == 'websocket';

  late final RequestRecord _record = _recorder.start(
    method,
    // Axer tells sockets from requests by the scheme.
    _isWebSocket ? uri.replace(scheme: uri.isScheme('https') ? 'wss' : 'ws') : uri,
    _flatten(headers),
    _body,
  );

  HttpClientResponse _wrap(HttpClientResponse response) =>
      _response ??= _CapturingResponse(response, _recorder, _record, uri, isWebSocket: _isWebSocket);

  @override
  Future<HttpClientResponse> close() async {
    _record; // Starts it.
    try {
      return _wrap(await _inner.close());
    } catch (error, stackTrace) {
      _record.fail(error, stackTrace);
      rethrow;
    }
  }

  @override
  Future<HttpClientResponse> get done => _inner.done.then(_wrap);

  @override
  void abort([Object? exception, StackTrace? stackTrace]) {
    _record.fail(exception ?? const HttpException('Request has been aborted'), stackTrace ?? StackTrace.current);
    _inner.abort(exception, stackTrace);
  }

  void _addText(String text) {
    try {
      _body.add(encoding.encode(text));
    } catch (_) {
      // The request itself reports text its encoding can't hold.
    }
  }

  @override
  void add(List<int> data) {
    _body.add(data);
    _inner.add(data);
  }

  @override
  Future<void> addStream(Stream<List<int>> stream) => _inner.addStream(
    stream.map((data) {
      _body.add(data);
      return data;
    }),
  );

  @override
  void write(Object? object) {
    final text = '$object';
    _addText(text);
    _inner.write(text);
  }

  @override
  void writeAll(Iterable<Object?> objects, [String separator = '']) => write(objects.join(separator));
  @override
  void writeln([Object? object = '']) => write('$object\n');
  @override
  void writeCharCode(int charCode) => write(String.fromCharCode(charCode));
  @override
  void addError(Object error, [StackTrace? stackTrace]) => _inner.addError(error, stackTrace);
  @override
  Future<void> flush() => _inner.flush();

  @override
  Encoding get encoding => _inner.encoding;
  @override
  set encoding(Encoding value) => _inner.encoding = value;
  @override
  bool get persistentConnection => _inner.persistentConnection;
  @override
  set persistentConnection(bool value) => _inner.persistentConnection = value;
  @override
  bool get followRedirects => _inner.followRedirects;
  @override
  set followRedirects(bool value) => _inner.followRedirects = value;
  @override
  int get maxRedirects => _inner.maxRedirects;
  @override
  set maxRedirects(int value) => _inner.maxRedirects = value;
  @override
  int get contentLength => _inner.contentLength;
  @override
  set contentLength(int value) => _inner.contentLength = value;
  @override
  bool get bufferOutput => _inner.bufferOutput;
  @override
  set bufferOutput(bool value) => _inner.bufferOutput = value;
  @override
  String get method => _inner.method;
  @override
  Uri get uri => _inner.uri;
  @override
  HttpHeaders get headers => _inner.headers;
  @override
  List<Cookie> get cookies => _inner.cookies;
  @override
  HttpConnectionInfo? get connectionInfo => _inner.connectionInfo;
}

final class _CapturingResponse extends Stream<List<int>> implements HttpClientResponse {
  _CapturingResponse(this._inner, this._recorder, this._record, this._url, {this.isWebSocket = false})
    : _body = BodyBuffer(_recorder.config.maxBodySize) {
    // An event stream may never end: show it as soon as it opens.
    if (_contentType?.startsWith('text/event-stream') ?? false) _finish();
  }

  final HttpClientResponse _inner;
  final Recorder _recorder;
  final RequestRecord _record;
  final Uri _url;
  final BodyBuffer _body;
  final bool isWebSocket;

  String? get _contentType => headers.value(HttpHeaders.contentTypeHeader);

  void _finish() => _record.finish(statusCode, _flatten(headers), _decoded(), contentType: _contentType);

  /// The body as text, also for a client that decompresses it itself.
  BodyBuffer _decoded() {
    if (compressionState != HttpClientResponseCompressionState.compressed || !_body.isWhole) return _body;
    try {
      return BodyBuffer(_body.limit)..add(gzip.decode(_body.bytes));
    } catch (_) {
      return _body;
    }
  }

  @override
  StreamSubscription<List<int>> listen(
    void Function(List<int> event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => tap<List<int>>(
    _inner,
    onData: _body.add,
    onError: _record.fail,
    onDone: _finish,
    onCancel: _finish,
  ).listen(onData, onError: onError, onDone: onDone, cancelOnError: cancelOnError);

  @override
  Future<Socket> detachSocket() async {
    final socket = await _inner.detachSocket();
    if (!isWebSocket || statusCode != HttpStatus.switchingProtocols) {
      _finish();
      return socket;
    }
    return CapturingSocket(
      socket,
      _record.openSocket(_flatten(headers)),
      headers.value('sec-websocket-extensions') ?? '',
    );
  }

  @override
  Future<HttpClientResponse> redirect([String? method, Uri? url, bool? followLoops]) async {
    _finish();
    final location = headers.value(HttpHeaders.locationHeader);
    final target = url ?? (location == null ? _url : _url.resolve(location));
    final record = _recorder.start(method ?? 'GET', target, const {}, BodyBuffer(0));
    try {
      return _CapturingResponse(await _inner.redirect(method, url, followLoops), _recorder, record, target);
    } catch (error, stackTrace) {
      record.fail(error, stackTrace);
      rethrow;
    }
  }

  @override
  int get statusCode => _inner.statusCode;
  @override
  String get reasonPhrase => _inner.reasonPhrase;
  @override
  int get contentLength => _inner.contentLength;
  @override
  HttpClientResponseCompressionState get compressionState => _inner.compressionState;
  @override
  bool get persistentConnection => _inner.persistentConnection;
  @override
  bool get isRedirect => _inner.isRedirect;
  @override
  List<RedirectInfo> get redirects => _inner.redirects;
  @override
  HttpHeaders get headers => _inner.headers;
  @override
  List<Cookie> get cookies => _inner.cookies;
  @override
  X509Certificate? get certificate => _inner.certificate;
  @override
  HttpConnectionInfo? get connectionInfo => _inner.connectionInfo;
}
