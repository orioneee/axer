package io.github.orioneee.internal.domain.requests.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * A WebSocket's life after its handshake (the handshake itself is the [TransactionFull] with
 * the same id). Written only by the WebSocket recorder, never by the request pipeline, so the
 * two never overwrite each other's columns.
 */
@Entity(tableName = "WebSocketConnections")
@Serializable
data class WebSocketConnection(
    @PrimaryKey
    val transactionId: Long,
    /** When the handshake succeeded; null while connecting or if it never did. */
    val openedTime: Long? = null,
    val closedTime: Long? = null,
    val closeCode: Int? = null,
    val closeReason: String? = null,
    /** Who sent the first close frame: true for the app, false for the server. */
    val closedByClient: Boolean? = null,
    /** Set when the connection broke instead of closing. */
    val failure: String? = null,
    val sentCount: Int = 0,
    val receivedCount: Int = 0,
    /** Stored payload bytes, for retention. */
    val bytes: Long = 0,
    val lastActivityTime: Long,
)

@Entity(tableName = "WebSocketMessages", indices = [Index("transactionId")])
@Serializable
data class WebSocketMessage(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val transactionId: Long,
    val isOutgoing: Boolean,
    val time: Long,
    val isBinary: Boolean,
    /** The text, or Base64 of the bytes when [isBinary]; cut at the size limit. */
    val payload: String,
    /** Size of the whole message in bytes. */
    val size: Long,
    val isTruncated: Boolean = false,
)
