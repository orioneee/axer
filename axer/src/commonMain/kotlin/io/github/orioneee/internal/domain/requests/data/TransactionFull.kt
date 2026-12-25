package io.github.orioneee.internal.domain.requests.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.orioneee.Request
import io.github.orioneee.Response
import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Entity(
    tableName = "Transactions",
    indices = [Index("sendTime"), Index("isViewed"), Index("sessionIdentifier")]
)
@Serializable
data class TransactionFull(
    @PrimaryKey(autoGenerate = true)
    override val id: Long = 0L,

    override val method: String,
    override val sendTime: Long,
    override val host: String,
    override val path: String,
    val scheme: String = "http",
    @Contextual val requestBody: ByteArray? = null,
    val requestHeaders: Map<String, String> = emptyMap(),

    @Contextual val responseBody: ByteArray? = null,
    override val responseTime: Long? = null,
    val responseHeaders: Map<String, String> = emptyMap(),
    override val responseStatus: Int? = null,
    @Embedded("error_")
    override val error: SavableErrorFull? = null,

    override val responseDefaultType: BodyType? = null,

    val importantInRequest: List<String> = emptyList(),
    val importantInResponse: List<String> = emptyList(),

    override val isViewed: Boolean = false,

    val size: Long = 0,


    override val sessionIdentifier: String,

    /** Set when a mock rule or the common delay applied. Absent from older servers. */
    @Embedded("mock_")
    val mock: MockMark? = null,

    val source: String? = null,

    @Embedded("origin_")
    val origin: RequestOrigin? = null,
) : Transaction {

    @get:Ignore
    override val fullUrl: String
        get() = "$scheme://$host$path"

    @get:Ignore
    val isWebSocket: Boolean
        get() = scheme == "ws" || scheme == "wss"

    // Bodies by content: the generated equals compares arrays by reference, so two reads of the
    // same row would never be equal and distinctUntilChanged could not drop repeats.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TransactionFull) return false
        return id == other.id &&
                method == other.method &&
                sendTime == other.sendTime &&
                host == other.host &&
                path == other.path &&
                scheme == other.scheme &&
                requestBody.contentEquals(other.requestBody) &&
                requestHeaders == other.requestHeaders &&
                responseBody.contentEquals(other.responseBody) &&
                responseTime == other.responseTime &&
                responseHeaders == other.responseHeaders &&
                responseStatus == other.responseStatus &&
                error == other.error &&
                responseDefaultType == other.responseDefaultType &&
                importantInRequest == other.importantInRequest &&
                importantInResponse == other.importantInResponse &&
                isViewed == other.isViewed &&
                size == other.size &&
                sessionIdentifier == other.sessionIdentifier &&
                mock == other.mock &&
                source == other.source &&
                origin == other.origin
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + method.hashCode()
        result = 31 * result + sendTime.hashCode()
        result = 31 * result + host.hashCode()
        result = 31 * result + path.hashCode()
        result = 31 * result + scheme.hashCode()
        result = 31 * result + requestBody.contentHashCode()
        result = 31 * result + requestHeaders.hashCode()
        result = 31 * result + responseBody.contentHashCode()
        result = 31 * result + (responseTime?.hashCode() ?: 0)
        result = 31 * result + responseHeaders.hashCode()
        result = 31 * result + (responseStatus ?: 0)
        result = 31 * result + (error?.hashCode() ?: 0)
        result = 31 * result + (responseDefaultType?.hashCode() ?: 0)
        result = 31 * result + importantInRequest.hashCode()
        result = 31 * result + importantInResponse.hashCode()
        result = 31 * result + isViewed.hashCode()
        result = 31 * result + size.hashCode()
        result = 31 * result + sessionIdentifier.hashCode()
        result = 31 * result + (mock?.hashCode() ?: 0)
        result = 31 * result + (source?.hashCode() ?: 0)
        result = 31 * result + (origin?.hashCode() ?: 0)
        return result
    }

    fun updateToError(
        error: SavableErrorFull,
        time: Long,
    ): TransactionFull {
        return this.copy(
            error = error,
            responseTime = time,
        )
    }

    fun updateToFinished(
        responseBody: ByteArray?,
        responseTime: Long,
        responseHeaders: Map<String, String>,
        responseStatus: Int,
        bodyType: BodyType,
    ): TransactionFull {
        return this.copy(
            responseBody = responseBody,
            responseTime = responseTime,
            responseHeaders = responseHeaders,
            responseStatus = responseStatus,
            responseDefaultType = bodyType,
        )
    }


    /** The planned mock could not be applied: the app got the server's response as it was. */
    fun withMockProblem(problem: String): TransactionFull = copy(mock = mock?.copy(problem = problem))

    fun asRequest(): Request {
        return Request(
            method = method,
            sendTime = sendTime,
            host = host,
            path = path,
            body = requestBody,
            headers = requestHeaders
        )
    }

    fun asResponse(): Response {
        return Response(
            body = responseBody,
            time = responseTime!!,
            headers = responseHeaders,
            status = responseStatus!!,
            bodyType = responseDefaultType!!
        )
    }
}
