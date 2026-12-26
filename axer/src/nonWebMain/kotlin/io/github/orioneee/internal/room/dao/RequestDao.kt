package io.github.orioneee.internal.room.dao

import io.github.orioneee.internal.processors.SessionManager
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import io.github.orioneee.internal.domain.requests.TrimItem
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.room.emptyJournal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// TransactionShort, with the WebSocket state of WebSocket handshakes (null columns otherwise).
private const val SHORT_COLUMNS =
    "t.id, t.method, t.sendTime, t.host, t.path, t.responseTime, t.responseStatus, t.error_name, " +
            "t.error_message, t.responseDefaultType, t.isViewed, t.sessionIdentifier, t.scheme, t.source, " +
            "t.mock_rule, t.mock_ruleId, t.mock_effect, t.mock_delayMs, t.mock_problem, t.mock_target, " +
            "w.transactionId AS ws_transactionId, w.openedTime AS ws_openedTime, " +
            "w.closedTime AS ws_closedTime, w.closeCode AS ws_closeCode, " +
            "w.closeReason AS ws_closeReason, w.closedByClient AS ws_closedByClient, " +
            "w.failure AS ws_failure, w.sentCount AS ws_sentCount, " +
            "w.receivedCount AS ws_receivedCount, w.bytes AS ws_bytes, " +
            "w.lastActivityTime AS ws_lastActivityTime"
private const val SHORT_SOURCE =
    "Transactions t LEFT JOIN WebSocketConnections w ON w.transactionId = t.id"

@Dao
internal interface RequestDao {
    @Query("SELECT * FROM Transactions ORDER BY sendTime DESC")
    suspend fun getAllSync(): List<TransactionFull>

    @Query(
        "SELECT $SHORT_COLUMNS FROM $SHORT_SOURCE ORDER BY sendTime DESC, id DESC"
    )
    fun getAllShort(): Flow<List<TransactionShort>>

    @Query(
        "SELECT $SHORT_COLUMNS FROM $SHORT_SOURCE ORDER BY sendTime DESC, id DESC"
    )
    suspend fun getAllShortSync(): List<TransactionShort>


    @Upsert
    suspend fun upsert(request: TransactionFull): Long

    @Delete
    suspend fun delete(request: TransactionFull)

    @Query("DELETE FROM Transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "SELECT $SHORT_COLUMNS FROM $SHORT_SOURCE WHERE isViewed = 0 AND source IS NULL ORDER BY id DESC LIMIT 5"
    )
    suspend fun getFirstFiveNotReadedShort(): List<TransactionShort>


    @Query("DELETE FROM Transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM WebSocketMessages")
    suspend fun deleteAllWebSocketMessages()

    @Query("DELETE FROM WebSocketConnections")
    suspend fun deleteAllWebSocketConnections()

    suspend fun deleteAll() {
        deleteAllTransactions()
        deleteAllWebSocketMessages()
        deleteAllWebSocketConnections()
        emptyJournal()
    }

    @Query("SELECT $SHORT_COLUMNS FROM $SHORT_SOURCE WHERE t.id = :id")
    fun getShortById(id: Long): Flow<TransactionShort?>

    fun getChangesById(id: Long): Flow<TransactionShort?> =
        getShortById(id)
            .map { it?.copy(isViewed = true, webSocket = null) }
            .distinctUntilChanged()

    fun getById(id: Long): Flow<TransactionFull?> = getChangesById(id).map { getByIdSync(id) }

    @Query("SELECT id FROM Transactions ORDER BY sendTime DESC")
    suspend fun getAllIds(): List<Long>

    @Query("SELECT * FROM Transactions WHERE id = :id")
    suspend fun getByIdSync(id: Long?): TransactionFull?

    @Query("UPDATE Transactions SET isViewed = :isViewed WHERE id = :id")
    suspend fun updateViewed(id: Long, isViewed: Boolean): Int

    @Query("SELECT isViewed FROM Transactions WHERE id = :id")
    suspend fun isViewed(id: Long): Boolean?

