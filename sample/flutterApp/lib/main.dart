import 'package:axer_flutter/axer_flutter.dart';
import 'package:material_ui/material_ui.dart';

import 'samples.dart';

/// Other ports, for when another Axer has these: an iOS simulator shares them with the Mac.
/// `flutter run --dart-define=AXER_PORT=53314 --dart-define=AXER_MCP_PORT=53315`
const port = int.fromEnvironment('AXER_PORT', defaultValue: 53214);
const mcpPort = int.fromEnvironment('AXER_MCP_PORT', defaultValue: 53215);

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  Axer.start(const AxerConfig(redactedHeaders: {'Authorization'}));
  Axer.startServer(port: port);
  Axer.startMcpServer(port: mcpPort);
  await Samples.prepare();
  runApp(const SampleApp());
}

class SampleApp extends StatelessWidget {
  const SampleApp({super.key});

  static const _actions = {
    'GET with http': Samples.get,
    'POST with dio': Samples.post,
    'Image': Samples.image,
    'Failure': Samples.failure,
    'WebSocket': Samples.webSocket,
    'GET in an isolate': Samples.inIsolate,
    'Handled error': Samples.handledError,
    'Uncaught error': Samples.uncaughtError,
    'Logs': Samples.logs,
    'Insert with sqflite': Samples.insertIntoSqflite,
    'Insert with sqlite3': Samples.insertIntoSqlite3,
    'Preferences': Samples.preferences,
  };

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Axer Flutter sample',
    builder: (context, child) => AxerFab(child: child!),
    home: Scaffold(
      appBar: AppBar(title: const Text('Axer Flutter sample')),
      body: ListView(
        children: [
          const ListTile(title: Text('Open Axer'), onTap: Axer.open),
          for (final MapEntry(:key, :value) in _actions.entries) ListTile(title: Text(key), onTap: () => value()),
        ],
      ),
    ),
  );
}
