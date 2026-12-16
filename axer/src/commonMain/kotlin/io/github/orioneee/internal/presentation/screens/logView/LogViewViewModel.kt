package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.ui.platform.Clipboard
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.aakira.napier.LogLevel
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.logs_copied
import io.github.orioneee.axer.generated.resources.oops_something_went_wrong
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.extentions.successData
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import io.github.orioneee.internal.utils.DataExporter
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.seconds

expect suspend fun copyLogs(clipboard: Clipboard, logs: List<LogLine>)
internal class LogViewViewModel(
    private val dataProvider: AxerDataProvider,
) : ViewModel() {
    private var currentJob: Job? = null
    private val _selectedTags = MutableStateFlow<List<String>>(listOf())
    private val _selectedLevels = MutableStateFlow<List<LogLevel>>(listOf())
    private val _isExporting = MutableStateFlow(false)
    private val _firstExportPointId = MutableStateFlow<Long?>(null)
    private val _lastExportPointId = MutableStateFlow<Long?>(null)
    private val _isShowLoadingDialog = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    val selectedTags = _selectedTags.asStateFlow()
    val selectedLevels = _selectedLevels.asStateFlow()
    val isExporting = _isExporting.asStateFlow()
    val firstExportPointId = _firstExportPointId.asStateFlow()
    val lastExportPointId = _lastExportPointId.asStateFlow()

    @OptIn(FlowPreview::class)
    val isShowLoadingDialog = _isShowLoadingDialog.asStateFlow().debounce(100)

    @OptIn(FlowPreview::class)
    val logsState by lazy {
        dataProvider.getAllLogs()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(3.seconds),
                initialValue = DataState.Loading()
            )
    }
    val logs = logsState.successData().filterNotNull()
    val filtredLogs = combine(
        logs,
        _selectedTags,
        _selectedLevels,
        _searchQuery,
    ) { logs, selectedTags, selectedLevels, query ->
        logs.filter { log ->
            (selectedTags.isEmpty() || log.tag in selectedTags) &&
                    (selectedLevels.isEmpty() || log.level in selectedLevels) &&
                    (query.isBlank() || log.message.contains(query, ignoreCase = true) ||
                            log.tag?.contains(query, ignoreCase = true) == true)
        }
    }
    val selectedForExport = combine(
        filtredLogs,
        _firstExportPointId,
        _lastExportPointId
    ) { logs, firstExportPointId, lastExportPointId ->
        if (firstExportPointId == null || lastExportPointId == null) return@combine emptyList()
        val isPresentFirst = logs.any { it.id == firstExportPointId }
        val isPresentLast = logs.any { it.id == lastExportPointId }
        if (!isPresentFirst) {
            _firstExportPointId.value = null
        }
        if (!isPresentLast) {
            _lastExportPointId.value = null
        }
        if (!isPresentFirst || !isPresentLast) return@combine emptyList()
        val indexOfFirst = logs.indexOfFirst { it.id == firstExportPointId }.takeIf {
            it >= 0
        } ?: return@combine emptyList()
        val indexOfLast = logs.indexOfLast { it.id == lastExportPointId }.takeIf {
            it >= 0
        } ?: return@combine emptyList()
        logs.subList(
            fromIndex = min(indexOfFirst, indexOfLast),
            toIndex = (max(indexOfFirst, indexOfLast) + 1).coerceAtMost(logs.size)
        )
    }
    val tags = logs.map {
        it.mapNotNull { log -> log.tag }
            .distinct()
            .sortedBy { it }
    }
    val levels = logs.map {
        it.map { log -> log.level }
            .distinct()
            .sortedBy { it.ordinal }
    }

    fun toggleTag(tag: String) {
        _selectedTags.value = if (_selectedTags.value.contains(tag)) {
            _selectedTags.value - tag
        } else {
            _selectedTags.value + tag
        }
    }

    fun toggleLevel(level: LogLevel) {
        _selectedLevels.value = if (_selectedLevels.value.contains(level)) {
            _selectedLevels.value - level
        } else {
            _selectedLevels.value + level
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearFilters() {
        _selectedTags.value = listOf()
        _selectedLevels.value = listOf()
        _searchQuery.value = ""
    }

    fun clearTags() {
        _selectedTags.value = listOf()
    }

    fun clearLevels() {
        _selectedLevels.value = listOf()
    }

    fun clear() {
        currentJob = viewModelScope.launch {
            try {
                _isShowLoadingDialog.value = true
                val res = dataProvider.deleteAllLogs()
                res.onFailure {
                    SnackBarController.showSnackBar(text = "Failed to clear logs: ${it.message}")
                }
            } finally {
                _isShowLoadingDialog.value = false
            }
        }
    }

    fun onClickExport() {
        _isExporting.value = !_isExporting.value
        if (!_isExporting.value) {
            _firstExportPointId.value = null
            _lastExportPointId.value = null
        }
    }

    fun onClickCopy(
        clipboard: Clipboard,
    ) {
        currentJob = viewModelScope.launch {
            try {
                _isExporting.value = true
                val logs = selectedForExport.first()
                copyLogs(clipboard, logs)
                SnackBarController.showSnackBar(getString(Res.string.logs_copied))
            } catch (e: Exception) {
                SnackBarController.showSnackBar(getString(Res.string.oops_something_went_wrong, e.message ?: ""))
            } finally {
                _isShowLoadingDialog.value = false
                _isExporting.value = false
                _firstExportPointId.value = null
                _lastExportPointId.value = null
            }
        }
    }

    fun onSelectPoint(id: Long) {
        if (_firstExportPointId.value == id && _lastExportPointId.value == null) {
            return
        } else if (_lastExportPointId.value == id && _firstExportPointId.value == null) {
            return
        } else if (_firstExportPointId.value == null) {
            _firstExportPointId.value = id
        } else if (_lastExportPointId.value == null) {
            _lastExportPointId.value = id
        } else {
            _firstExportPointId.value = id
            _lastExportPointId.value = null
        }
    }

    fun onExport() {
        currentJob = viewModelScope.launch {
            try {
                _isExporting.value = true
                val logs = selectedForExport.first()
                DataExporter.exportLogs(logs)
            } catch (e: Exception) {
                // Handle export error, e.g., show a message to the user
            } finally {
                _isShowLoadingDialog.value = false
                _isExporting.value = false
                _firstExportPointId.value = null
                _lastExportPointId.value = null
            }
        }
    }

    fun cancelCurrentJob() {
        currentJob?.cancel()
        currentJob = null
        _isShowLoadingDialog.value = false
    }
}