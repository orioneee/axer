import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'mock.dart';
import 'mock_io.dart';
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
    if (Zone.current[_uncaptured] == true) return open();
    final isRecorded = _recorder.shouldRecord(method, url);
    final mock = await _recorder.mock(method, url);
    if (!isRecorded && mock == null) return open();
    RequestRecord? record;
    // Without a connection there is no request to wrap.
    RequestRecord start() => _recorder.start(method, url, const {}, BodyBuffer(0), mock: mock, isRecorded: isRecorded);
    try {
      if (mock?.error case final error?) {
        record = start();
        // Here, where a real connection fails, so that clients take it for that.
        await Future<void>.delayed(mock!.delay);
        throw mockException(error, url);
      }
      if (mock != null && (mock.needsBody || mock.answer != null || mock.target != null)) {
        return _CapturingRequest(
          await openNowhere(method, url, userAgent: userAgent),
          _recorder,
          isRecorded,
          mock,
          (target) => target == null ? open() : _inner.openUrl(method, target),
        );
      }
      return _CapturingRequest(await open(), _recorder, isRecorded, mock);
    } catch (error, stackTrace) {
      (record ?? start()).fail(error, stackTrace);
      if (mock != null) _recorder.mockDone(mock);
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
  _CapturingRequest(this._inner, this._recorder, this._isRecorded, this._mock, [this._open])
    : _body = BodyBuffer(_recorder.config.maxBodySize),
      _defaults = [if (_open != null) ..._flatten(_inner.headers).keys] {
    _response.future.ignore(); // Whoever waits for it still gets the error.
  }

  HttpClientRequest _inner;
  final Recorder _recorder;
  final bool _isRecorded;
  final Mock? _mock;
  final BodyBuffer _body;
  RequestRecord? _record;

  /// Opens the real request. Set while [_inner] leads nowhere, because a mock rule may answer itself.
  Future<HttpClientRequest> Function(Uri? target)? _open;
  final List<String> _defaults;
  final _held = BytesBuilder();

  final _response = Completer<HttpClientResponse>();
  final _aborted = Completer<Never>()..future.ignore();
  bool _isClosed = false;

  late final bool _isWebSocket = headers.value(HttpHeaders.upgradeHeader)?.toLowerCase() == 'websocket';

  RequestRecord _start([Mock? mock]) => _record ??= _recorder.start(
    method,
    // Axer tells sockets from requests by the scheme.
    _isWebSocket ? uri.replace(scheme: uri.isScheme('https') ? 'wss' : 'ws') : uri,
    _flatten(headers),
    _body,
    mock: mock,
    isRecorded: _isRecorded,
  );

  @override
  Future<HttpClientResponse> close() async {
    if (!_isClosed) {
      _isClosed = true;
      _response.complete(_send());
    }
    return _response.future;
  }

  Future<HttpClientResponse> _send() async {
    var mock = _isWebSocket ? null : _mock;
    if (mock != null && mock.needsBody) {
      mock = await _recorder.mock(method, uri, body: _held.toBytes(), isBodyKnown: true);
    }
    final record = _start(mock);
    try {
      final response = await (mock == null ? _forward() : _follow(mock));
      return _CapturingResponse(response, _recorder, record, uri, _isRecorded, isWebSocket: _isWebSocket);
    } catch (error, stackTrace) {
      record.fail(error, stackTrace);
      rethrow;
    } finally {
      if (mock != null) _recorder.mockDone(mock);
    }
  }

  Future<HttpClientResponse> _follow(Mock mock) async {
    await _unlessAborted(Future<void>.delayed(mock.delay));
    if (mock.error case final error?) throw mockException(error, uri);
    if (mock.answer case final answer?) return MockedResponse.create(answer, Stream.value(answer.body ?? Uint8List(0)));
    final response = await _forward(mock.target);
    if (!mock.editsResponse) return response;
    final (answer, body) = await _unlessAborted(
      mock.edit(response, response.headers.value(HttpHeaders.contentTypeHeader), response.contentLength),
    );
    return MockedResponse.create(answer, body, response);
  }

  Future<T> _unlessAborted<T>(Future<T> future) => Future.any([future, _aborted.future]);

  Future<HttpClientResponse> _forward([Uri? target]) async {
    if (_open case final open?) {
      final opening = open(target);
      opening.then((request) {
        if (_aborted.isCompleted) request.abort();
      }).ignore();
      final request = await _unlessAborted(opening);
      copyRequest(_inner, request, _defaults);
      request.add(_held.takeBytes());
      _inner.abort();
      _inner = request;
      _open = null;
    }
    return _inner.close();
  }

  @override
  Future<HttpClientResponse> get done => _response.future;

  @override
  void abort([Object? exception, StackTrace? stackTrace]) {
    final error = exception ?? const HttpException('Request has been aborted');
    _start().fail(error, stackTrace ?? StackTrace.current);
    if (!_aborted.isCompleted) _aborted.completeError(error, stackTrace);
    if (!_isClosed) {
      _isClosed = true;
      _response.completeError(error, stackTrace);
    }
    _inner.abort(exception, stackTrace);
  }

  @override
  void add(List<int> data) {
    _body.add(data);
    if (_open == null) {
      _inner.add(data);
    } else if (_mock!.needsBody || _mock.target != null) {
      _held.add(data);
    }
  }

  @override
  Future<void> addStream(Stream<List<int>> stream) => _open != null
      ? stream.forEach(add)
      : _inner.addStream(
          stream.map((data) {
            _body.add(data);
            return data;
          }),
        );

  @override
  void write(Object? object) {
    final text = '$object';
    if (_open != null) return add(encoding.encode(text));
    try {
      _body.add(encoding.encode(text));
    } catch (_) {
      // The request itself reports text its encoding can't hold.
    }
    _inner.write(text);
  }

  @override
  void writeAll(Iterable<Object?> objects, [String separator = '']) => write(objects.join(separator));
  @override
  void writeln([Object? object = '']) => write('$object\n');
  @override
  void writeCharCode(int charCode) => write(String.fromCharCode(charCode));
  @override
  void addError(Object error, [StackTrace? stackTrace]) =>
      _open == null ? _inner.addError(error, stackTrace) : abort(error, stackTrace);
  @override
  Future<void> flush() async => _open == null ? _inner.flush() : null;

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
  _CapturingResponse(this._inner, this._recorder, this._record, this._url, this._isRecorded, {this.isWebSocket = false})
    : _body = BodyBuffer(_recorder.config.maxBodySize) {
    // An event stream may never end: show it as soon as it opens.
    if (_contentType?.startsWith('text/event-stream') ?? false) _finish();
  }

  final HttpClientResponse _inner;
  final Recorder _recorder;
  final RequestRecord _record;
  final Uri _url;
  final bool _isRecorded;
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
    final record = _recorder.start(method ?? 'GET', target, const {}, BodyBuffer(0), isRecorded: _isRecorded);
    try {
      return _CapturingResponse(
        await _inner.redirect(method, url, followLoops),
        _recorder,
        record,
        target,
        _isRecorded,
      );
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
