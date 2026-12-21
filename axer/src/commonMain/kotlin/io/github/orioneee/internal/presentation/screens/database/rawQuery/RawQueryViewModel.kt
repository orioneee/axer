package io.github.orioneee.internal.presentation.screens.database.rawQuery

import io.github.orioneee.internal.utils.DataExporter
import io.github.orioneee.internal.utils.toCsv
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.database.SchemaItem
import io.github.orioneee.internal.domain.database.SortColumn
import io.github.orioneee.internal.domain.database.Table
import io.github.orioneee.internal.domain.other.DataState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
internal class RawQueryViewModel(
    private val provider: AxerDataProvider,
    private val name: String,
) : ViewModel() {
    private var currentJob: Job? = null
    private val _currentQuery = MutableStateFlow("")
    val currentQuery = _currentQuery.asStateFlow()

    private val _queryResponse = MutableStateFlow(
        Result.success(
            QueryResponse(
                rows = emptyList(),
                schema = emptyList()
            )
        )
    )
    val queryResponse = _queryResponse.asStateFlow()

    private val _loading = MutableStateFlow(false)
    private val _history = MutableStateFlow<List<String>>(emptyList())

    /** Queries run in this session, newest first. */
    val history = _history.asStateFlow()
    val loading = _loading.asStateFlow()

    /** Tables (with columns) of this database, for SQL completion. */
    val tables = provider.getDatabases()
        .filterIsInstance<DataState.Success<List<DatabaseWrapped>>>()
        .map { state -> state.data.firstOrNull { it.name == name }?.tables.orEmpty() }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<Table>())


    private val _sortColumn = MutableStateFlow<SortColumn?>(null)
    val sortColumn = _sortColumn.asStateFlow()

    fun setQuery(query: String) {
        _currentQuery.tryEmit(query)
    }

    fun executeQuery() {
        currentJob?.cancel()
        currentJob = viewModelScope.launch(Dispatchers.IO) {
            val scope = this
            val query = _currentQuery.value
            if (query.isBlank()) return@launch
            val trimmed = query.trim()
            _history.value = (listOf(trimmed) + _history.value.filter { it != trimmed }).take(MAX_HISTORY)
            _loading.value = true
            // The old result stays until the new one arrives and replaces it in one step:
            // no forced pause and no clearing, which made every run flash spinner/history.
            // Writes come back once (with a "rows affected" result); reads keep
            // updating while the database changes.
            provider.executeRawQueryAndGetUpdates(
                file = name,
                query = query
            ).collect { res ->
                if (scope.isActive) {
                    _loading.value = false
                    _queryResponse.value = res
                }
            }
            _loading.value = false
        }
    }

    fun exportCsv() {
        val data = _queryResponse.value.getOrNull() ?: return
        viewModelScope.launch(Dispatchers.IO) { DataExporter.exportText(data.toCsv(), "query.csv") }
    }

    fun onClickSortColumn(
        schemaItem: SchemaItem
    ) {
        val currentSort = _sortColumn.value
        if (currentSort != null && currentSort.schemaItem.name == schemaItem.name) {
            _sortColumn.value = currentSort.copy(isDescending = !currentSort.isDescending)
        } else {
            val currentSchema = _queryResponse.value.getOrNull()?.schema ?: return
            val index = currentSchema.indexOfFirst { it.name == schemaItem.name }
            _sortColumn.value = SortColumn(
                index = index,
                schemaItem = schemaItem,
                isDescending = true
            )
        }
    }

    private companion object {
        const val MAX_HISTORY = 20
    }

    fun cancelCurrentJob() {
        currentJob?.cancel()
        currentJob = null
        _loading.value = false
    }
}