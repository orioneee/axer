## 2.0.0

Flutter support is in beta.

### Before you update

- Default `maxBodySize` is 5 MB, was 250 KB.
- Recorded history is cleared on the first launch.
- Update the remote debugger together with the plugin.

### What Axer shows

- **Requests** of `http`, `dio` and anything else on `dart:io`
- **WebSockets** and their messages
- **Errors** from Dart and native crashes
- **Logs** from `debugPrint` and `Axer.d`
- **Databases**: `sqflite`, `sqlite3`, `drift`
- **Storage**: SharedPreferences, Keychain, Android Keystore
- **Mock rules**: change a response, redirect, fail or delay a request

All of it is also available in the remote debugger, in a browser and to AI agents over MCP.

### New since beta11

- Redirect in mock rules
- Copy as cURL
- Decoded JWTs
- New logs screen

### Fixed since beta11

- Large responses froze the debugger and the browser.
- HAR export ran out of memory on large bodies, and lost WebSocket messages when exporting the whole list.
- Lists did not stay at the newest row.
- Cleanup of a large history failed.
- Pages of other sites could connect to the debugger's server from a browser.

## 2.0.0-beta11

- `accessToken` for the remote debugger and MCP servers.
- iOS: Axer asks for the notification permission when it opens.

## 2.0.0-beta10

- First release: HTTP requests, WebSockets, errors, logs, databases and key-value storage of Flutter apps on
  Android and iOS, with the same UI, mock rules, remote debugger and MCP server as on the other platforms.
