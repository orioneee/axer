package io.github.orioneee

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.orioneee.internal.domain.database.SqlQuery
import io.github.orioneee.internal.room.AxerSQLiteConnection
import io.github.orioneee.internal.room.InspectorOpener
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update

class AxerBundledSQLiteDriver private constructor() : SQLiteDriver {
    internal val driver = BundledSQLiteDriver()

    /** Database files opened by the host app. Thread-safe (updated atomically). */
    private val _dbFiles = MutableStateFlow<Set<String>>(emptySet())
    internal val dbFiles: Set<String> get() = _dbFiles.value

    /** How the inspector opens files the host registered itself; other files go through [driver]. */
    private val registeredOpeners = MutableStateFlow<Map<String, InspectorOpener>>(emptyMap())

    internal fun register(fileName: String, opener: InspectorOpener) {
        registeredOpeners.update { it + (fileName to opener) }
        _dbFiles.update { it + fileName }
        _changeDataFlow.tryEmit(fileName)
    }

    internal fun openForInspection(fileName: String, flags: Int): SQLiteConnection =
        registeredOpeners.value[fileName]?.open(fileName, flags) ?: driver.open(fileName, flags)

    /** A listener that falls behind skips to the latest queries; the others still get all of them. */
    internal val allQueryFlow = MutableSharedFlow<SqlQuery>(
        extraBufferCapacity = 1_000,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    internal val _changeDataFlow = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    @OptIn(FlowPreview::class)
    internal val changeDataFlow = _changeDataFlow.asSharedFlow().sample(500)

    override fun open(fileName: String): SQLiteConnection = connect(fileName, driver.open(fileName), opener = null)

    internal fun connect(fileName: String, connection: SQLiteConnection, opener: InspectorOpener?): SQLiteConnection {
        if (opener != null && fileName !in registeredOpeners.value) {
            registeredOpeners.update { if (fileName in it) it else it + (fileName to opener) }
        }
        if (fileName !in _dbFiles.value) {
            _dbFiles.update { it + fileName }
            _changeDataFlow.tryEmit(fileName)
        }
        return AxerSQLiteConnection(
            connection = connection,
            isQueryLogEnabled = { allQueryFlow.subscriptionCount.value > 0 },
            onQuery = { query -> allQueryFlow.tryEmit(query) },
            onChangeData = { _changeDataFlow.tryEmit(fileName) },
        )
    }

    companion object {
        internal val instance: AxerBundledSQLiteDriver by lazy {
            AxerBundledSQLiteDriver()
        }

        fun getInstance(): SQLiteDriver {
            return instance
        }
    }
}
