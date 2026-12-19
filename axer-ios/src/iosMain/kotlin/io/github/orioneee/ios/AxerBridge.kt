package io.github.orioneee.ios

import io.github.aakira.napier.LogLevel
import io.github.orioneee.Axer
import io.github.orioneee.getServerDetails
import io.github.orioneee.internal.domain.mock.BODY_TOO_LARGE
import io.github.orioneee.internal.domain.mock.MAX_EDITED_BODY
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockHeader
import io.github.orioneee.internal.domain.mock.editBody
import io.github.orioneee.internal.domain.mock.headerChanges
import io.github.orioneee.internal.domain.mock.isEditableContentType
import io.github.orioneee.internal.domain.mock.notEditable
import io.github.orioneee.internal.domain.mock.withoutBodyHeaders
import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.internal.ingest.IngestedBody
import io.github.orioneee.internal.ingest.IngestedDatabase
import io.github.orioneee.internal.ingest.IngestedRequest
import io.github.orioneee.internal.ingest.IngestedRows
import io.github.orioneee.internal.ingest.IngestedStore
import io.github.orioneee.internal.ingest.IngestedStoreWriter
import io.github.orioneee.internal.ingest.IngestedWebSocket
import io.github.orioneee.internal.mock.MockPlan
import io.github.orioneee.internal.mock.Mocks
import io.github.orioneee.internal.presentation.axerViewController
import io.github.orioneee.registerDatabase
import io.github.orioneee.registerUserDefaults
import io.ktor.http.Url
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Foundation.dataWithBytes
import platform.Foundation.numberWithBool
import platform.Foundation.numberWithDouble
import platform.Foundation.numberWithLongLong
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

    /** Prints and records. [level] is the index in verbose, debug, info, warning, error, assert. */
    fun log(level: Int, tag: String?, message: String) {
        when (AxerIngest.levelAt(level)) {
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
        AxerIngest.recordLog(level, tag, message, timeMillis)

    fun recordError(name: String, message: String, stackTrace: String) =
        AxerIngest.recordError(name, message, stackTrace, isFatal = false)

    /** A crash of an earlier run: [timeMillis] and [sessionId] are that run's. */
    fun recordCrash(name: String, message: String, stackTrace: String, timeMillis: Long, sessionId: String) =
        AxerIngest.recordError(name, message, stackTrace, isFatal = true, timeMillis, sessionId)

    fun registerDatabase(path: String) = Axer.registerDatabase(path)
    fun registerUserDefaults(suiteName: String) = Axer.registerUserDefaults(suiteName)

    /** Shows a database that only the app can query, through [database]. The same [name] again replaces it. */
    fun registerDatabase(name: String, database: BridgeDatabase) =
        AxerIngest.registerDatabase(name, IngestedDatabase { sql, arguments ->
            val result = database.execute(sql, arguments.map(::toFoundation))
            result.error?.let { throw IllegalStateException(it) }
            IngestedRows(result.columns, result.rows.map { row -> row.map(::toKotlin) })
        })

    fun onDatabaseChanged(name: String) = AxerIngest.onDatabaseChanged(name)

    /** Shows a key-value store the app keeps, once [BridgeStore.update] has given its content. */
    fun registerStore(name: String, group: String, isEditable: Boolean, writer: BridgeStoreWriter): BridgeStore =
        BridgeStore(AxerIngest.registerStore(name, group, isEditable, object : IngestedStoreWriter {
            override fun set(key: String, value: Any) = check(writer.set(key, toFoundation(value)!!))
            override fun remove(key: String) = check(writer.remove(key))
            private fun check(error: String?) {
                if (error != null) throw IllegalStateException(error)
            }
        }))

    fun startServer(port: Int, readOnly: Boolean) = AxerIngest.startServer(port, readOnly)
    fun stopServer() = AxerIngest.stopServer()
    fun startMcpServer(port: Int, readOnly: Boolean) = AxerIngest.startMcpServer(port, readOnly)
    fun stopMcpServer() = AxerIngest.stopMcpServer()

    /** This device's address on the local network. */
    fun localAddress(): String? = Axer.getServerDetails()

    /** Whether [mock] may have something for this address; only [mock] looks at the body too. */
    fun mayMock(method: String, url: String): Boolean = parse(url)?.let { Mocks.mayApply(method, it) } ?: false

    /** What the mock rules want done with a request. Null to leave it alone. */
    fun mock(method: String, url: String, body: NSData?): BridgeMock? =
        parse(url)?.let { Mocks.plan(method, it) { body?.toByteArray() } }?.let(::BridgeMock)

    private fun parse(url: String): Url? = runCatching { Url(url) }.getOrNull()

    /** [body] may be cut to [maxBodySize]; [bodySize] is its real length. Null when nothing is recorded. */
    fun startRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: NSData?,
        bodySize: Long,
        maxBodySize: Long,
        mock: BridgeMock?,
    ): BridgeRequest? = AxerIngest
        .startRequest(method, url, headers, IngestedBody(body?.toByteArray(), bodySize), maxBodySize, mock?.plan)
        ?.let(::BridgeRequest)
}

class BridgeRequest internal constructor(private val request: IngestedRequest) {
    fun finish(status: Int, headers: Map<String, String>, body: NSData?, bodySize: Long, contentType: String?) =
        request.finish(status, headers, IngestedBody(body?.toByteArray(), bodySize), contentType)

    fun fail(name: String, message: String, stackTrace: String) = request.fail(name, message, stackTrace)

