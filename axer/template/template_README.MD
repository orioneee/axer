<div align="center">
  <picture>
    <img width="200px" alt="Axer logo" src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logo.svg">
  </picture>
</div>

# Axer Library

[![Maven Central](https://img.shields.io/maven-central/v/io.github.orioneee/axer?label=Maven%20Central)](https://central.sonatype.com/artifact/io.github.orioneee/axer)
[![Kotlin Docs](https://img.shields.io/badge/docs-kotlin-blue?logo=kotlin)](https://orioneee.github.io/axer/-axer/io.github.orioneee/index.html)
![Compose Multiplatform](https://img.shields.io/badge/Compose-Multiplatform-success?logo=jetpackcompose)
![Android](https://img.shields.io/badge/Android-✔️-green?logo=android)
![iOS](https://img.shields.io/badge/iOS-✔️-lightgrey?logo=apple)
[![Native iOS](https://img.shields.io/badge/Native%20iOS-✔️-F05138?logo=swift)](#-native-ios-swift)
[![Flutter](https://img.shields.io/badge/Flutter-✔️-02569B?logo=flutter)](#-flutter)
![JVM](https://img.shields.io/badge/JVM-✔️-yellow?logo=java)
![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-orange?logo=kotlin)
[![License](https://img.shields.io/github/license/orioneee/Axer)](https://github.com/orioneee/Axer/blob/main/LICENSE)
[![Build and deploy Axer](https://github.com/orioneee/axer/actions/workflows/build-axer.yml/badge.svg?event=release)](https://github.com/orioneee/axer/actions/workflows/build-axer.yml)
[![Kotlin Multiplatform Tests](https://github.com/orioneee/axer/actions/workflows/gradle-test.yml/badge.svg)](https://github.com/orioneee/axer/actions/workflows/gradle-test.yml)


## 📑 Summary

- [📝 Overview](#overview)
- [💾 Installation](#installation)
- [🍏 Native iOS (Swift)](#-native-ios-swift)
- [<img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/flutter/flutter-original.svg" alt="" height="14"> Flutter](#-flutter)
- [🚀 Remote Debugger Support](#-remote-debugger-support)
  - [🌐 Remote Debugger in the Browser](#-remote-debugger-in-the-browser)
  - [🔒 Access Token](#-access-token)
- [🤖 MCP Server for AI Agents](#-mcp-server-for-ai-agents)
- [✨ Features & Usage](#features--usage)
  - [🔍 HTTP Request Monitoring](#http-request-monitoring)
  - [📋 Logger](#logger)
  - [⚠️ Exception Handling](#exception-handling)
  - [🗄️ Room Database Inspection](#room-database-inspection)
  - [🔑 Key-Value Storage](#key-value-storage)
- [⚙️ Runtime Configuration](#runtime-configuration)
- [🔐 Permissions](#permissions)
- [🍏 iOS Limitations](#ios-limitations)
- [💭 Inspiration](#inspiration)
- [📦 Dependency Versions](#-dependency-versions)
- [💡 Tips & Extras](#-tips--extras)
- [📄 License](#license)

---

<div align="center">
  <!-- Mobile: 4 in one line -->
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/requests_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/request_details_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/websocket_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/exceptions_mobile.jpg" width="22%" />
  </div>
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 10px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_mobile.jpg" width="22%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/server_info_mobile.jpg" width="22%" />
  </div>

  <!-- Screenshots: 2 per line -->
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 20px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/request.png" width="45%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/axer_overview.png" width="45%" />
  </div>
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 10px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_ui.png" width="45%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_list.png" width="45%" />
  </div>
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 10px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_view.png" width="45%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/db_query.png" width="45%" />
  </div>
  <div style="display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 10px;">
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage.png" width="45%" />
    <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_history.png" width="45%" />
  </div>
</div>

---

## Overview

**Axer** is a modern, multiplatform library for advanced runtime inspection and debugging in Android, iOS, JVM and Kotlin Multiplatform projects. It enables you to:

- Monitor **HTTP requests** with deep inspection and redaction capabilities (Ktor, OkHttp, `URLSession` in Swift apps and `dart:io` in Flutter apps)
- Record and inspect **exceptions** (both fatal and non-fatal), and customize crash handling
- View and edit **Room databases** in real time, run custom queries, and manage multiple databases
- Browse and edit **key-value storage** (SharedPreferences, UserDefaults, DataStore, Keychain, Keystore) with a change history
- Capture and display **logs**, powered by [Napier](https://github.com/AAkira/Napier)
- Use all these features locally or remotely via the **Remote Debugger** app

Axer is inspired by [Chucker](https://github.com/ChuckerTeam/chucker), [KtorMonitor](https://github.com/CosminMihuMDC/KtorMonitor/) and [LensLogger](https://github.com/farhazulMullick/Lens-Logger), but adds multiplatform support and real-time database inspection, crashes, and logs.

---

## Installation

Add the dependencies to your project (`{{AXER_VERSION}}` is the latest version; check [Releases](https://github.com/orioneee/Axer/releases)):

```kotlin
implementation("io.github.orioneee:axer:{{AXER_VERSION}}")
```

For production builds, use the no-op variant: it has no runtime overhead and needs no changes in your code:

```kotlin
implementation("io.github.orioneee:axer-no-op:{{AXER_VERSION}}")
```

It has the same API, so switching between the two is seamless.

**Native iOS apps** in Swift use the Swift package: see [Native iOS (Swift)](#-native-ios-swift).

**Flutter apps** use the plugin: see [Flutter](#-flutter).

---

## 🍏 Native iOS (Swift)

For apps written in Swift, with no Kotlin in the project. You get the same UI, remote debugger and MCP server
as on the other platforms. Requires iOS 15 or later; simulators need an Apple silicon Mac.

> Does the app already contain a Kotlin Multiplatform framework? Then add Axer to that framework
> [with Gradle](#installation) and not as a package: two Kotlin frameworks can't see each other's data.

### 1. Add the package

In Xcode open **File → Add Package Dependencies**, paste `https://github.com/orioneee/Axer` and link the `Axer`
product to your app. While 2.0 is in beta, choose **Exact Version** `{{AXER_VERSION}}`: Xcode's default rule picks 1.x,
which has no package.

### 2. Start it

Call `Axer.start()` once, before the app creates its `URLSession`s.

**SwiftUI**: `ContentWithAxerFab` adds a floating button that opens Axer. It can be dragged, and hidden with
`showFAB: false`.

```swift
import Axer
import SwiftUI

@main
struct MyApp: App {
    init() {
        Axer.start()
    }

    var body: some Scene {
        WindowGroup {
            ContentWithAxerFab { ContentView() }
        }
    }
}
```

**UIKit**: start it in the app delegate and open it from anywhere, for example a button in your debug menu.

```swift
func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
) -> Bool {
    Axer.start()
    return true
}
```

`Axer.open()` shows Axer on top of the current screen, sheets included. To place the UI yourself, use `AxerView()` in
SwiftUI or `Axer.makeViewController()` in UIKit.

### 3. What is recorded

| | Without any setup | With one more line |
|---|---|---|
| **Requests** | `URLSession`, including Alamofire; `URLSessionWebSocketTask` | |
| **Exceptions** | Crashes: `fatalError`, bad memory access, uncaught `NSException`. Shown on the next launch | `Axer.record(error)` for handled errors |
| **Logs** | | `Axer.d("Logged in", tag: "auth")`, also `v`, `i`, `w`, `e`; `os.Logger` output with `osLogSubsystems` |
| **Database** | | `Axer.registerDatabase(at: url)` for Core Data, SwiftData, GRDB or any SQLite file |
| **Storage** | Standard `UserDefaults` and suites written by the app | `Axer.registerUserDefaults(suiteName:)` for an app group; Keychain with `secureStorage` |

For Core Data, register the store once it is loaded:

```swift
container.loadPersistentStores { description, _ in
    if let url = description.url { Axer.registerDatabase(at: url) }
}
```

Not recorded: background sessions, sessions created before `Axer.start()`, bodies of uploads of unknown length, and
traffic that doesn't go through `URLSession` (`WKWebView`, Network.framework, gRPC).

> Xcode's debugger stops the app before Axer sees a crash. To try crash reports, launch the app from the Home Screen.

### 4. Configure it

Every option has a default, so set only what you need:

```swift
Axer.start(.init {
    $0.redactedHeaders = ["Authorization", "Cookie"]         // stored as ••••
    $0.accessToken = "my-secret"                             // asked from the debugger, browsers and AI agents
    $0.shouldRecord = { $0.url?.host != "analytics.example.com" }
    $0.maxBodySize = 1_000_000                               // larger bodies are not stored, 250 KB by default
    $0.osLogSubsystems = [Bundle.main.bundleIdentifier!]     // copy os.Logger output to the Logs tab
    $0.secureStorage = true                                  // show the Keychain in the Storage tab
    $0.crashes = false                                       // if another crash reporter must be the only one
})
```

To record only the sessions you choose, turn automatic capture off. WebSockets are recorded only in automatic mode.

```swift
Axer.start(.init { $0.networkCapture = .manual })

let configuration = URLSessionConfiguration.default
Axer.capture(configuration) // before the session is created
let session = URLSession(configuration: configuration)
```

### 5. Debug from your computer

```swift
Axer.startServer()    // remote debugger and browser, port 53214
Axer.startMCPServer() // AI agents, port 53215
```

| App runs on | Browser | MCP |
|---|---|---|
| Simulator | `http://localhost:53214/` | `http://localhost:53215/mcp` |
| iPhone on the same Wi-Fi | `http://<iPhone ip>:53214/` | `http://<iPhone ip>:53215/mcp` |

The [desktop debugger](#-remote-debugger-support) connects to the same address and port as the browser.
`Axer.localAddress` returns the device's IP. Simulators share the Mac's network, so give each app its own port when
several run at once: `Axer.startServer(port: 53300)`.

Anyone on the network can connect unless you set an [access token](#-access-token). Pass `readOnly: true` to forbid
changes.

### 6. Release builds

In Release every call is an empty function and `ContentWithAxerFab` is just your content, so nothing has to be
removed from the code. The Axer framework itself still ships in the app. To leave it out, link the `AxerNoOp` product
to your release target instead and import `AxerNoOp` there: it has the same API.

[`sample/swiftApp`](https://github.com/orioneee/Axer/tree/main/sample/swiftApp) is a complete example.

---

## <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/flutter/flutter-original.svg" alt="" height="22"> Flutter

For Flutter apps on Android and iOS. You get the same UI, remote debugger and MCP server as on the other platforms.

```yaml
dependencies:
  axer_flutter: {{AXER_VERSION}}
```

```dart
void main() {
  Axer.start();
  runApp(MaterialApp(builder: (context, child) => AxerFab(child: child!), home: const HomePage()));
}
```

This records requests (`http`, `dio`, `WebSocket`), uncaught errors, `debugPrint` output and `SharedPreferences`.
Databases and other stores take one more line. Mock rules apply to the requests too.

Axer works in debug builds; in the others every call does nothing. `AXER_NO_OP=1 flutter build ipa` also leaves its
framework out of the iOS app.

Requirements, configuration and everything else are in the
[plugin's README](https://github.com/orioneee/Axer/tree/main/axer-flutter).
[`sample/flutterApp`](https://github.com/orioneee/Axer/tree/main/sample/flutterApp) is a complete example.

---

## 🚀 Remote Debugger Support

Axer now features **remote debugging**! You can run the Axer debugger app on your desktop, discover debuggable apps (JVM, Android or iOS) on your local network, and inspect requests, exceptions, logs, databases, and more — all remotely.

> ⚡️ **Download the remote debugger app in the [Releases section](https://github.com/orioneee/Axer/releases).**  
> The standalone desktop debugger is distributed there.

> **⚠️ On macOS:**  
> If you see a warning about "unsigned" applications when launching the remote debugger, see [Opening Unsigned Applications on macOS Sequoia](https://wiki.hacks.guide/wiki/Open_unsigned_applications_on_macOS_Sequoia).

<p align="center">
  <img src="https://raw.githubusercontent.com/orioneee/Axer/refs/heads/main/sample/screenshots/device_list.png" width="70%" />
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/orioneee/Axer/refs/heads/main/sample/screenshots/remote_debugger_android.jpg" width="22%" />
  &nbsp; <!-- Optional spacing -->
  <img src="https://raw.githubusercontent.com/orioneee/Axer/refs/heads/main/sample/screenshots/no_devices_remote.jpg" width="22%" />
</p>

### Enabling Remote Debugging

In your debuggable app (JVM/Android/iOS), manually start the Axer server:

```kotlin
// For example, in an Android Activity. The server runs while the scope is active:
// pass an app-wide scope to keep it running
Axer.runServerIfNotRunning(lifecycleScope)

// With a custom port
Axer.runServerIfNotRunning(lifecycleScope, port = 12345)

// To stop the server from code
Axer.stopServerIfRunning()
```

- The debugger and the debuggable device **must be on the same network**.
- **Only one server** can use a port on a device at a time (`53214` by default). To monitor several apps at once, give each
  one its own port.

---

### 🔌 Port Forwarding via ADB (for Android Devices)

If your Android device is connected via ADB and you want to debug it from your PC without using the local network, you can **forward a port using ADB**:

```bash
adb forward tcp:11111 tcp:53214
```

- `11111` — port on your PC (you can choose any free port)
- `53214` — default port used by the Axer server on the device

Now, in the Axer remote debugger app, connect to `127.0.0.1` (your local PC) and specify the chosen port (`11111`).  
This will forward all traffic from your PC to the Axer server running on your Android device.

This also works with **emulators**: just forward the port. It can be the same port on your PC, for example:

```bash
adb forward tcp:53214 tcp:53214
```

Now add the IP `127.0.0.1` and port `53214` in the Axer remote debugger.

- If you run the Axer server on a custom port, forward to that port instead.
- If you run the server on a custom IP (e.g., on an emulator or in a specific network setup), specify that IP in the debugger app.

**Summary table:**

| Scenario                       | Connect to (host) | Port     |
|--------------------------------|-------------------|----------|
| ADB port forwarding (local PC) | 127.0.0.1         | 11111    |
| Same network (Wi-Fi/LAN)       | Device's IP       | 53214    |
| Custom port or IP              | Custom IP         | (chosen) |

---

### 🌐 Remote Debugger in the Browser

No app to install: while the Axer server runs, open its address in any browser on your computer:

```
http://<device ip>:53214/
```

You get the same Requests, Exceptions, Logs, Database and Storage screens as in the desktop debugger.
The address is printed to the console when the server starts and shown in the server dialog
(the server icon in Axer's in-app UI).

- With ADB port forwarding, open `http://localhost:<pc port>/` (for example `http://localhost:53214/`
  after `adb forward tcp:53214 tcp:53214`).
- The device serves only a small entry page: the UI itself is loaded from GitHub Pages, so the computer
  needs internet access.

---

### 🔒 Access Token

By default anyone on the network can connect to the remote debugger and MCP servers. Set a token to let in only those
who know it:

```kotlin
Axer.configure {
  accessToken = "my-secret" // letters, digits and -._~+/= ; null lets everyone in again
}
```

Or set it in the app: the server icon in Axer's UI → **Access token** → **Generate**, or type your own. One token
protects both servers. It is stored on the device and can be changed while they run; a new one disconnects everybody.

| Client | How it sends the token |
|---|---|
| Desktop and Android debugger | Asks for it when you open the device |
| Browser | Login page at `http://<device ip>:53214/` |
| AI agents, scripts | `Authorization: Bearer <token>` header |

- Debuggers still find the device: its model, OS and app name are visible without the token.
- The servers use plain HTTP. The token keeps others on the network out, but someone who can read the traffic can read
  the token too.

---

## 🤖 MCP Server for AI Agents

Axer can run an [MCP](https://modelcontextprotocol.io) server (Streamable HTTP), so AI agents such as
Claude Code can read the app's requests, WebSocket messages, exceptions, logs, databases and key-value
stores while you work on it.

Start it in your debuggable app (JVM/Android/iOS):

```kotlin
Axer.runMcpServerIfNotRunning(lifecycleScope) // port 53215 by default, so it can run next to the remote debugger server

// agents can only read: no clearing data, no editing values, SQL runs on a read-only connection
Axer.runMcpServerIfNotRunning(lifecycleScope, readOnly = true)

Axer.stopMcpServerIfRunning()
```

You can also start and stop it from the server dialog (the server icon in Axer's in-app UI), which
shows the command to connect.

Connect an agent, for example Claude Code:

```bash
claude mcp add --transport http axer http://<device ip>:53215/mcp
```

With an [access token](#-access-token):

```bash
claude mcp add --transport http axer http://<device ip>:53215/mcp --header "Authorization: Bearer <token>"
```

On an emulator, forward the port and use localhost:

```bash
adb forward tcp:53215 tcp:53215
claude mcp add --transport http axer http://localhost:53215/mcp
```

Agents get tools to:

- list and read requests, wait for a new request, read WebSocket messages and export HAR;
- read exceptions and logs;
- list databases, describe and read tables, run SQL;
- read key-value stores and their change history, wait for a change;
- set and delete key-value entries, clear requests, exceptions, logs and tables (not in `readOnly` mode).

> ⚠️ Like the remote debugger server, the MCP server listens on every network interface: without an
> [access token](#-access-token) anyone on the same network can use it. Run it only in debug builds.

---

## Features & Usage

### HTTP Request Monitoring

Axer monitors HTTP requests and highlights important data using customizable selectors.  
Supports **Ktor** and **OkHttp** out of the box.

#### Ktor Example

```kotlin
val client = HttpClient {
  install(DefaultRequest) {
    contentType(ContentType.Application.Json)
    if (!headers.contains("Authorization")) {
      header("Authorization", "Bearer your_token_here")
    }
  }
  install(Axer.ktorPlugin) {
    requestReducer = { request ->
      val redactedHeaders = request.headers.mapValues { (key, value) ->
        if (key.equals("Authorization", ignoreCase = true)) "Bearer ***" else value
      }
      request.copy(headers = redactedHeaders)
    }
    responseReducer = { response ->
      response.copy(
        headers = response.headers.mapValues { (key, value) ->
          if (key.equals("Content-Type", ignoreCase = true)) "application/json" else value
        }
      )
    }
    requestImportantSelector = { request ->
      listOf("Authorization: ${request.headers["Authorization"] ?: "Not set"}")
    }
    responseImportantSelector = { response ->
      listOf("status: ${response.status}", "content-type: ${response.headers["Content-Type"]}")
    }
    retentionPeriodInSeconds = 60 * 60 * 1
    retentionSizeInBytes = 10 * 1024 * 1024
  }
}
```

#### OkHttp Example

```kotlin
val client = OkHttpClient.Builder()
  .addInterceptor(
    AxerOkhttpInterceptor.Builder()
      .setRequestReducer { request ->
        val redactedHeaders = request.headers.mapValues { (key, value) ->
          if (key.equals("Authorization", ignoreCase = true)) "Bearer ***" else value
        }
        request.copy(headers = redactedHeaders)
      }
      .setResponseReducer { response ->
        response.copy(
          headers = response.headers.mapValues { (key, value) ->
            if (key.equals("Content-Type", ignoreCase = true)) "application/json" else value
          }
        )
      }
      .setRequestImportantSelector { request ->
        listOf("Authorization: ${request.headers["Authorization"] ?: "Not set"}")
      }
      .setResponseImportantSelector { response ->
        listOf("status: ${response.status}", "content-type: ${response.headers["Content-Type"]}")
      }
      .setRetentionTime(60 * 60 * 1)
      .setRetentionSize(10 * 1024 * 1024)
      .build()
  )
  .build()
```

#### WebSockets

WebSocket connections show up in the request list with their status (open, closed, failed),
message counts and lifetime; the request's **Messages** tab shows every frame as a chat timeline.

**Ktor**: nothing to add. Install `WebSockets` next to `Axer.ktorPlugin` and every `webSocket { }` session is recorded:

```kotlin
val client = HttpClient {
  install(WebSockets)
  install(Axer.ktorPlugin)
}
client.webSocket("wss://echo.websocket.org") {
  send("hello")
  val reply = incoming.receive()
}
```

**OkHttp**: open sockets through `Axer.okHttpWebSocketFactory(client)` instead of the client itself:

```kotlin
val sockets = Axer.okHttpWebSocketFactory(client)
val socket = sockets.newWebSocket(Request.Builder().url("wss://echo.websocket.org").build(), listener)
```

Each connection keeps its last 2000 messages (10 MB); messages larger than `maxBodySize` are cut.

#### JVM Window

Display the Axer UI in your JVM app:

```kotlin
fun main() = application {
  AxerTrayWindow()
  ...
}
```

Or manually control the window:

```kotlin
fun main() = application {
  AxerWindows()
  ...
}
```

#### Open the UI

Open the Axer UI from code:

```kotlin
Axer.openAxerUI()
```

#### UI Integration

Embed the Axer UI in your own screen:

```kotlin
AxerUIEntryPoint().Screen()
```

On Android and iOS you can also open the UI by tapping the Axer notification (**requires the [notification permission](#permissions)**).

---

### Logger

Axer logging is powered by [Napier](https://github.com/AAkira/Napier).

- **Already use Napier?**  
  Just install the Axer log saver:

  ```kotlin
  Napier.base(AxerLogSaver())
  ```

- **Don't use Napier?**  
  Use the Axer logger directly:

  ```kotlin
  Axer.d("App", "Test debug log")
  Axer.e("App", "Test error log")
  Axer.i("App", "Test info log")
  Axer.w("App", "Test warning log")
  Axer.v("App", "Test verbose log")
  Axer.wtf("App", "Test assert log")
  ```

  > You can also pass an exception, or `record = false` to print a message without saving it in Axer.

<div style="display: flex; justify-content: center; margin-top: 20px;">
  <table style="border-collapse: collapse; text-align: center;">
    <tr>
      <td>
        <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_ide.png" alt="Logs in the IDE" width="500px" style="margin: 10px;" />
        <div>In IDE</div>
      </td>
      <td>
        <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/logs_ui.png" alt="Logs in Axer" width="500px" style="margin: 10px;" />
        <div>In Axer</div>
      </td>
    </tr>
  </table>
</div>

---

### Exception Handling

Axer captures fatal crashes and manually recorded exceptions.

<p align="center">
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/exceptions_mobile.jpg" width="22%" />
  &nbsp;
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/exception_details_mobile.jpg" width="22%" />
</p>

#### Fatal Crash Handling

Install the error handler when the app starts:

- **Android:**

  ```kotlin
  class MainActivity : ComponentActivity() {
      override fun onCreate(savedInstanceState: Bundle?) {
          super.onCreate(savedInstanceState)
          Axer.installErrorHandler()
          ...
      }
  }
  ```

- **JVM:**

  ```kotlin
  fun main() = application {
      Axer.installErrorHandler()
      ...
  }
  ```

- **iOS:**

  ```kotlin
  fun MainViewController(): UIViewController {
      Axer.installErrorHandler()
      ...
  }
  ```

On Android and JVM, customize crash handling by extending `AxerUncaughtExceptionHandler`:

```kotlin
class MyUncaughtExceptionHandler : AxerUncaughtExceptionHandler() {
  override fun uncaughtException(p0: Thread, p1: Throwable) {
    // Custom implementation
    super.uncaughtException(p0, p1) // records the crash in Axer
  }
}
...
Thread.setDefaultUncaughtExceptionHandler(MyUncaughtExceptionHandler())
```

#### Manual Exception Recording

Record exceptions manually:

```kotlin
Axer.recordException(Exception("Test exception"))
Axer.recordAsFatal(Exception("Test fatal exception"))
```

---

### Room Database Inspection

Axer supports live inspection of Room databases and custom queries, and can work with several databases at once.

#### Example Configuration

```kotlin
builder
  .setDriver(AxerBundledSQLiteDriver.getInstance())
  .setQueryCoroutineContext(Dispatchers.IO)
  .fallbackToDestructiveMigration(false)
  .build()
```

The only required line is the driver:

```kotlin
.setDriver(AxerBundledSQLiteDriver.getInstance())
```

---

### Key-Value Storage

The **Storage** tab lists the app's key-value stores, lets you edit, add and delete values (Boolean
values toggle in place), and records every change since app start as a diff (−old / +new), per store
or for all stores at once. It works in the app, in the remote debugger and over MCP.

<p align="center">
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_prefs_mobile.jpg" width="22%" />
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_history_mobile.jpg" width="22%" />
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_datastore_mobile.jpg" width="22%" />
  <img src="https://github.com/orioneee/Axer/raw/main/sample/screenshots/storage_keystore_mobile.jpg" width="22%" />
</p>

Found without any setup:

| Platform | Stores |
|----------|--------|
| Android  | Every SharedPreferences file (`shared_prefs/*.xml`); Android Keystore keys* |
| iOS      | Standard `UserDefaults` and suites written by the app; Keychain passwords* |

\* Secure stores are off by default: turn them on with `enableSecureStorageMonitor = true`.
Keystore keys can't be read, even by the app, so Axer lists their properties (algorithm, size,
purposes, StrongBox/TEE, user authentication) and can delete them. Keychain items behind Face ID are
shown locked and read only when you tap **Reveal**.

Register anything else:

```kotlin
// Jetpack DataStore (Preferences), with the axer-datastore artifact
Axer.registerDataStore("settings", context.dataStore)

// EncryptedSharedPreferences: the file only holds ciphertext, register the instance to see values
Axer.registerSharedPreferences("secure_prefs", encryptedPrefs)

// java.util.prefs on desktop (it is shared by every Java app, so nothing is found by itself)
Axer.registerPreferences("Settings", Preferences.userRoot().node("com/example/app"))

// A UserDefaults suite before its first write, or one shared through an app group
Axer.registerUserDefaults("group.com.example.shared")

// Anything else: MMKV, an in-memory cache, your own wrapper
Axer.registerKeyValueStore(object : AxerKeyValueStore {
  override val name = "Session cache"
  override val entries: Flow<Map<String, Any?>> = cache.state
  override suspend fun set(key: String, value: Any) = cache.put(key, value)
  override suspend fun remove(key: String) = cache.remove(key)
})
```

DataStore support lives in its own artifact so `axer` does not pull DataStore into your app:

```kotlin
implementation("io.github.orioneee:axer-datastore:{{AXER_VERSION}}")
// release builds
implementation("io.github.orioneee:axer-datastore-no-op:{{AXER_VERSION}}")
```

Only Preferences DataStore can be shown: a Proto DataStore's schema is known only to the app.

---

## Runtime Configuration

Turn monitors on and off at runtime. All of them are on by default, except secure storage:

```kotlin
Axer.configure {
  enableRequestMonitor = true
  enableExceptionMonitor = true
  enableLogMonitor = true
  enableDatabaseMonitor = true
  enableStorageMonitor = true
  enableSecureStorageMonitor = false // Keychain / Android Keystore
}
```

---

## Permissions

**Android.** Axer's manifest already declares both permissions (`axer-no-op` declares neither). Axer asks for the
missing ones when its UI opens as a separate screen: from the notification or with `Axer.openAxerUI()`.

| Permission | Asked on | Without it |
|---|---|---|
| `POST_NOTIFICATIONS` | Android 13+, target SDK 33+ | No Axer notifications. Not asked with `isSendNotification = false` |
| `ACCESS_LOCAL_NETWORK` | Android 17+, target SDK 37+ | The remote debugger, browser and MCP clients can't connect over Wi-Fi; [ADB port forwarding](#-port-forwarding-via-adb-for-android-devices) still works |

If you embed `AxerUIEntryPoint().Screen()` in your own screen, request them yourself.

**iOS.** Notifications need permission, which your app requests with `UNUserNotificationCenter`; the
[Flutter plugin](#-flutter) requests it when Axer opens. The Axer server needs no local network permission.

---

## iOS Limitations

- The remote debugger and MCP servers run only while the app is in the foreground; they start again when it returns.

---

## Inspiration

Axer is a lightweight debugging library for Kotlin Multiplatform, Android, iOS, Flutter and JVM apps.  
It's inspired by [Chucker](https://github.com/ChuckerTeam/chucker), [KtorMonitor](https://github.com/CosminMihuMDC/KtorMonitor/) and [LensLogger](https://github.com/farhazulMullick/Lens-Logger), with added multiplatform support and Room database inspection.

---

## 📦 Dependency Versions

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

---

## 💡 Tips & Extras

- For the latest desktop remote debugger, **check [Releases](https://github.com/orioneee/Axer/releases)**.
- You can mix and match all features or use only what you need.
- The API is intentionally minimal and consistent across platforms.

---

## License

Apache License 2.0.
