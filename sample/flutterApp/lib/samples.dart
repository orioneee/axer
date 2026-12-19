import 'dart:convert';
import 'dart:io';
import 'dart:isolate';
import 'dart:ui';

import 'package:axer_flutter/axer_flutter.dart';
import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:sqflite/sqflite.dart' as sqflite;
import 'package:sqlite3/sqlite3.dart' as sqlite3;

/// One way to make each thing Axer records. The traffic goes to a server inside the app, so the sample works
/// without the Internet.
abstract final class Samples {
  static late final HttpServer _server;
  static late final sqflite.Database _system;
  static late final sqlite3.Database _bundled;
  static final _preferences = SharedPreferencesAsync();

  static Uri _url(String path, [String scheme = 'http']) => Uri.parse('$scheme://127.0.0.1:${_server.port}$path');

  static Future<void> prepare() async {
    _server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    _server.autoCompress = true;
    _server.listen(_serve);

    final directory = await getApplicationSupportDirectory();
    final path = p.join(directory.path, 'sqflite.db');
    _system = await sqflite.openDatabase(
      path,
      version: 1,
      onCreate: (db, _) => db.execute('CREATE TABLE notes (id INTEGER PRIMARY KEY, title TEXT, size REAL)'),
    );
    Axer.registerDatabase(path);

    // package:sqlite3, also under drift, brings its own SQLite: Axer has to ask through this connection.
    _bundled = sqlite3.sqlite3.open(p.join(directory.path, 'bundled.sqlite'));
    _bundled.execute('CREATE TABLE IF NOT EXISTS files (id INTEGER PRIMARY KEY, name TEXT, content BLOB)');
    Axer.registerDatabaseConnection('bundled', execute: _bundled.select, changes: _bundled.updates);

    Axer.registerStore(
      'SharedPreferencesAsync',
      read: _preferences.getAll,
      write: (key, value) => switch (value) {
        bool() => _preferences.setBool(key, value),
        int() => _preferences.setInt(key, value),
        double() => _preferences.setDouble(key, value),
        _ => _preferences.setString(key, '$value'),
      },
      remove: _preferences.remove,
    );
  }

  static Future<void> _serve(HttpRequest request) async {
    final response = request.response;
    switch (request.uri.path) {
      case '/socket':
        final socket = await WebSocketTransformer.upgrade(request);
        socket.listen((message) => socket.add(message));
      case '/image':
        response.headers.contentType = ContentType('image', 'png');
        response.add(base64Decode(_png));
        await response.close();
      default:
        response.headers.contentType = ContentType.json;
        final body = await utf8.decodeStream(request);
        response.write(jsonEncode({'method': request.method, 'path': request.uri.path, 'body': body}));
        await response.close();
    }
  }

  // Network

  static Future<void> get() => http.get(_url('/http?page=1'), headers: {'Authorization': 'Bearer secret'});

  static Future<void> post() => Dio().postUri<Object?>(
    _url('/dio'),
    data: {
      'name': 'Axer',
      'tags': [1, 2],
    },
  );

  static Future<void> image() => http.get(_url('/image'));

  static Future<void> failure() async {
    try {
      await http.get(Uri.parse('http://127.0.0.1:1/unreachable'));
    } on http.ClientException {
      // The point of the sample.
    }
  }

  static Future<void> webSocket() async {
    final socket = await WebSocket.connect('${_url('/socket', 'ws')}');
    final replies = socket.take(3).drain<void>();
    socket
      ..add('Hello')
      ..add('Hello again, hello again')
      ..add(Uint8List.fromList([1, 2, 3]));
    await replies;
    await socket.close(WebSocketStatus.normalClosure, 'Done');
  }

  static Future<void> inIsolate() {
    final token = RootIsolateToken.instance!;
    return _getInIsolate(token, _url('/isolate'));
  }

  static Future<void> _getInIsolate(RootIsolateToken token, Uri url) => Isolate.run(() async {
    Axer.startInIsolate(token);
    await http.get(url);
  });

  // Errors and logs

  static void handledError() {
    try {
      throw const FormatException('A handled error');
    } catch (error, stackTrace) {
      Axer.recordError(error, stackTrace);
    }
  }

  static void uncaughtError() => Future<void>.error(StateError('An uncaught error'), StackTrace.current);

  static void logs() {
    Axer.d('Opened the screen', tag: 'ui');
    Axer.w('Slow answer', tag: 'network', error: 'took 3 s');
    debugPrint('Printed with debugPrint');
  }

  // Storage

  static Future<void> insertIntoSqflite() => _system.insert('notes', {'title': 'Note', 'size': 1.5});

  static Future<void> insertIntoSqlite3() async =>
      _bundled.execute('INSERT INTO files (name, content) VALUES (?, ?)', ['file', Uint8List(16)]);

  static Future<void> preferences() async {
    final legacy = await SharedPreferences.getInstance();
    await legacy.setInt('launches', (legacy.getInt('launches') ?? 0) + 1);
    await _preferences.setString('theme', 'dark');
    await _preferences.setInt('opened', DateTime.now().millisecondsSinceEpoch);
    await _preferences.setBool('onboarded', true);
  }

  static const _png =
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
}
