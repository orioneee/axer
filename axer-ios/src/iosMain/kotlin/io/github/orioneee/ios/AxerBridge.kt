package io.github.orioneee.ios

import io.github.aakira.napier.LogLevel
import io.github.orioneee.Axer
import io.github.orioneee.getServerDetails
import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.internal.ingest.IngestedBody
import io.github.orioneee.internal.ingest.IngestedRequest
import io.github.orioneee.internal.ingest.IngestedWebSocket
import io.github.orioneee.internal.presentation.axerViewController
import io.github.orioneee.internal.processors.AxerLogSaver
import io.github.orioneee.registerDatabase
import io.github.orioneee.registerUserDefaults
import io.github.orioneee.runMcpServerIfNotRunning
import io.github.orioneee.runServerIfNotRunning
import io.github.orioneee.stopMcpServerIfRunning
import io.github.orioneee.stopServerIfRunning
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import platform.Foundation.NSData
import platform.UIKit.UIViewController
import platform.posix.memcpy

/** Which tabs are on. The values are stored, like those of `Axer.configure`. */
class BridgeConfig {
    var requests: Boolean = true
    var exceptions: Boolean = true
    var logs: Boolean = true
    var databases: Boolean = true
    var storage: Boolean = true
    var secureStorage: Boolean = false
    var notifications: Boolean = true
    var appName: String? = null
}

/**
 * The whole Kotlin API the Swift package uses. Only types that read well from Swift: this header is
 * not meant for apps, they import the Swift module `Axer`.
 */
object AxerBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionId: String get() = AxerIngest.sessionId
    val isRecordingRequests: Boolean get() = AxerIngest.isRecordingRequests

    fun configure(config: BridgeConfig) = Axer.configure {
        enableRequestMonitor = config.requests
        enableExceptionMonitor = config.exceptions
        enableLogMonitor = config.logs
        isRecordingLogs = config.logs
        enableDatabaseMonitor = config.databases
        enableStorageMonitor = config.storage
        enableSecureStorageMonitor = config.secureStorage
        isSendNotification = config.notifications
        appName = config.appName
    }

    fun openUI() = Axer.openAxerUI()
    fun viewController(): UIViewController = axerViewController()

    /** [level] is the index in verbose, debug, info, warning, error, assert. */
    private fun levelAt(index: Int) = LogLevel.entries.getOrElse(index) { LogLevel.DEBUG }

    /** Prints and records. */
    fun log(level: Int, tag: String?, message: String) {
        when (levelAt(level)) {
            LogLevel.VERBOSE -> Axer.v(tag, message)
            LogLevel.DEBUG -> Axer.d(tag, message)
            LogLevel.INFO -> Axer.i(tag, message)
            LogLevel.WARNING -> Axer.w(tag, message)
            LogLevel.ERROR -> Axer.e(tag, message)
            LogLevel.ASSERT -> Axer.wtf(tag, message)
        }
    }

    /** Only records: for lines another logger has printed. */
    fun recordLog(level: Int, tag: String?, message: String, timeMillis: Long) =
        AxerLogSaver().saveLog(levelAt(level), tag, null, message, timeMillis)

    fun recordError(name: String, message: String, stackTrace: String) =
        AxerIngest.recordError(name, message, stackTrace, isFatal = false)

    /** A crash of an earlier run: [timeMillis] and [sessionId] are that run's. */
    fun recordCrash(name: String, message: String, stackTrace: String, timeMillis: Long, sessionId: String) =
        AxerIngest.recordError(name, message, stackTrace, isFatal = true, timeMillis, sessionId)

    fun registerDatabase(path: String) = Axer.registerDatabase(path)
    fun registerUserDefaults(suiteName: String) = Axer.registerUserDefaults(suiteName)

    fun startServer(port: Int, readOnly: Boolean) = Axer.runServerIfNotRunning(scope, port, readOnly)
    fun stopServer() = Axer.stopServerIfRunning()
    fun startMcpServer(port: Int, readOnly: Boolean) = Axer.runMcpServerIfNotRunning(scope, port, readOnly)
    fun stopMcpServer() = Axer.stopMcpServerIfRunning()

    /** This device's address on the local network. */
    fun localAddress(): String? = Axer.getServerDetails()

    /** [body] may be cut to [maxBodySize]; [bodySize] is its real length. Null when nothing is recorded. */
    fun startRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: NSData?,
        bodySize: Long,
        maxBodySize: Long,
    ): BridgeRequest? = AxerIngest
        .startRequest(method, url, headers, IngestedBody(body?.toByteArray(), bodySize), maxBodySize)
        ?.let(::BridgeRequest)
}

class BridgeRequest internal constructor(private val request: IngestedRequest) {
    fun finish(status: Int, headers: Map<String, String>, body: NSData?, bodySize: Long, contentType: String?) =
        request.finish(status, headers, IngestedBody(body?.toByteArray(), bodySize), contentType)

    fun fail(name: String, message: String, stackTrace: String) = request.fail(name, message, stackTrace)

    fun openWebSocket(headers: Map<String, String>): BridgeWebSocket = BridgeWebSocket(request.openWebSocket(headers))
}

class BridgeWebSocket internal constructor(private val socket: IngestedWebSocket) {
    fun onText(text: String, isOutgoing: Boolean) = socket.onText(text, isOutgoing)

    fun onBinary(data: NSData, totalSize: Int, isOutgoing: Boolean) =
        socket.onBinary(data.toByteArray(), totalSize, isOutgoing)

    fun onCloseSent(code: Int, reason: String?) = socket.onCloseSent(code, reason)
    fun onClosed(code: Int, reason: String?) = socket.onClosed(code, reason)
    fun onFailure(message: String) = socket.onFailure(message)
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val result = ByteArray(size)
    if (size > 0) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}
