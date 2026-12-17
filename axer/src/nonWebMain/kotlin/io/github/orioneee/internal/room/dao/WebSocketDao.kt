package io.github.orioneee.internal.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import kotlinx.coroutines.flow.Flow

@Dao
internal interface WebSocketDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConnection(connection: WebSocketConnection)

    @Insert
    suspend fun insertMessages(messages: List<WebSocketMessage>)

    /** @return 0 when the connection was deleted (requests cleared or trimmed). */
    @Query(
        "UPDATE WebSocketConnections SET sentCount = sentCount + :sent, " +
                "receivedCount = receivedCount + :received, bytes = bytes + :bytes, " +
                "lastActivityTime = :time WHERE transactionId = :id"
    )
    suspend fun addActivity(id: Long, sent: Int, received: Int, bytes: Long, time: Long): Int

    /** The first close wins. */
    @Query(
        "UPDATE WebSocketConnections SET closedTime = :time, closeCode = :code, " +
                "closeReason = :reason, closedByClient = :byClient, failure = :failure, " +
                "lastActivityTime = :time WHERE transactionId = :id AND closedTime IS NULL"
    )
    suspend fun markClosed(
        id: Long,
        time: Long,
        code: Int?,
        reason: String?,
        byClient: Boolean?,
        failure: String?,
    ): Int

    @Query("SELECT COUNT(*) FROM WebSocketMessages WHERE transactionId = :id")
    suspend fun countMessages(id: Long): Int

    // Stored size: what the payload takes in the database, not the message's original size.
    @Query("SELECT id, LENGTH(payload) AS size FROM WebSocketMessages WHERE transactionId = :id ORDER BY id")
    suspend fun getMessageSizes(id: Long): List<WebSocketMessageSize>

    @Query("DELETE FROM WebSocketMessages WHERE transactionId = :id AND id <= :lastId")
    suspend fun deleteMessagesUpTo(id: Long, lastId: Long)

    @Query(
        "UPDATE WebSocketConnections SET bytes = (SELECT COALESCE(SUM(LENGTH(payload)), 0) " +
                "FROM WebSocketMessages WHERE transactionId = :id) WHERE transactionId = :id"
    )
    suspend fun recomputeBytes(id: Long)

    @Query("SELECT * FROM WebSocketConnections WHERE transactionId = :id")
    fun getConnection(id: Long): Flow<WebSocketConnection?>

    @Query("SELECT * FROM WebSocketConnections WHERE transactionId = :id")
    suspend fun getConnectionSync(id: Long): WebSocketConnection?

    @Query("SELECT * FROM WebSocketMessages WHERE transactionId = :id ORDER BY id")
    fun getMessages(id: Long): Flow<List<WebSocketMessage>>

    @Query("SELECT * FROM WebSocketMessages WHERE transactionId = :id ORDER BY id")
    suspend fun getMessagesSync(id: Long): List<WebSocketMessage>

}

internal data class WebSocketMessageSize(val id: Long, val size: Long)
