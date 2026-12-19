import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:axer_flutter/src/axer_config.dart';
import 'package:axer_flutter/src/capture_io.dart';
import 'package:axer_flutter/src/recorder.dart';
import 'package:axer_flutter/src/web_socket_capture.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

typedef Event = ({String method, Map<String, Object?> arguments});

/// The real `dart:io` client against a real server on this machine, without Flutter's test overrides.
void main() {
  late HttpServer server;
  late List<Event> events;

  Future<void> capture(Future<void> Function() body, [AxerConfig config = const AxerConfig()]) {
    final recorder = Recorder((method, arguments) => events.add((method: method, arguments: arguments)), config);
    return HttpOverrides.runWithHttpOverrides(body, AxerHttpOverrides(recorder, null));
  }

  Uri url(String path, [String scheme = 'http']) => Uri.parse('$scheme://localhost:${server.port}$path');
  List<Event> named(String method) => events.where((event) => event.method == method).toList();
  String body(Event event) => utf8.decode(event.arguments['body']! as Uint8List);

  /// `flutter test` has opened a WebSocket of its own, so the client all of them share is not captured here.
  Future<WebSocket> connect(String url) => WebSocket.connect(url, customClient: HttpClient());

  /// Waits for an event: the last ones of a socket come after the app's own callbacks.
  Future<Event> event(String method) async {
    for (var i = 0; i < 500 && named(method).isEmpty; i++) {
      await Future<void>.delayed(const Duration(milliseconds: 10));
    }
    return named(method).single;
  }

  setUp(() async {
    events = [];
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    server.autoCompress = true;
    server.listen((request) async {
      final response = request.response;
      switch (request.uri.path) {
        case '/socket' || '/plain-socket' || '/closing-socket':
          final socket = await WebSocketTransformer.upgrade(
            request,
            compression: request.uri.path == '/plain-socket'
                ? CompressionOptions.compressionOff
                : CompressionOptions.compressionDefault,
          );
          if (request.uri.path == '/closing-socket') return socket.close(4001, 'Go away');
          socket.listen(socket.add);
        case '/echo':
          response.headers.contentType = ContentType.json;
          await response.addStream(request);
          await response.close();
        case '/redirect':
          await response.redirect(url('/echo'));
        case '/events':
          response.bufferOutput = false; // Otherwise the compressor holds the first event back.
          response.headers.set('content-type', 'text/event-stream');
          response.write('data: 1\n\n');
          await response.flush();
        case '/broken':
          final socket = await response.detachSocket(writeHeaders: false);
          socket.write('HTTP/1.1 200 OK\r\ncontent-length: 100\r\n\r\npart');
          await socket.flush();
          socket.destroy();
        default:
          response.statusCode = 404;
          response.write('x' * 1000);
          await response.close();
      }
    });
  });

  tearDown(() => server.close(force: true));

  test('records a request of package:http with both bodies', () async {
    await capture(() async {
      final response = await http.post(
        url('/echo?a=1'),
        headers: {'Authorization': 'secret'},
        body: '{"name":"Аксер"}',
      );
      expect(response.body, '{"name":"Аксер"}');
    }, const AxerConfig(redactedHeaders: {'authorization'}));

    final start = named('requestStart').single;
    expect(start.arguments['method'], 'POST');
    expect(start.arguments['url'], '${url('/echo?a=1')}');
    expect(start.arguments['headers'], containsPair('Authorization', '••••'));
    expect(body(start), '{"name":"Аксер"}');
    final finish = named('requestFinish').single;
    expect(finish.arguments['id'], start.arguments['id']);
    expect(finish.arguments['status'], 200);
    expect(finish.arguments['contentType'], contains('json'));
    expect(body(finish), '{"name":"Аксер"}');
  });

  test('keeps at most the limit and reports the real size', () async {
    await capture(() async {
      expect((await http.get(url('/missing'))).body, hasLength(1000));
    }, const AxerConfig(maxBodySize: 10));
    final finish = named('requestFinish').single;
    expect(finish.arguments['status'], 404);
    expect(body(finish), 'x' * 10);
    expect(finish.arguments['bodySize'], 1000);
  });

  test('shows the text of a body the app decompresses itself', () async {
    await capture(() async {
      final client = HttpClient()..autoUncompress = false;
      final response = await (await client.getUrl(url('/missing'))).close();
      final bytes = await response.fold(<int>[], (all, chunk) => all..addAll(chunk));
      expect(gzip.decode(bytes), hasLength(1000));
    });
    expect(body(named('requestFinish').single), 'x' * 1000);
  });

  test('records everything written to a request', () async {
    await capture(() async {
      final request = await HttpClient().postUrl(url('/echo'));
      request.headers.contentType = ContentType('text', 'plain', charset: 'utf-8');
      request
        ..write('é')
        ..writeln(1)
        ..writeAll(['a', 'b'], ',')
        ..writeCharCode(0x21)
        ..add([0x3f]);
      await request.addStream(Stream.value(utf8.encode('end')));
      expect(await utf8.decodeStream(await request.close()), 'é1\na,b!?end');
    });
    expect(body(named('requestStart').single), 'é1\na,b!?end');
  });

  test('records a failed connection, a broken response and an aborted request', () async {
    await capture(() async {
      final closed = await ServerSocket.bind(InternetAddress.loopbackIPv4, 0);
      final port = closed.port;
      await closed.close();
      await expectLater(http.get(Uri.parse('http://localhost:$port/')), throwsA(isA<http.ClientException>()));
      await expectLater(http.get(url('/broken')), throwsA(isA<http.ClientException>()));
      final request = await HttpClient().getUrl(url('/events'));
      unawaited(request.done.then((_) {}, onError: (Object _) {}));
      request.abort();
    });
    expect(named('requestStart'), hasLength(3));
    expect(named('requestFail').map((event) => event.arguments['name']), [
      contains('SocketException'),
      'HttpException',
      'HttpException',
    ]);
    expect(named('requestFinish'), isEmpty);
  });

  test('finishes an event stream when it opens and a response the app stops reading', () async {
    await capture(() async {
      final client = HttpClient();
      final stream = await (await client.getUrl(url('/events'))).close();
      expect(named('requestFinish'), hasLength(1));
      await stream.first;
      await (await (await client.getUrl(url('/missing'))).close()).listen((_) {}).cancel();
      expect(named('requestFinish'), hasLength(2));
      client.close(force: true);
    });
  });

  test('follows redirects, also by hand', () async {
    await capture(() async {
      expect((await http.get(url('/redirect'))).statusCode, 200);
      final request = await HttpClient().getUrl(url('/redirect'));
      request.followRedirects = false;
      final response = await request.close();
      expect((await response.redirect()).statusCode, 200);
    });
    expect(named('requestStart').map((event) => event.arguments['url']), [
      '${url('/redirect')}',
      '${url('/redirect')}',
      '${url('/echo')}',
    ]);
  });

  test('leaves out what the app does not want recorded', () async {
    await capture(() async {
      await http.get(url('/missing'));
      await withoutHttpCapture(() => http.get(url('/echo')));
    }, AxerConfig(shouldRecord: (method, url) => url.path != '/missing'));
    expect(events, isEmpty);
  });

  // The limit falls between letters of two bytes, and then in the middle of one.
  for (final (path, limit, kept) in [('/socket', 101, 101), ('/plain-socket', 100, 99)]) {
    test('records the messages of a WebSocket ($path)', () async {
      final long = 'Привет ' * 20000;
      await capture(() async {
        final socket = await connect('${url(path, 'ws')}');
        final messages = StreamIterator<dynamic>(socket);
        // Repeated text makes a compressed message refer to the one before it.
        for (final message in [
          'hello',
          'hello',
          long,
          Uint8List.fromList([1, 2, 3]),
          '',
        ]) {
          socket.add(message);
          expect(await messages.moveNext(), isTrue);
          expect(messages.current, message);
        }
        unawaited(socket.close(4000, 'Done'));
        expect(await messages.moveNext(), isFalse);
      }, AxerConfig(maxBodySize: limit));

      final closed = await event('socketClosed');
      expect(named('requestStart').single.arguments['url'], '${url(path, 'ws')}');
      expect(named('requestFinish'), isEmpty);
      for (final isOutgoing in [true, false]) {
        final messages = named('socketMessage').where((event) => event.arguments['isOutgoing'] == isOutgoing).toList();
        expect(messages.map((event) => event.arguments['isText']), [true, true, true, false, true]);
        expect(messages.map((event) => event.arguments['size']), [5, 5, utf8.encode(long).length, 3, 0]);
        expect(utf8.decode(messages[1].arguments['data']! as Uint8List), 'hello');
        final cut = utf8.decode(messages[2].arguments['data']! as Uint8List);
        expect(long, startsWith(cut));
        expect(utf8.encode(cut), hasLength(kept));
        expect(messages[3].arguments['data'], [1, 2, 3]);
      }
      expect(named('socketCloseSent').single.arguments, containsPair('code', 4000));
      expect(closed.arguments, containsPair('code', 4000));
    });
  }

  test('records the end of a WebSocket the app has stopped listening to', () async {
    await capture(() async {
      final socket = await connect('${url('/socket', 'ws')}');
      socket.add('hello');
      expect(await socket.first, 'hello');
      await socket.close(4000, 'Done');
    });
    expect((await event('socketClosed')).arguments, containsPair('code', 4000));
    expect(named('socketFail'), isEmpty);
  });

  test('records a WebSocket closed by the server, one that breaks and one that is refused', () async {
    await capture(() async {
      final socket = await connect('${url('/closing-socket', 'ws')}');
      await socket.drain<void>();
      final closed = await event('socketClosed');
      expect(closed.arguments, allOf(containsPair('code', 4001), containsPair('reason', 'Go away')));

      events.clear();
      await expectLater(connect('${url('/missing', 'ws')}'), throwsA(isA<WebSocketException>()));
      expect((await event('requestFinish')).arguments['status'], 404);

      events.clear();
      // A connection that can be cut in the middle.
      final proxy = await ServerSocket.bind(InternetAddress.loopbackIPv4, 0);
      final ends = <Socket>[];
      proxy.listen((client) async {
        final upstream = await Socket.connect('localhost', server.port);
        ends.addAll([client, upstream]);
        upstream.listen(client.add);
        client.listen(upstream.add);
      });
      final broken = await connect('ws://localhost:${proxy.port}/socket');
      for (final end in ends) {
        end.destroy();
      }
      await broken.drain<void>();
      await event('socketFail');
      await proxy.close();
    });
  });

  test('reads frames from chunks of any size', () {
    final messages = <String>[];
    final closes = <int?>[];
    List<int> frame(int first, List<int> payload) => [
      first,
      0x80 | payload.length,
      ...const [1, 2, 3, 4],
      for (final (i, byte) in payload.indexed) byte ^ const [1, 2, 3, 4][i & 3],
    ];
    final data = [
      ...frame(0x01, utf8.encode('frag')),
      ...frame(0x89, utf8.encode('ping')), // Between the parts of a message.
      ...frame(0x80, utf8.encode('mented')),
      ...frame(0x81, const []),
      ...frame(0x88, const [0x03, 0xe8]),
    ];
    for (var size = 1; size <= data.length; size++) {
      messages.clear();
      closes.clear();
      final reader = FrameReader(
        limit: 100,
        onMessage: (bytes, _, isText) => messages.add(utf8.decode(bytes)),
        onClose: (code, _) => closes.add(code),
      );
      final source = List<int>.unmodifiable(data);
      for (var i = 0; i < source.length; i += size) {
        reader.add(source.sublist(i, i + size > source.length ? source.length : i + size));
      }
      expect(messages, ['fragmented', ''], reason: 'chunks of $size');
      expect(closes, [1000], reason: 'chunks of $size');
    }
  });

  test('goes silent on data it cannot read', () {
    final reader = FrameReader(
      limit: 10,
      isCompressed: true,
      onMessage: (_, _, _) => fail('There is no message'),
      onClose: (_, _) => fail('There is no close frame'),
    );
    reader
      ..add([0xc1, 0x03, 0xff, 0xff, 0xff])
      ..add([0x81, 0x01, 0x61]);
  });
}