    // A WebSocket still in use is kept however old its handshake is.
    @Query(
        "DELETE FROM Transactions WHERE sendTime < :thresholdTime AND (source IS NOT NULL) = :isMap AND id NOT IN (" +
                "SELECT transactionId FROM WebSocketConnections " +
                "WHERE closedTime IS NULL OR lastActivityTime >= :thresholdTime)"
    )
    suspend fun deleteOlderThan(thresholdTime: Long, isMap: Boolean): Int


    @OptIn(ExperimentalTime::class)
    @Query("DELETE FROM WebSocketMessages WHERE transactionId NOT IN (SELECT id FROM Transactions)")
    suspend fun deleteOrphanWebSocketMessages()

    @Query("DELETE FROM WebSocketConnections WHERE transactionId NOT IN (SELECT id FROM Transactions)")
    suspend fun deleteOrphanWebSocketConnections()

    @Query(
        "UPDATE WebSocketConnections SET closedTime = lastActivityTime, " +
                "failure = 'Connection lost: the app was restarted' " +
                "WHERE closedTime IS NULL AND transactionId IN (:ids)"
    )
    suspend fun closeLostWebSockets(ids: List<Long>)

    @Query(
        "SELECT t.id AS id, t.sessionIdentifier AS sessionIdentifier, t.sendTime AS sendTime " +
                "FROM Transactions t JOIN WebSocketConnections w ON w.transactionId = t.id " +
                "WHERE w.closedTime IS NULL AND t.sessionIdentifier != :sessionId"
    )
    suspend fun getOpenWebSocketsOfOtherSessions(sessionId: String): List<OpenWebSocket>

    suspend fun closeWebSocketsOfEndedSessions() {
        val lost = getOpenWebSocketsOfOtherSessions(SessionManager.sessionId)
            .filterNot { SessionManager.isAlive(it.sessionIdentifier, it.sendTime) }
        lost.map { it.id }.chunked(500).forEach { closeLostWebSockets(it) }
    }

    /** Removes the WebSocket activity of requests that were deleted. */
    suspend fun deleteOrphanWebSocketRows() {
        deleteOrphanWebSocketMessages()
        deleteOrphanWebSocketConnections()
    }

    suspend fun deleteAllWhichOlderThan(timestampInSeconds: Long, isMap: Boolean): Int {
        val miliseconds = timestampInSeconds * 1000
        val currentTime = Clock.System.now().toEpochMilliseconds()
        val thresholdTime = currentTime - miliseconds
        return deleteOlderThan(thresholdTime, isMap)
    }

    // A WebSocket's messages count toward its size.
    @Query(
        "SELECT t.id AS id, t.size + COALESCE(w.bytes, 0) AS size, t.sendTime AS sendTime " +
                "FROM Transactions t LEFT JOIN WebSocketConnections w ON w.transactionId = t.id " +
                "WHERE (t.source IS NOT NULL) = :isMap ORDER BY t.sendTime DESC"
    )
    suspend fun getAllForTrim(isMap: Boolean): List<TrimItem>

    @Query("DELETE FROM Transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)


    suspend fun trimToMaxSize(maxSizeBytes: Long, isMap: Boolean): Int {
        val rows = getAllForTrim(isMap)

        var total = 0L
        val toDelete = mutableListOf<Long>()

        for (row in rows) {
            total += row.size
            if (total > maxSizeBytes) {
                toDelete.add(row.id)
            }
        }
        toDelete.chunked(500).forEach { deleteByIds(it) }
        return toDelete.size
    }

    @Query("SELECT COUNT(*) FROM Transactions")
    suspend fun count(): Int

    @Query(
        "DELETE FROM Transactions WHERE id IN (" +
                "SELECT id FROM Transactions ORDER BY source IS NOT NULL, sendTime DESC LIMIT -1 OFFSET :maxRows" +
                ") AND id NOT IN (SELECT transactionId FROM WebSocketConnections WHERE closedTime IS NULL)"
    )
    suspend fun keepLast(maxRows: Int): Int

    suspend fun trimToMaxRows(maxRows: Int): Int = if (count() > maxRows) keepLast(maxRows) else 0
}

internal data class OpenWebSocket(val id: Long, val sessionIdentifier: String, val sendTime: Long)
