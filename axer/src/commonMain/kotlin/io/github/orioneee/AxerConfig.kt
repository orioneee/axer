package io.github.orioneee

class AxerConfig {
    var enableRequestMonitor: Boolean = false
    var enableExceptionMonitor: Boolean = false
    var enableLogMonitor: Boolean = false
    var enableDatabaseMonitor: Boolean = false
    var isRecordingLogs: Boolean = false
    var isSendNotification: Boolean = true

    /**
     * Name shown to the remote debugger and AI agents (MCP). Android reads it from the app label;
     * a desktop app should set it unless it is packaged with jpackage.
     */
    var appName: String? = null
}
