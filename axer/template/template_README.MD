<div align="center">

<img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logo.svg" width="120" alt="Axer logo">

# Axer

**Debugger for Kotlin Multiplatform, Android, iOS, JVM and Flutter apps:<br>on the device, on your computer, over MCP**

HTTP & WebSockets · Mocks · Crashes · Logs · Databases · Key-value storage

![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin_Multiplatform-7F52FF?logo=kotlin&logoColor=white) ![Android](https://img.shields.io/badge/Android-34A853?logo=android&logoColor=white) ![iOS](https://img.shields.io/badge/iOS-000000?logo=apple&logoColor=white) ![JVM](https://img.shields.io/badge/JVM-ED8B00?logo=openjdk&logoColor=white) ![Swift](https://img.shields.io/badge/Swift-F05138?logo=swift&logoColor=white) ![Flutter](https://img.shields.io/badge/Flutter-02569B?logo=flutter&logoColor=white)

[![Maven Central](https://img.shields.io/maven-central/v/io.github.orioneee/axer?label=Maven%20Central&logo=kotlin&logoColor=white&color=7F52FF)](https://central.sonatype.com/artifact/io.github.orioneee/axer) [![Swift Package](https://img.shields.io/github/v/release/orioneee/axer?include_prereleases&sort=semver&label=Swift%20Package&logo=swift&logoColor=white&color=F05138)](#-native-ios-swift) [![pub.dev](https://img.shields.io/pub/v/axer_flutter?include_prereleases&label=pub.dev&logo=flutter&logoColor=white&color=02569B)](https://pub.dev/packages/axer_flutter) [![Build](https://github.com/orioneee/axer/actions/workflows/gradle-test.yml/badge.svg)](https://github.com/orioneee/axer/actions/workflows/gradle-test.yml) [![License](https://img.shields.io/github/license/orioneee/axer)](https://github.com/orioneee/Axer/blob/main/LICENSE)

[**Quick start**](#-quick-start) · [**Features**](#-features) · [**Remote debugger**](#-remote-debugger-support) · [**MCP**](#-mcp-server-for-ai-agents) · [**API docs**](https://orioneee.github.io/axer/-axer/io.github.orioneee/index.html) · [**Releases**](https://github.com/orioneee/Axer/releases)

<br>

<img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/request.png" width="92%" alt="Requests in the remote debugger">

</div>

<br>

<table>
  <tr>
    <td align="center" width="25%"><b>Requests</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/requests_mobile.jpg" alt="Request list"></td>
    <td align="center" width="25%"><b>WebSockets</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/websocket_mobile.jpg" alt="WebSocket messages"></td>
    <td align="center" width="25%"><b>Crashes</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/exception_details_mobile.jpg" alt="Stack trace of a crash"></td>
    <td align="center" width="25%"><b>Logs</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_mobile.jpg" alt="Logs"></td>
  </tr>
  <tr>
    <td align="center"><b>Databases</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_mobile.jpg" alt="Database table"></td>
    <td align="center"><b>Storage</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_mobile.jpg" alt="Key-value stores"></td>
    <td align="center"><b>Mocks</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mocks_mobile.jpg" alt="Mocked and delayed requests"></td>
    <td align="center"><b>Server &amp; MCP</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/server_info_mobile.jpg" alt="Remote debugging screen"></td>
  </tr>
</table>

## 🧩 Platforms

| | Kotlin Multiplatform<br><sub>Android · iOS · JVM</sub> | Swift (beta)<br><sub>iOS</sub> | Flutter (beta)<br><sub>Android · iOS</sub> |
|---|---|---|---|
| **HTTP** | Ktor; OkHttp on Android and JVM | `URLSession`, Alamofire | `http`, `dio`, anything on `dart:io` |
| **WebSockets** | Ktor; OkHttp on Android and JVM | `URLSessionWebSocketTask` | `WebSocket` |
| **Mock rules** | ✅ | ✅ | ✅ |
| **Crashes & errors** | ✅ | ✅ | ✅ Dart and native |
| **Logs** | `Axer`, Napier | `Axer`, `os.Logger` | `Axer`, `debugPrint` |
| **Databases** | Room, SQLDelight, SQLite files | Core Data, SwiftData, GRDB, SQLite files | `sqflite`, `sqlite3`, `drift` |
| **Storage** | SharedPreferences, UserDefaults, DataStore, Keystore, Keychain | UserDefaults, Keychain | SharedPreferences, Keystore, Keychain |
| **Your own stores** | ✅ | — | ✅ |

## 🚀 Quick start

[Kotlin Multiplatform and Android](#kotlin-multiplatform) · [Swift](#-native-ios-swift) · [Flutter](#-flutter)

### Kotlin Multiplatform

```kotlin
kotlin {
  sourceSets {
    commonMain.dependencies {
      implementation("io.github.orioneee:axer:{{AXER_VERSION}}") // axer-no-op for release
    }
  }
}

// Android without KMP
debugImplementation("io.github.orioneee:axer:{{AXER_VERSION}}")
releaseImplementation("io.github.orioneee:axer-no-op:{{AXER_VERSION}}")
```

```kotlin
// commonMain
val client = HttpClient { install(Axer.ktorPlugin) }
roomBuilder.setDriver(AxerBundledSQLiteDriver.getInstance())

// androidMain, iosMain, jvmMain
Axer.installErrorHandler()

// androidMain, jvmMain
val client = OkHttpClient.Builder()
  .addInterceptor(AxerOkhttpInterceptor.Builder().build())
  .build()
```

| Open Axer | |
|---|---|
| `ContentWithAxerFab { App() }` | Floating button, Android and iOS |
| `Axer.openAxerUI()` | From code |
| `AxerUIEntryPoint().Screen()` | In your own screen |
| `AxerTrayWindow()`, `AxerWindows()` | JVM tray or window |
| Notification | Android, iOS |

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/fab_mobile.jpg" width="25%" alt="Floating button in the sample app"></div>

Sample: [`sample/sample-lib`](https://github.com/orioneee/Axer/tree/main/sample/sample-lib)

### 🍏 Native iOS (Swift)

**Beta.** iOS 15 or later; simulators need an Apple silicon Mac.

**File → Add Package Dependencies** → `https://github.com/orioneee/Axer`, **Exact Version** `{{AXER_VERSION}}`, product
`Axer`.

```swift
import Axer
import SwiftUI

@main
struct MyApp: App {
    init() {
        Axer.start() // before the first URLSession
    }

    var body: some Scene {
        WindowGroup {
            ContentWithAxerFab { ContentView() }
        }
    }
}
```

Or `Axer.open()`, `AxerView()`, `Axer.makeViewController()`.

<details>
<summary><b>What is recorded</b></summary>
<br>

| | Without any setup | With one more line |
|---|---|---|
| **Requests** | `URLSession`, including Alamofire; `URLSessionWebSocketTask` | |
| **Exceptions** | Crashes: `fatalError`, bad memory access, uncaught `NSException`. Shown on the next launch | `Axer.record(error)` for handled errors |
| **Logs** | | `Axer.d("Logged in", tag: "auth")`, also `v`, `i`, `w`, `e`; `os.Logger` output with `osLogSubsystems` |
| **Database** | | `Axer.registerDatabase(at: url)` for Core Data, SwiftData, GRDB or any SQLite file |
| **Storage** | Standard `UserDefaults` and suites written by the app | `Axer.registerUserDefaults(suiteName:)` for an app group; Keychain with `secureStorage` |

Core Data, once the store is loaded:

```swift
container.loadPersistentStores { description, _ in
    if let url = description.url { Axer.registerDatabase(at: url) }
}
```

Not recorded: background sessions, sessions created before `Axer.start()`, bodies of uploads of unknown length, and
traffic outside `URLSession` (`WKWebView`, Network.framework, gRPC).

Crashes are not caught with Xcode's debugger attached.

</details>

<details>
<summary><b>Configuration</b></summary>
<br>

```swift
Axer.start(.init {
    $0.redactedHeaders = ["Authorization", "Cookie"]         // stored as ••••
    $0.accessToken = "my-secret"                             // asked from the debugger, browsers and AI agents
    $0.shouldRecord = { $0.url?.host != "analytics.example.com" }
    $0.maxBodySize = 1_000_000                               // larger bodies are not stored, 5 MB by default
    $0.osLogSubsystems = [Bundle.main.bundleIdentifier!]     // copy os.Logger output to the Logs tab
    $0.secureStorage = true                                  // show the Keychain in the Storage tab
    $0.crashes = false                                       // if another crash reporter must be the only one
})
```

Only the sessions you choose, without WebSockets:

```swift
Axer.start(.init { $0.networkCapture = .manual })

let configuration = URLSessionConfiguration.default
Axer.capture(configuration) // before the session is created
let session = URLSession(configuration: configuration)
```

</details>

If the app already has a Kotlin Multiplatform framework, add Axer to it [with Gradle](#kotlin-multiplatform) instead.

Sample: [`sample/swiftApp`](https://github.com/orioneee/Axer/tree/main/sample/swiftApp)

### <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/flutter/flutter-original.svg" alt="" height="20"> Flutter

**Beta.**

```yaml
dependencies:
  axer_flutter: ^{{AXER_VERSION}}
```

```dart
void main() {
  Axer.start();
  runApp(MaterialApp(
    builder: (context, child) => AxerFab(child: child!),
    home: const HomePage(),
  ));
}
```

Requirements, databases, stores, isolates and configuration:
[plugin's README](https://github.com/orioneee/Axer/tree/main/axer-flutter).

Sample: [`sample/flutterApp`](https://github.com/orioneee/Axer/tree/main/sample/flutterApp)

## ✨ Features

### HTTP

Headers, formatted JSON, images, decoded JWTs, timing, search, filters and HAR export.

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/jwt_mobile.jpg" width="25%" alt="Decoded JWT"></div>

<details>
<summary><b>Redact, highlight and limit what is stored</b></summary>
<br>

Ktor:

```kotlin
install(Axer.ktorPlugin) {
  requestReducer = { request ->
    request.copy(headers = request.headers.mapValues { (key, value) ->
      if (key.equals("Authorization", ignoreCase = true)) "Bearer ***" else value
    })
  }
  responseReducer = { response -> response.copy(headers = response.headers - "Set-Cookie") }

  // Highlighted in the request's details
  requestImportantSelector = { request -> listOf("Authorization: ${request.headers["Authorization"] ?: "Not set"}") }
  responseImportantSelector = { response -> listOf("status: ${response.status}") }

  retentionPeriodInSeconds = 60 * 60
  retentionSizeInBytes = 10 * 1024 * 1024
}
```

OkHttp:

```kotlin
AxerOkhttpInterceptor.Builder()
  .setRequestReducer { request ->
    request.copy(headers = request.headers.mapValues { (key, value) ->
      if (key.equals("Authorization", ignoreCase = true)) "Bearer ***" else value
    })
  }
  .setResponseReducer { response -> response.copy(headers = response.headers - "Set-Cookie") }
  .setRequestImportantSelector { request -> listOf("Authorization: ${request.headers["Authorization"] ?: "Not set"}") }
  .setResponseImportantSelector { response -> listOf("status: ${response.status}") }
  .setRetentionTime(60 * 60)
  .setRetentionSize(10 * 1024 * 1024)
  .build()
```

</details>

### Mapbox

Requests of the Mapbox Maps SDK v11, on Android and iOS: styles, tiles, fonts. They are hidden by default: turn on `Maps` above the request list. Vector tiles and fonts are shown as JSON. View only: mock rules don't apply to these requests.

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mapbox.png" width="85%" alt="Mapbox requests and a vector tile"></div>

```kotlin
debugImplementation("io.github.orioneee:axer-mapbox:{{AXER_VERSION}}")
releaseImplementation("io.github.orioneee:axer-mapbox-no-op:{{AXER_VERSION}}")
```

**Android**, before the first map is created:

```kotlin
AxerMapbox.install()

// with your own interceptor, or another body limit (5 MB by default)
AxerMapbox.install(interceptor = myInterceptor, maxBodySize = 1_000_000)
```

<details>
<summary><b>iOS</b></summary>
<br>

Export the module from your framework:

```kotlin
iosMain.dependencies {
  api("io.github.orioneee:axer-mapbox:{{AXER_VERSION}}")
}

binaries.framework {
  export("io.github.orioneee:axer-mapbox:{{AXER_VERSION}}")
}
```

Add this file to the app, with the name of your framework instead of `ComposeApp`:

```swift
import ComposeApp
import MapboxCommon

final class AxerMapboxInterceptor: HttpServiceInterceptorInterface {
    private let recorder: AxerMapboxRecorder

    init(maxBodySize: Int64 = 5_000_000) {
        recorder = AxerMapboxRecorder(maxBodySize: maxBodySize)
    }

    static func install() {
        HttpServiceFactory.setHttpServiceInterceptorForInterceptor(AxerMapboxInterceptor())
    }

    func onRequest(for request: HttpRequest, continuation: @escaping HttpServiceInterceptorRequestContinuation) {
        recorder.onRequest(method: name(request.method), url: request.url, headers: request.headers, body: request.body)
        continuation(HttpRequestOrResponse.fromHttpRequest(request))
    }

    func onResponse(for response: HttpResponse, continuation: @escaping HttpServiceInterceptorResponseContinuation) {
        let method = name(response.request.method)
        let url = response.request.url
        switch response.result {
        case .success(let data):
            recorder.onResponse(method: method, url: url, status: data.code, headers: data.headers, body: data.data)
        case .failure(let error):
            recorder.onError(method: method, url: url, name: name(error.type), message: error.message)
        }
        continuation(response)
    }

    private func name(_ method: HttpMethod) -> String {
        switch method {
        case .head: return "HEAD"
        case .post: return "POST"
        default: return "GET"
        }
    }

    private func name(_ error: HttpRequestErrorType) -> String {
        switch error {
        case .connectionError: return "CONNECTION_ERROR"
        case .sslError: return "SSL_ERROR"
        case .requestCancelled: return "REQUEST_CANCELLED"
        case .requestTimedOut: return "REQUEST_TIMED_OUT"
        case .rangeError: return "RANGE_ERROR"
        default: return "OTHER_ERROR"
        }
    }
}
```

Call it before the first map is created:

```swift
AxerMapboxInterceptor.install()
```

</details>

### WebSockets

Status, lifetime and every frame as a chat timeline: the last 2000 messages or 10 MB per connection.

```kotlin
// Ktor: next to Axer.ktorPlugin
install(WebSockets)

// OkHttp
Axer.okHttpWebSocketFactory(client).newWebSocket(request, listener)
```

### Mock rules

From the UI, the remote debugger or MCP. Matched by method, URL (`api.example.com/users/*?page=1`) and request body text.

| Effect | What it sets |
|---|---|
| **Fixed response** | Status, headers, body |
| **Edit response** | Status, headers, JSON by path (`items[*].price`), regex |
| **Redirect** | Another host or path: `api.example.com/v1/*` → `https://staging.example.com/v2/*` |
| **Error** | Timeout, no internet |
| **Delay** | Fixed or random, per rule or global |

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mocks.png" width="85%" alt="Mock rules and the global delay"></div>

<br>

<table>
  <tr>
    <td align="center" width="25%"><b>Fixed response</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mock_fixed_mobile.jpg" alt="Rule with a fixed response"></td>
    <td align="center" width="25%"><b>Edit response</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mock_edit_mobile.jpg" alt="Rule that edits a response, with a preview"></td>
    <td align="center" width="25%"><b>Redirect</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mock_redirect_mobile.jpg" alt="Rule that redirects to another host"></td>
    <td align="center" width="25%"><b>Edited request</b><br><br><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/mock_details_mobile.jpg" alt="Details of a request changed by a rule"></td>
  </tr>
</table>

### Crashes and exceptions

```kotlin
Axer.installErrorHandler()                  // uncaught exceptions
Axer.recordException(Exception("Handled"))
Axer.recordAsFatal(Exception("Fatal"))
```

<details>
<summary><b>Your own uncaught exception handler on Android and JVM</b></summary>
<br>

```kotlin
class MyUncaughtExceptionHandler : AxerUncaughtExceptionHandler() {
  override fun uncaughtException(p0: Thread, p1: Throwable) {
    // ...
    super.uncaughtException(p0, p1) // records the crash in Axer
  }
}

Thread.setDefaultUncaughtExceptionHandler(MyUncaughtExceptionHandler())
```

</details>

### Logs

```kotlin
Axer.d("Auth", "Logged in")              // also v, i, w, e, wtf
Axer.e("Auth", "Login failed", exception)
Axer.d("Auth", "Only in the console", record = false)

Napier.base(AxerLogSaver())              // if you use Napier
```

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_ui.png" width="85%" alt="Logs"></div>

### Databases

Live tables, editing, SQL with suggestions, CSV export and a query log grouped by transaction.

```kotlin
// Room
builder.setDriver(AxerBundledSQLiteDriver.getInstance())
builder.setDriver(AndroidSQLiteDriver().withAxer())    // any SQLiteDriver
builder.withAxer()                                     // Room without a driver, Android

// SQLDelight, with the axer-sqldelight artifact
val driver = AndroidSqliteDriver(Database.Schema, context, "app.db").withAxer()

// Android and iOS: a file opened with the system's SQLite
Axer.registerDatabase(path)
```

```kotlin
debugImplementation("io.github.orioneee:axer-sqldelight:{{AXER_VERSION}}")
releaseImplementation("io.github.orioneee:axer-sqldelight-no-op:{{AXER_VERSION}}")
```

<table>
  <tr>
    <td width="50%"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_view.png" alt="Table"></td>
    <td width="50%"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_query.png" alt="SQL query"></td>
  </tr>
</table>

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_log.png" width="85%" alt="Query log grouped by transaction"></div>

### Key-value storage

Values with editing, and a diff of every change since launch.

<table>
  <tr>
    <td width="50%"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage.png" alt="Stores"></td>
    <td width="50%"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_history.png" alt="Change history"></td>
  </tr>
</table>

| | Found without any setup | With `enableSecureStorageMonitor = true` |
|---|---|---|
| **Android** | Every SharedPreferences file | Keystore: key properties, no values |
| **iOS** | Standard `UserDefaults` and suites written by the app | Keychain passwords |

<details>
<summary><b>DataStore, EncryptedSharedPreferences and other stores</b></summary>
<br>

```kotlin
// Preferences DataStore, with the axer-datastore artifact
Axer.registerDataStore("settings", context.dataStore)

// EncryptedSharedPreferences
Axer.registerSharedPreferences("secure_prefs", encryptedPrefs)

// java.util.prefs on desktop
Axer.registerPreferences("Settings", Preferences.userRoot().node("com/example/app"))

// UserDefaults app group
Axer.registerUserDefaults("group.com.example.shared")

// MMKV, an in-memory cache, your own wrapper
Axer.registerKeyValueStore(object : AxerKeyValueStore {
  override val name = "Session cache"
  override val entries: Flow<Map<String, Any?>> = cache.state
  override suspend fun set(key: String, value: Any) = cache.put(key, value)
  override suspend fun remove(key: String) = cache.remove(key)
})
```

```kotlin
debugImplementation("io.github.orioneee:axer-datastore:{{AXER_VERSION}}")
releaseImplementation("io.github.orioneee:axer-datastore-no-op:{{AXER_VERSION}}")
```

</details>

## 💻 Remote debugger support

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/device_list.png" width="60%" alt="Devices on the network and over ADB"></div>

From the server icon in Axer's UI or from code:

| | Debugger and browser, port `53214` | AI agents, port `53215` |
|---|---|---|
| **Kotlin** | `Axer.runServerIfNotRunning(scope)` | `Axer.runMcpServerIfNotRunning(scope)` |
| **Swift** | `Axer.startServer()` | `Axer.startMCPServer()` |
| **Flutter** | `Axer.startServer()` | `Axer.startMcpServer()` |

Options: `port`, `readOnly`. On iOS the servers run only in the foreground.

**macOS, Windows, Linux, Android:** [Releases](https://github.com/orioneee/Axer/releases)
([unsigned app on macOS](https://wiki.hacks.guide/wiki/Open_unsigned_applications_on_macOS_Sequoia))

**Browser:**

| App runs on | Address |
|---|---|
| Phone or tablet | `http://<device ip>:53214/` |
| iOS simulator, desktop | `http://localhost:53214/` |
| Android emulator or USB | `http://localhost:53214/` after `adb forward tcp:53214 tcp:53214` |

### 🔒 Access token

<div align="center"><img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/access_token.png" width="60%" alt="The debugger asks for the token"></div>

For both servers:

```kotlin
Axer.configure {
  accessToken = "my-secret" // letters, digits and -._~+/= ; null: no token
}
```

Or in the server dialog. Agents and scripts send it as `Authorization: Bearer <token>`. Device model, OS and app name are
visible without it.

## 🤖 MCP server for AI agents

[MCP](https://modelcontextprotocol.io) over Streamable HTTP.

```bash
claude mcp add --transport http axer http://<device ip>:53215/mcp

# with an access token
claude mcp add --transport http axer http://<device ip>:53215/mcp --header "Authorization: Bearer <token>"

# Android emulator or USB
adb forward tcp:53215 tcp:53215
claude mcp add --transport http axer http://localhost:53215/mcp
```

| | Read | Change |
|---|---|---|
| **Requests** | List, details, WebSocket messages, HAR, wait for a new one | Clear |
| **Mocks** | List rules | Add, change, delete, switch on and off, delay |
| **Exceptions, logs** | List, details | Clear |
| **Databases** | Tables, schema, rows, recent SQL, `SELECT` | Any SQL, clear a table |
| **Storage** | Values, change history, wait for a change | Set, delete |

## 🔧 Configuration

Defaults:

```kotlin
Axer.configure {
  enableRequestMonitor = true
  enableExceptionMonitor = true
  enableLogMonitor = true
  enableDatabaseMonitor = true
  enableStorageMonitor = true
  enableSecureStorageMonitor = false // Keychain, Android Keystore
  isSendNotification = true
  appName = null                     // name in the debugger and MCP
}
```

### Permissions

| | Android | iOS |
|---|---|---|
| **Notifications** | `POST_NOTIFICATIONS`, 13+ with target SDK 33+ | Flutter only, otherwise `UNUserNotificationCenter` in your app |
| **Debugger and MCP over Wi-Fi** | `ACCESS_LOCAL_NETWORK`, 17+ with target SDK 37+ | Not needed |

Requested when Axer opens; with `AxerUIEntryPoint().Screen()` by your app.

### Release builds

| | How to turn Axer off |
|---|---|
| **Kotlin** | `axer-no-op` |
| **Swift** | Empty calls; without the framework: the `AxerNoOp` product |
| **Flutter** | Empty calls; on iOS without the framework: `AXER_NO_OP=1 flutter build ipa` |

<details>
<summary><b>Dependency versions</b></summary>
<br>

| Dependency            | Version                             |
|-----------------------|-------------------------------------|
| Kotlin                | {{KOTLIN_VERSION}}                  |
| Compose               | {{COMPOSE_VERSION}}                 |
| Ktor                  | {{KTOR_VERSION}}                    |
| Koin                  | {{KOIN_VERSION}}                    |
| Room                  | {{ROOM_VERSION}}                    |
| OkHttp                | {{OKHTTP_VERSION}}                  |
| Napier                | {{NAPIER_VERSION}}                  |
| kotlinx-coroutines    | {{KOTLINX_COROUTINES_VERSION}}      |
| kotlinx-serialization | {{KOTLINX_SERIALIZATION_VERSION}}   |
| kotlinx-datetime      | {{KOTLINX_DATETIME_VERSION}}        |
| Accompanist           | {{ACCOMPANIST_PERMISSIONS_VERSION}} |
| Coil Compose          | {{COIL_COMPOSE_VERSION}}            |
| Navigation Compose    | {{NAVIGATION_COMPOSE_VERSION}}      |
| minSdk                | {{MIN_SDK}}                         |

</details>

---

<div align="center">

[Contributing](https://github.com/orioneee/Axer/blob/main/CONTRIBUTING.md) ·
[Report a bug](https://github.com/orioneee/Axer/issues) ·
[Apache License 2.0](https://github.com/orioneee/Axer/blob/main/LICENSE)

Inspired by [Chucker](https://github.com/ChuckerTeam/chucker),
[KtorMonitor](https://github.com/CosminMihuMDC/KtorMonitor/) and
[LensLogger](https://github.com/farhazulMullick/Lens-Logger)

Successor of [Jimmer](https://github.com/orioneee/Jimmer)

</div>


