import 'dart:convert';
import 'dart:io';

import 'package:axer_flutter_sample/main.dart' as app;
import 'package:axer_flutter_sample/samples.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

/// Runs the samples on a device and reads the result back from Axer's own MCP server:
///
///     flutter test integration_test
void main() {
  // Created before Axer starts, so what the test asks is not recorded.
  final client = HttpClient();
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  Future<String> ask(String tool, [Map<String, Object?> arguments = const {}]) async {
    final request = await client.postUrl(Uri.parse('http://127.0.0.1:${app.mcpPort}/mcp'));
    request.headers.contentType = ContentType.json;
    request.write(
      jsonEncode({
        'jsonrpc': '2.0',
        'id': 1,
        'method': 'tools/call',
        'params': {'name': tool, 'arguments': arguments},
      }),
    );
    final reply = jsonDecode(await utf8.decodeStream(await request.close())) as Map<String, Object?>;
    final result = reply['result'] as Map<String, Object?>?;
    if (result == null) return '$reply';
    return (result['content']! as List<Object?>).map((part) => (part! as Map<String, Object?>)['text']).join('\n');
  }

  /// Axer writes what it records in the background, so the answer may come a little later.
  Future<String> expectSoon(String tool, Object? matcher, [Map<String, Object?> arguments = const {}]) async {
    Object? answer;
    for (var i = 0; i < 100; i++) {
      try {
        final text = await ask(tool, arguments);
        answer = text;
        if (wrapMatcher(matcher).matches(text, {})) return text;
      } on SocketException catch (error) {
        answer = error; // The server is still starting.
      }
      await Future<void>.delayed(const Duration(milliseconds: 200));
    }
    expect(answer, matcher, reason: '$tool $arguments');
    return '$answer';
  }

  Future<int> requestId(String query) async {
    final rows = await expectSoon('list_requests', contains(query), {'query': query});
    final id = RegExp(r'#?(\d+)').firstMatch(rows.split('\n').firstWhere((row) => row.contains(query)));
    return int.parse(id![1]!);
  }

  setUpAll(() async {
    await app.main();
    await expectSoon('get_app_info', isNotEmpty);
  });

  testWidgets('requests', (_) async {
    await Samples.get();
    await Samples.post();
    await Samples.image();
    await Samples.failure();
    await Samples.inIsolate();
    await expectSoon('get_request', allOf(contains('200'), contains('••••'), isNot(contains('Bearer secret'))), {
      'id': await requestId('/http?page=1'),
      'show_secrets': true,
    });
    await expectSoon('get_request', contains(r'\"tags\":[1,2]'), {'id': await requestId('/dio')});
    await expectSoon('list_requests', contains('/unreachable'), {'status': 'failed'});
    await requestId('/image');
    await requestId('/isolate');
  });

  testWidgets('WebSockets', (_) async {
    await Samples.webSocket();
    await expectSoon(
      'get_websocket_messages',
      allOf(contains('6 of 6'), contains('Hello again, hello again'), contains('base64:AQID')),
      {'id': await requestId('/socket')},
    );
    await expectSoon('list_requests', contains('WS closed 1000'), {'kind': 'websocket'});
  });

  testWidgets('errors', (_) async {
    Samples.handledError();
    await expectSoon('list_exceptions', allOf(contains('FormatException'), contains('A handled error')));
  });

  testWidgets('logs', (_) async {
    Samples.logs();
    await expectSoon(
      'get_logs',
      allOf(contains('Opened the screen'), contains('took 3 s'), contains('Printed with debugPrint')),
    );
  });

  for (final (database, table, column, insert) in [
    ('sqflite', 'notes', 'title', Samples.insertIntoSqflite),
    ('bundled', 'files', 'name', Samples.insertIntoSqlite3),
  ]) {
    testWidgets('database $database', (_) async {
      await insert();
      await expectSoon('list_databases', contains(database));
      await expectSoon('read_table', contains(column), {'database': database, 'table': table});
      await ask('query_sql', {'database': database, 'sql': "UPDATE $table SET $column = 'Edited in Axer'"});
      await expectSoon('query_sql', contains('Edited in Axer'), {
        'database': database,
        'sql': 'SELECT $column FROM $table LIMIT 1',
      });
      expect(await ask('query_sql', {'database': database, 'sql': 'SELECT * FROM missing'}), contains('missing'));
    });
  }

  testWidgets('stores', (_) async {
    await Samples.preferences();
    // The first write has just created the file. Axer follows it from the next time somebody asks for the stores.
    await expectSoon('list_storages', contains('SharedPreferences'));
    await Samples.preferences();
    await expectSoon('get_storage', allOf(contains('theme'), contains('dark'), contains('onboarded')), {
      'store': 'SharedPreferencesAsync',
    });
    await expectSoon('get_storage_history', contains('launches'), {'key': 'launches'});
  });
}
