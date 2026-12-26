package io.github.orioneee.internal

import io.github.orioneee.internal.domain.database.SqlQuery
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.isAxerServerRunning
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage

import io.github.orioneee.internal.domain.database.DatabaseData
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.exceptions.SessionException
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.storage.kv.StorageMonitor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.catch
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.mock.MockStore
import io.github.orioneee.internal.domain.other.EnabledFeathers
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.processors.RoomReader
import io.github.orioneee.internal.room.AxerDatabase
import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import io.github.orioneee.internal.utils.HarSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart

internal class LocalAxerDataProvider(
    database: AxerDatabase
) : AxerDataProvider {
    override val isLocal: Boolean get() = true
    private val requestDao = database.getRequestDao()
    private val exceptionDao = database.getAxerExceptionDao()
    private val logDao = database.getLogsDao()
    private val webSocketDao = database.getWebSocketDao()

    private val reader = RoomReader()

    override fun getAllRequests(): Flow<DataState<List<TransactionShort>>> =
        requestDao.getAllShort().map {
            val state: DataState<List<TransactionShort>> = DataState.Success(it)
            state
        }.onStart {
            emit(DataState.Loading())
        }

    override fun getDataForExportAsHar(): Flow<HarSource> = flow {
        for (id in requestDao.getAllIds()) {
            val request = requestDao.getByIdSync(id) ?: continue
            emit(HarSource(request, if (request.isWebSocket) webSocketDao.getMessagesSync(id) else null))
        }
    }

    override fun getRequestById(id: Long): Flow<DataState<TransactionFull?>> =
        requestDao.getById(id)
            .map {
            val state: DataState<TransactionFull?> = DataState.Success(it)
            state
        }.onStart {
            emit(DataState.Loading())
        }

    override fun getWebSocketConnection(id: Long): Flow<DataState<WebSocketConnection?>> =
        webSocketDao.getConnection(id)
            .distinctUntilChanged()
            .map<WebSocketConnection?, DataState<WebSocketConnection?>> { DataState.Success(it) }
            .onStart { emit(DataState.Loading()) }

    override fun getWebSocketMessages(id: Long): Flow<DataState<List<WebSocketMessage>>> =
        webSocketDao.getMessages(id)
            .map<List<WebSocketMessage>, DataState<List<WebSocketMessage>>> { DataState.Success(it) }
            .onStart { emit(DataState.Loading()) }

    override suspend fun markAsViewed(id: Long): Result<Unit> {
        try {
            if (requestDao.updateViewed(id, true) > 0) {
                return Result.success(Unit)
            } else {
                return Result.failure(IllegalArgumentException("Request with id $id not found"))
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    override suspend fun deleteAllRequests(): Result<String> {
        try {
            requestDao.deleteAll()
            return Result.success("All requests deleted successfully.")
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    override fun getAllExceptions(): Flow<DataState<List<AxerException>>> =
        exceptionDao.getAll().map {
            val state: DataState<List<AxerException>> = DataState.Success(it)
            state
        }.onStart {
            emit(DataState.Loading())
        }

    override suspend fun getSessionEventsByException(id: Long): Result<SessionException> {
        return try {
            val events = exceptionDao.getSessionEvents(id)
                ?: throw IllegalArgumentException("Exception with id $id not found")
            Result.success(events)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    override suspend fun deleteAllExceptions(): Result<Unit> {
        try {
            exceptionDao.deleteAll()
            return Result.success(Unit)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    override fun getStorages(): Flow<DataState<List<KeyValueStoreInfo>>> =
        StorageMonitor.stores().asDataState()

    override fun getStorageEntries(storeId: String): Flow<DataState<List<StorageEntry>>> =
        StorageMonitor.entries(storeId).asDataState()

    override fun getStorageHistory(storeId: String?): Flow<DataState<List<StorageChange>>> =
        StorageMonitor.history
            .map { all -> if (storeId == null) all else all.filter { it.storeId == storeId } }
            .asDataState()

    override suspend fun setStorageValue(edit: StorageEdit): Result<Unit> = runCatching {
        StorageMonitor.set(edit.storeId, edit.key, edit.type, edit.value)
    }

    override suspend fun deleteStorageKey(storeId: String, key: String): Result<Unit> = runCatching {
        StorageMonitor.remove(storeId, key)
    }

    override suspend fun revealStorageValue(storeId: String, key: String): Result<StorageEntry> = runCatching {
        StorageMonitor.reveal(storeId, key)
    }

    override suspend fun clearStorageHistory(storeId: String?): Result<Unit> =
        runCatching { StorageMonitor.clearHistory(storeId) }

    override fun getMocks(): Flow<DataState<MockConfig>> = MockStore.config.asDataState()

    override suspend fun saveMockRule(rule: MockRule): Result<Unit> = runCatching { MockStore.save(rule) }

    override suspend fun deleteMockRule(id: String): Result<Unit> = runCatching { MockStore.delete(id) }

    override suspend fun saveMockSettings(settings: MockSettings): Result<Unit> = runCatching { MockStore.save(settings) }

    override fun getAllLogs(): Flow<DataState<List<LogLine>>> =
        logDao.getAll().map {
            val state: DataState<List<LogLine>> = DataState.Success(it)
            state
        }.onStart {
            emit(DataState.Loading())
        }

    override suspend fun deleteAllLogs(): Result<Unit> {
        try {
            logDao.clear()
            return Result.success(Unit)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    /** Releases inspector connections; call when the UI using this provider goes away. */
    fun release() = reader.release()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun getDatabases(): Flow<DataState<List<DatabaseWrapped>>> {
        val initial = flow {
            val state: DataState<List<DatabaseWrapped>> =
                DataState.Success(reader.getTablesFromAllDatabase())
            emit(state)
        }

        val updates = reader.axerDriver.changeDataFlow
            .flatMapLatest {
                flow {
                    val state: DataState<List<DatabaseWrapped>> =
                        DataState.Success(reader.getTablesFromAllDatabase())
                    emit(state)
                }.inspectorErrors()
            }

        return merge(initial.inspectorErrors(), updates).onStart {
            emit(DataState.Loading())
        }
    }


    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun getDatabaseContent(
        file: String,
        tableName: String,
        page: Int,
        pageSize: Int,
        sortColumn: String?,
        isDescending: Boolean,
    ): Flow<DataState<DatabaseData>> {
        val initial = flow {
            val content = reader.getTableContent(file, tableName, page, pageSize, sortColumn, isDescending)
            val schema = reader.getTableSchema(file, tableName)
            val size = reader.getTableSize(file, tableName)
            emit(DataState.Success(DatabaseData(schema, content, size)))
        }

        val updates = reader.axerDriver.changeDataFlow
            .flatMapLatest {
                flow {
                    val content = reader.getTableContent(file, tableName, page, pageSize, sortColumn, isDescending)
                    val schema = reader.getTableSchema(file, tableName)
                    val size = reader.getTableSize(file, tableName)
                    val state: DataState<DatabaseData> =
                        DataState.Success(DatabaseData(schema, content, size))
                    emit(state)
                }.inspectorErrors()
            }

        return merge(initial.inspectorErrors(), updates).onStart {
            emit(DataState.Loading())
        }
    }


    override suspend fun clearTable(file: String, tableName: String): Result<String> {
        try {
            reader.clearTable(file, tableName)
            return Result.success("Table $tableName in file $file cleared successfully.")
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    @OptIn(FlowPreview::class)
    override fun getAllQueries(): Flow<DataState<SqlQuery>> {
        return reader.axerDriver.allQueryFlow
            .map { query ->
                DataState.Success(query)
            }
    }

    override suspend fun updateCell(
        file: String,
        tableName: String,
        editableItem: EditableRowItem
    ): Result<Unit> {
        try {
            reader.updateCell(
                file = file,
                tableName = tableName,
                editableItem = editableItem
            )
            return Result.success(Unit)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    override suspend fun deleteRow(
        file: String,
        tableName: String,
        row: RowItem
    ): Result<Unit> {
        try {
            reader.deleteRow(
                file = file,
                tableName = tableName,
                row = row
            )
            return Result.success(Unit)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    override suspend fun executeRawQuery(file: String, query: String): Result<Unit> {
        try {
            reader.executeRawQuery(file, query)
            return Result.success(Unit)
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    /** Runs the query once; only read-only queries are re-run when the database changes. */
    override fun executeRawQueryAndGetUpdates(
        file: String,
        query: String
    ): Flow<Result<QueryResponse>> = flow {
        val first = runCatching { reader.executeRawQuery(file, query) }
        emit(first.map { it.response })
        if (first.getOrNull()?.isReadOnly != true) return@flow
        reader.axerDriver.changeDataFlow.collect {
            emit(runCatching { reader.executeRawQuery(file, query).response })
        }
    }

    override fun isConnected(): Flow<Boolean> = MutableStateFlow(true)
    override fun getEnabledFeatures(): Flow<DataState<EnabledFeathers>> {
        return combine(
            AxerSettings.enableRequestMonitor.asFlow(),
            AxerSettings.enableExceptionMonitor.asFlow(),
            AxerSettings.enableLogMonitor.asFlow(),
            AxerSettings.enableDatabaseMonitor.asFlow(),
            AxerSettings.enableStorageMonitor.asFlow(),
        ) { request, exception, log, database, storage ->
            EnabledFeathers(
                isEnabledRequests = request,
                isEnabledExceptions = exception,
                isEnabledLogs = log,
                isEnabledDatabase = database,
                isReadOnly = false,
                isEnabledStorage = storage,
                isMockingSupported = true,
            )
        }.map {
            DataState.Success(it)
        }
    }


    override fun isServerRunning(): Flow<AxerServerStatus> = getAxerServerStatus()
}

fun getAxerServerStatus(): Flow<AxerServerStatus> = isAxerServerRunning

/**
 * Inspector errors (bad SQL, locked database, missing file…) must never crash the
 * host app: they become an Error state (and a snackbar for screens that only
 * render data).
 */
private fun <T> Flow<DataState<T>>.inspectorErrors(): Flow<DataState<T>> = catch { e ->
    if (e is kotlinx.coroutines.CancellationException) throw e
    val message = "Database error: ${e.message}"
    io.github.orioneee.internal.snackbarProcessor.SnackBarController.showSnackBar(text = message)
    emit(DataState.Error(message))
}

private fun <T> Flow<T>.asDataState(): Flow<DataState<T>> =
    map<T, DataState<T>> { DataState.Success(it) }
        .onStart { emit(DataState.Loading()) }
        .catch { e -> emit(DataState.Error(e.message ?: e.toString())) }
