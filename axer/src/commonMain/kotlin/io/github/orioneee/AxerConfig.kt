package io.github.orioneee

import io.github.orioneee.internal.capture.networkConfig

class AxerConfig {
    var enableRequestMonitor: Boolean = false
    var enableExceptionMonitor: Boolean = false
    var enableLogMonitor: Boolean = false
    var enableDatabaseMonitor: Boolean = false

    /** The Storage tab: SharedPreferences, UserDefaults and registered key-value stores, with their change history. */
    var enableStorageMonitor: Boolean = false

    /**
     * Keychain items (iOS) and Android Keystore keys in the Storage tab. Off unless turned on:
     * Keychain values are secrets.
     */
    var enableSecureStorageMonitor: Boolean = false
    var isRecordingLogs: Boolean = false
    var isSendNotification: Boolean = true

    /**
     * Name shown to the remote debugger and AI agents (MCP). Android reads it from the app label;
     * a desktop app should set it unless it is packaged with jpackage.
     */
    var appName: String? = null

    /**
     * Token that the remote debugger, browsers and AI agents (MCP) must send to connect, as
     * `Authorization: Bearer <token>`. Null: no token. It is stored, and can also be set in the server
     * dialog of Axer's UI. Use letters, digits and `-._~+/=`.
     */
    var accessToken: String? = null

    fun network(block: AxerKtorPluginConfig.() -> Unit) = networkConfig.block()
}
