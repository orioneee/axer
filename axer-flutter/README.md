# Axer for Flutter

An on-device inspector for Flutter apps on Android and iOS: HTTP requests, WebSockets, errors, logs, databases and
key-value storage. The same data is available from your computer, in the
[remote debugger or a browser](https://github.com/orioneee/Axer#-remote-debugger-support), and to AI agents over
[MCP](https://github.com/orioneee/Axer#-mcp-server-for-ai-agents).

Axer works in debug builds. In profile and release builds every call does nothing.

## Set up

```yaml
dependencies:
  axer_flutter: ^2.0.0-beta10
```

| | Needs |
|---|---|
| Flutter | 3.44 or later |
| Android | `compileSdk 37.2`, Kotlin 2.4 or later, Android Gradle Plugin 9.1 or later, JDK 21 for the build |
| iOS | iOS 15 or later, Swift Package Manager (Flutter's default); simulators need an Apple silicon Mac |

`flutter build ios --simulator` also builds for Intel and fails to link. Use `flutter run -d <simulator>`, which builds
for that simulator only.

Flutter's default `compileSdk` is lower, so set it in `android/app/build.gradle.kts`:

```kotlin
android {
    compileSdk { version = release(37) { minorApiLevel = 2 } }
}
```

## Start it

```dart
import 'package:axer_flutter/axer_flutter.dart';

void main() {
  Axer.start();
  runApp(
    MaterialApp(
      builder: (context, child) => AxerFab(child: child!), // a button that opens Axer
      home: const HomePage(),
    ),
  );
}
```

Call `Axer.start()` before the app creates HTTP clients, and after code that sets `FlutterError.onError` or
`HttpOverrides.global`, such as Crashlytics: Axer calls what was there before it. Without the button, open Axer with
`Axer.open()`.

## What is recorded

| | Without any setup | With one more line |
|---|---|---|
| **Requests** | Everything on `dart:io`: `package:http`, `dio`, `Image.network`, `WebSocket`. On iOS also `URLSession`: `cupertino_http` and native SDKs | `AxerHttpClient(client)` for `cronet_http` and `ok_http` |
| **Errors** | Uncaught errors, Flutter framework errors, crashes of native code | `Axer.recordError(error, stackTrace)` for handled errors |
| **Logs** | `debugPrint` | `Axer.d('Logged in', tag: 'auth')`, also `v`, `i`, `w`, `e` |
| **Databases** | | `Axer.registerDatabase(path)` for `sqflite`, `Axer.registerDatabaseConnection` for the others |
| **Storage** | `SharedPreferences` | `Axer.registerStore` for `SharedPreferencesAsync` or any other store |

Not recorded: web views, and traffic on raw sockets such as gRPC. `print` is not recorded either: use `debugPrint`.

### Mock rules

Rules made in Axer (a response of your own, an edited one, an error, a delay) apply to the same requests, also to those
that `shouldRecord` leaves out. WebSockets are left alone, except that a rule with an error also stops their handshake.

### Databases

`sqflite` uses the SQLite of the system, and so does Axer:

```dart
final db = await openDatabase(path);
Axer.registerDatabase(path);
```

`sqlite3`, `drift` and SQLCipher bring an SQLite of their own. Two copies in one process can corrupt a file, so Axer
doesn't open such a database: it asks through your connection.

```dart
// sqlite3
Axer.registerDatabaseConnection('app', execute: db.select, changes: db.updates);

// drift
Axer.registerDatabaseConnection(
  'app',
  execute: (sql, arguments) async {
    final variables = [for (final argument in arguments) Variable(argument)];
    final rows = await db.customSelect(sql, variables: variables).get();
    return [for (final row in rows) row.data];
  },
  changes: db.tableUpdates(),
);
```

### Key-value stores

```dart
final preferences = SharedPreferencesAsync();
Axer.registerStore(
  'Preferences',
  read: preferences.getAll,
  write: (key, value) => switch (value) {
    bool() => preferences.setBool(key, value),
    int() => preferences.setInt(key, value),
    double() => preferences.setDouble(key, value),
    _ => preferences.setString(key, '$value'),
  },
  remove: preferences.remove,
);
```

### Background isolates

An isolate has HTTP settings of its own. Start Axer there too:

```dart
final token = RootIsolateToken.instance!;
await Isolate.run(() async {
  Axer.startInIsolate(token);
  await sync();
});
```

## Configure it

```dart
Axer.start(
  AxerConfig(
    redactedHeaders: {'Authorization', 'Cookie'}, // stored as ••••
    shouldRecord: (method, url) => url.host != 'analytics.example.com',
    maxBodySize: 1000000, // larger bodies are not stored, 250 KB by default
    secureStorage: true, // show the Keychain and the Keystore in the Storage tab
    accessToken: 'my-secret', // asked from the debugger, browsers and AI agents
  ),
);
```

## Debug from your computer

```dart
Axer.startServer(); // remote debugger and browser, port 53214
Axer.startMcpServer(); // AI agents, port 53215
```

Open `http://<device ip>:53214/` in a browser; `Axer.localAddress()` returns the address.

- An iOS simulator is at `localhost` and shares the ports of the Mac. If something there has taken these, pass
  another `port`.
- For an Android emulator or a device on a cable, forward the ports first: `adb forward tcp:53214 tcp:53214`.

Anyone on the network can connect unless you set `accessToken`, in `AxerConfig` or in Axer's server dialog. Pass
`readOnly: true` to forbid changes. More about the token is in the
[main README](https://github.com/orioneee/Axer#-access-token).

## Permissions

Axer asks for the missing ones when it opens. There is nothing to add to the manifest or `Info.plist`.

| | Asked on | Without it |
|---|---|---|
| Notifications | Android 13+ with `targetSdk` 33+, iOS | No Axer notifications. Not asked with `notifications: false` |
| Local network | Android 17+ with `targetSdk` 37+ | The remote debugger, browser and MCP clients can't connect over Wi-Fi; `adb forward` still works |

On Android only debug builds declare them.

## Release builds

On Android, profile and release builds contain nothing of Axer. On iOS every call does nothing, but the framework
itself still ships in the app. To leave it out, build with `AXER_NO_OP=1`:

```bash
AXER_NO_OP=1 flutter build ipa
```
