package io.github.orioneee.internal.presentation.screens.database

import io.github.orioneee.internal.utils.DataExporter
import io.github.orioneee.internal.utils.toCsv
import kotlinx.coroutines.flow.first
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.RoomCell
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.database.SchemaItem
import io.github.orioneee.internal.domain.database.SortColumn
import io.github.orioneee.internal.extentions.successData
import io.github.orioneee.internal.logger.getPlatformStackTrace
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
internal class TableDetailsViewModel(
    private val dataProvider: AxerDataProvider,
    private val file: String,
    private val tableName: String,
) : ViewModel() {
    companion object {
        const val PAGE_SIZE = 20
    }

    private var currentJob: Job? = null


    private val _tableSchema = MutableStateFlow<List<SchemaItem>>(emptyList())
    val tableSchema = _tableSchema.asStateFlow()

    private val _sortColumn = MutableStateFlow<SortColumn?>(null)
    val sortColumn = _sortColumn.asStateFlow()

    private val _currentPage = MutableStateFlow<Int>(0)
    val currentPage = _currentPage.asStateFlow()

    private val _totalTotalItems = MutableStateFlow<Int>(0)
    val totalItems = _totalTotalItems.asStateFlow()

    private val _itemsOnPage = MutableStateFlow<List<List<RoomCell?>>>(emptyList())
    // Sorting is done by the database (ORDER BY) so it covers the whole table, not one page.
    val tableContent = combine(
        _itemsOnPage,
        _tableSchema
    ) { content, schema ->
        if (content.isEmpty() || schema.isEmpty()) {
            return@combine emptyList<RowItem>()
        }
        content.map { row -> RowItem(cells = row, schema = schema) }
    }

    private val _isUpdatingCell = MutableStateFlow<Boolean>(false)
    val isUpdatingCell = _isUpdatingCell.asSharedFlow()

    private val _editableRowItem = MutableStateFlow<EditableRowItem?>(null)
    val editableRowItem = _editableRowItem.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun updateFlow() {
        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            dataProvider.getDatabaseContent(
                file = file,
                tableName = tableName,
                page = _currentPage.value,
                pageSize = PAGE_SIZE,
                sortColumn = _sortColumn.value?.schemaItem?.name,
                isDescending = _sortColumn.value?.isDescending ?: false,
            ).successData()
                .stateIn(
                    scope = viewModelScope,
                    started = kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
                    initialValue = null
                )
                .filterNotNull()
                .collect {
                    val (schema, content, totalItems) = it
                    _tableSchema.value = schema
                    _itemsOnPage.value = content
                    _totalTotalItems.value = totalItems
                }
        }
    }

    fun exportCsv() {
        viewModelScope.launch(Dispatchers.IO) {
            dataProvider.executeRawQueryAndGetUpdates(file, "SELECT * FROM \"${tableName.replace("\"", "\"\"")}\"")
                .first()
                .onSuccess {
                    DataExporter.exportText(it.toCsv(), "$tableName.csv")
                    if (it.isTruncated) _message.value = "Exported the first ${it.rows.size} rows"
                }
                .onFailure { _message.value = it.message }
        }
    }

    fun clearTable() {
        viewModelScope.launch {
            try {
                _editableRowItem.value = null
                val res = dataProvider.clearTable(
                    file = file,
                    tableName = tableName
                )
                res.onFailure {
                    SnackBarController.showSnackBar(text = "Failed to clear table: ${it.message}")
                }
            } catch (e: Exception) {
            }
        }
    }

    init {
        updateFlow()
    }

    fun updateCell(
        editableItem: EditableRowItem
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isUpdatingCell.value = true
            try {
                val res = dataProvider.updateCell(
                    file = file,
                    tableName = tableName,
                    editableItem = editableItem
                )
                res.onFailure {
                    _message.value = "Failed to update cell: ${it.message}"
                    return@onFailure
                }
                res.onSuccess {
                    _message.value = "Cell updated successfully"
                }
            } catch (e: Exception) {
                _message.value = e.getPlatformStackTrace().substringBefore("\n")
            } finally {
                _isUpdatingCell.value = false
                _editableRowItem.value = null
            }
        }
    }

    fun onSelectItem(editableItem: EditableRowItem?) {
        _editableRowItem.value = editableItem
    }

    fun onEditableItemChanged(editableItem: EditableRowItem?) {
        _editableRowItem.value = editableItem
    }

    fun onHandledError() {
        _message.value = null
    }

    fun deleteRow(
        rowItem: RowItem
    ) {
        viewModelScope.launch {
            try {
                _editableRowItem.value?.let {
                    if (it.item == rowItem) {
                        _editableRowItem.value = null
                    }
                }
                val res = dataProvider.deleteRow(
                    file = file,
                    tableName = tableName,
                    row = rowItem
                )
                res.onFailure {
                    SnackBarController.showSnackBar(text = "Failed to delete row: ${it.message}")
                }
                res.onSuccess {
                    _message.value = "Row deleted successfully"
                }
            } catch (e: Exception) {
                _message.value = e.getPlatformStackTrace().substringBefore("\n")

            }
        }
    }

    fun onClickSortColumn(
        schemaItem: SchemaItem
    ) {
        val currentSort = _sortColumn.value
        if (currentSort != null && currentSort.schemaItem.name == schemaItem.name) {
            _sortColumn.value = currentSort.copy(isDescending = !currentSort.isDescending)
        } else {
            val currentSchema = _tableSchema.value
            val index = currentSchema.indexOfFirst { it.name == schemaItem.name }
            _sortColumn.value = SortColumn(
                index = index,
                schemaItem = schemaItem,
                isDescending = true
            )
        }
        updateFlow()
    }

    fun setPage(
        page: Int
    ) {
        if (page != _currentPage.value) {
            _currentPage.value = page
            updateFlow()
        }
    }
}