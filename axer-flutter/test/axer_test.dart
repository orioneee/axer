import 'dart:async';
import 'dart:io';
import 'dart:ui';

import 'package:axer_flutter/axer_flutter.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

const _channel = MethodChannel('io.github.orioneee/axer');

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  final calls = <MethodCall>[];

  List<Map<Object?, Object?>> sent(String method) => [
    for (final call in calls)
      if (call.method == method) call.arguments as Map<Object?, Object?>,
  ];

  /// What the native side does to read or change something in Dart.
  Future<Object?> ask(String method, Map<String, Object?> arguments) async {
    final reply = Completer<ByteData?>();
    await binding.defaultBinaryMessenger.handlePlatformMessage(
      _channel.name,
      _channel.codec.encodeMethodCall(MethodCall(method, arguments)),
      reply.complete,
    );
    return _channel.codec.decodeEnvelope((await reply.future)!);
  }

  setUp(() {
    calls.clear();
    binding.defaultBinaryMessenger.setMockMethodCallHandler(_channel, (call) async {
      calls.add(call);
      return null;
    });
  });

  testWidgets('records errors, prints and logs, and keeps the handlers of the app', (tester) async {
    final testHandler = FlutterError.onError;
    final testPrint = debugPrint;
    final testPlatformHandler = PlatformDispatcher.instance.onError;
    final passedOn = <Object>[];
    final printed = <String?>[];
    FlutterError.onError = (details) {
      passedOn.add(details.exception);
      debugPrint('A long description of the error');
    };
    PlatformDispatcher.instance.onError = (error, _) {
      passedOn.add(error);
      return true;
    };
    debugPrint = (message, {wrapWidth}) => printed.add(message);

    Axer.start(const AxerConfig(appName: 'Test'));
    Axer.start(const AxerConfig(appName: 'Test')); // Nothing may be recorded twice after this.
    FlutterError.reportError(
      FlutterErrorDetails(exception: StateError('in build'), context: ErrorDescription('building X')),
    );
    final isHandled = PlatformDispatcher.instance.onError!(ArgumentError('async'), StackTrace.current);
    debugPrint('printed');
    Axer.w('logged', tag: 'auth', error: 'cause');

    FlutterError.onError = testHandler;
    debugPrint = testPrint;
    PlatformDispatcher.instance.onError = testPlatformHandler;

    expect(Axer.isEnabled, isTrue);
    expect(sent('start').first, containsPair('appName', 'Test'));
    expect(sent('error').map((error) => error['name']), ['StateError', 'ArgumentError']);
    expect(sent('error').first['message'], allOf(contains('in build'), contains('building X')));
    expect(passedOn, [isStateError, isArgumentError]);
    expect(isHandled, isTrue);
    expect(sent('log').map((log) => log['message']), ['printed', 'logged\ncause']);
    expect(sent('log').last, allOf(containsPair('tag', 'auth'), containsPair('level', 3)));
    expect(printed, ['A long description of the error', 'printed', '[auth] logged\ncause']);
  });

  testWidgets('answers queries on a connection of the app', (tester) async {
    final changes = StreamController<void>.broadcast();
    Axer.registerDatabaseConnection(
      'app',
      changes: changes.stream,
      execute: (sql, arguments) => sql == 'bad'
          ? throw StateError('no such table')
          : [
              {
                'id': 1,
                'blob': <int>[1, 2],
                'big': BigInt.two,
                'none': null,
                'argument': arguments.single,
              },
            ],
    );
    final reply = await ask('databaseQuery', {
      'name': 'app',
      'sql': 'SELECT',
      'arguments': ['x'],
    });
    expect(reply, {
      'columns': ['id', 'blob', 'big', 'none', 'argument'],
      'rows': [
        [
          1,
          Uint8List.fromList([1, 2]),
          '2',
          null,
          'x',
        ],
      ],
    });
    await expectLater(
      ask('databaseQuery', {'name': 'app', 'sql': 'bad', 'arguments': null}),
      throwsA(isA<PlatformException>().having((error) => error.message, 'message', contains('no such table'))),
    );
    changes.add(null);
    await tester.pump();
    expect(sent('databaseChanged'), hasLength(1));
  });

  testWidgets('sends a store when it changes and writes to it', (tester) async {
    final values = <String, Object>{
      'a': 1,
      'list': ['x'],
    };
    final changes = StreamController<void>.broadcast();
    Axer.registerStore(
      'prefs',
      read: () => values,
      write: (key, value) => values[key] = value,
      remove: values.remove,
      changes: changes.stream,
    );
    await tester.pump();
    expect(sent('registerStore').single, containsPair('isEditable', true));
    expect(sent('storeUpdate').single['entries'], {
      'a': 1,
      'list': ['x'],
    });

    changes.add(null); // Nothing has changed.
    await tester.pump();
    expect(sent('storeUpdate'), hasLength(1));

    await ask('storeSet', {'name': 'prefs', 'key': 'a', 'value': 2});
    await ask('storeRemove', {'name': 'prefs', 'key': 'list'});
    expect(sent('storeUpdate').last['entries'], {'a': 2});
  });

  testWidgets('the button opens Axer and stays on the screen', (tester) async {
    await tester.pumpWidget(
      WidgetsApp(
        color: const Color(0xff000000),
        builder: (context, _) => const AxerFab(child: Text('content')),
      ),
    );
    final button = find.bySemanticsLabel('Open Axer');
    await tester.tap(button);
    await tester.pump();
    expect(calls.map((call) => call.method), contains('open'));
    await tester.drag(button, const Offset(-3000, 3000));
    await tester.pump();
    final rect = tester.getRect(button);
    expect(rect.left, 8);
    expect(rect.bottom, 600 - 8);
    expect(find.text('content'), findsOneWidget);
  });

  test('uses one version everywhere', () {
    final version = RegExp(r'^version: (.+)$', multiLine: true).firstMatch(File('pubspec.yaml').readAsStringSync())![1];
    expect(File('ios/axer_flutter/Package.swift').readAsStringSync(), contains('exact: "$version"'));
  });
}
