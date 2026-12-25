package io.github.orioneee


class AxerConfig {
    var enableRequestMonitor: Boolean = false
    var enableExceptionMonitor: Boolean = false
    var enableLogMonitor: Boolean = false
    var enableDatabaseMonitor: Boolean = false
    var enableStorageMonitor: Boolean = false
    var enableSecureStorageMonitor: Boolean = false
    var isRecordingLogs: Boolean = false
    var isSendNotification: Boolean = true
    var appName: String? = null
    var accessToken: String? = null

    fun network(block: AxerKtorPluginConfig.() -> Unit) = Unit
}
