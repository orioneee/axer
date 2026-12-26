package io.github.orioneee.internal

import io.github.orioneee.internal.domain.database.SqlQuery
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.database.DatabaseData
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.exceptions.SessionException
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.other.EnabledFeathers
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.utils.HarSource
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.presentation.screens.database.TableDetailsViewModel
import kotlinx.coroutines.flow.Flow


interface AxerDataProvider {
    fun getAllRequests(): Flow<DataState<List<TransactionShort>>>
    fun getDataForExportAsHar(): Flow<HarSource>
    fun getRequestById(id: Long): Flow<DataState<TransactionFull?>>

    /** The WebSocket opened by request [id]; null for HTTP requests and failed handshakes. */
    fun getWebSocketConnection(id: Long): Flow<DataState<WebSocketConnection?>>

    /** The kept messages of the WebSocket opened by request [id], oldest first. */
    fun getWebSocketMessages(id: Long): Flow<DataState<List<WebSocketMessage>>>
    suspend fun markAsViewed(id: Long): Result<Unit>
    suspend fun deleteAllRequests(): Result<String>

    fun getAllExceptions(): Flow<DataState<List<AxerException>>>
    suspend fun getSessionEventsByException(id: Long): Result<SessionException>
    suspend fun deleteAllExceptions(): Result<Unit>

    fun getStorages(): Flow<DataState<List<KeyValueStoreInfo>>>
    fun getStorageEntries(storeId: String): Flow<DataState<List<StorageEntry>>>
    /** Changes seen this session, oldest first; all stores when [storeId] is null. */
    fun getStorageHistory(storeId: String?): Flow<DataState<List<StorageChange>>>
    suspend fun setStorageValue(edit: StorageEdit): Result<Unit>
    suspend fun deleteStorageKey(storeId: String, key: String): Result<Unit>
    /** Reads a locked value (a Keychain item behind Face ID), asking the user if needed. */
    suspend fun revealStorageValue(storeId: String, key: String): Result<StorageEntry>
    suspend fun clearStorageHistory(storeId: String?): Result<Unit>

    /** The rules that change the app's traffic. Only when [EnabledFeathers.isMockingSupported]. */
    fun getMocks(): Flow<DataState<MockConfig>>
    /** Replaces the rule with the same id, or adds a new one on top. */
    suspend fun saveMockRule(rule: MockRule): Result<Unit>
    suspend fun deleteMockRule(id: String): Result<Unit>
    suspend fun saveMockSettings(settings: MockSettings): Result<Unit>

    fun getAllLogs(): Flow<DataState<List<LogLine>>>
    suspend fun deleteAllLogs(): Result<Unit>

    fun getDatabases(): Flow<DataState<List<DatabaseWrapped>>>
    fun getDatabaseContent(
        file: String,
        tableName: String,
        page: Int = 0,
        pageSize: Int = TableDetailsViewModel.PAGE_SIZE,
        sortColumn: String? = null,
        isDescending: Boolean = false,
    ): Flow<DataState<DatabaseData>>

    suspend fun clearTable(
        file: String,
        tableName: String,
    ): Result<String>

    fun getAllQueries(): Flow<DataState<SqlQuery>>

    suspend fun updateCell(file: String, tableName: String, editableItem: EditableRowItem): Result<Unit>
    suspend fun deleteRow(file: String, tableName: String, row: RowItem): Result<Unit>

    suspend fun executeRawQuery(
        file: String,
        query: String,
    ): Result<Unit>

    fun executeRawQueryAndGetUpdates(
        file: String,
        query: String,
    ): Flow<Result<QueryResponse>>

    fun isConnected(): Flow<Boolean>

    fun getEnabledFeatures(): Flow<DataState<EnabledFeathers>>

    fun isServerRunning(): Flow<AxerServerStatus>

    /** True for this process's own data, false for a remote device. */
    val isLocal: Boolean get() = false
}