    /** The response could not be changed as planned. Call before [finish]. */
    fun onMockProblem(problem: String) = request.onMockProblem(problem)

    fun openWebSocket(headers: Map<String, String>): BridgeWebSocket = BridgeWebSocket(request.openWebSocket(headers))
}

class BridgeMock internal constructor(internal val plan: MockPlan) {
    private val edit = plan.action as? MockAction.Edit
    private val error = (plan.action as? MockAction.Fail)?.error

    /** How long to wait first. */
    val delayMillis: Long get() = plan.delayMs

    val isTimeout: Boolean get() = error == MockError.TIMEOUT
    val isNoInternet: Boolean get() = error == MockError.NO_INTERNET

    /** The answer, when the server is not to be called. */
    val response: BridgeResponse?
        get() = (plan.action as? MockAction.Respond)?.let { respond ->
            BridgeResponse(respond.status, respond.headers.withoutBodyHeaders().appliedTo(emptyMap()), respond.body.encodeToByteArray().toNSData(), null)
        }

    /** The server's answer goes through [edited]. */
    val editsResponse: Boolean get() = edit != null

    val maxEditedBody: Long get() = MAX_EDITED_BODY.toLong()

    /** Whether [edited] needs the complete body; [size] is the expected one, negative when unknown. */
    fun needsBody(contentType: String?, size: Long): Boolean =
        edit != null && edit.body.isNotEmpty() && isEditableContentType(contentType) && size <= MAX_EDITED_BODY

    /** The server's answer as the app is to see it. Pass no [body] when [needsBody] says so, or it got too large. */
    fun edited(status: Int, headers: Map<String, String>, contentType: String?, body: NSData?): BridgeResponse {
        val edit = edit ?: return BridgeResponse(status, headers, null, null)
        return try {
            val newBody = if (edit.body.isEmpty()) null else {
                if (!isEditableContentType(contentType)) throw notEditable(contentType)
                edit.editBody(body?.toByteArray() ?: throw MockException(BODY_TOO_LARGE), contentType)
            }
            BridgeResponse(edit.status ?: status, edit.headerChanges(newBody != null).appliedTo(headers), newBody?.toNSData(), null)
        } catch (e: MockException) {
            BridgeResponse(status, headers, null, e.message)
        }
    }

    // HTTPURLResponse takes one value per name, so repeated headers are joined, as it does itself.
    private fun List<MockHeader>.appliedTo(headers: Map<String, String>): Map<String, String> {
        val result = headers.filterKeys { name -> none { it.name.equals(name, ignoreCase = true) } }.toMutableMap()
        filter { it.value.isNotEmpty() }.forEach { result[it.name] = result[it.name]?.plus(", ${it.value}") ?: it.value }
        return result
    }
}

/** [body] is null when the server's own stays. [problem] says why nothing was changed. */
class BridgeResponse internal constructor(
    val status: Int,
    val headers: Map<String, String>,
    val body: NSData?,
    val problem: String?,
)

class BridgeWebSocket internal constructor(private val socket: IngestedWebSocket) {
    fun onText(text: String, isOutgoing: Boolean) = socket.onText(text, isOutgoing)

    /** [data] may be the start of a text of [totalSize] bytes. */
    fun onText(data: NSData, totalSize: Int, isOutgoing: Boolean) =
        socket.onText(data.toByteArray(), totalSize, isOutgoing)

    fun onBinary(data: NSData, totalSize: Int, isOutgoing: Boolean) =
        socket.onBinary(data.toByteArray(), totalSize, isOutgoing)

    fun onCloseSent(code: Int, reason: String?) = socket.onCloseSent(code, reason)
    fun onClosed(code: Int, reason: String?) = socket.onClosed(code, reason)
    fun onFailure(message: String) = socket.onFailure(message)
}

/** Rows hold NSNull, NSNumber, NSString and NSData. With an [error] the rest is ignored. */
class BridgeRows(val columns: List<String>, val rows: List<List<Any?>>, val error: String?)

/** Implemented in Swift, where a thrown error would not reach Kotlin: failures are returned instead. */
interface BridgeDatabase {
    /** Called off the main thread; may block. */
    fun execute(sql: String, arguments: List<Any?>): BridgeRows
}

/** Both methods return what went wrong, or null. Called off the main thread; may block. */
interface BridgeStoreWriter {
    fun set(key: String, value: Any): String?
    fun remove(key: String): String?
}

class BridgeStore internal constructor(private val store: IngestedStore) {
    fun update(entries: Map<String, Any?>) = store.update(entries.mapValues { toKotlin(it.value) })
}

/**
 * Plain Foundation objects for other code in the app: a Kotlin number is an NSNumber of a class of its own,
 * and a Kotlin Boolean is not a CFBoolean.
 */
private fun toFoundation(value: Any?): Any? = when (value) {
    is Boolean -> NSNumber.numberWithBool(value)
    is Double -> NSNumber.numberWithDouble(value)
    is Float -> NSNumber.numberWithDouble(value.toDouble())
    is Int -> NSNumber.numberWithLongLong(value.toLong())
    is Long -> NSNumber.numberWithLongLong(value)
    is ByteArray -> value.toNSData()
    is Set<*> -> value.toList()
    else -> value
}

private fun toKotlin(value: Any?): Any? = when (value) {
    is Boolean, is Double -> value
    is Float -> value.toDouble()
    is Number -> value.toLong()
    is NSData -> value.toByteArray()
    else -> value
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.dataWithBytes(it.addressOf(0), size.convert()) }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val result = ByteArray(size)
    if (size > 0) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}
