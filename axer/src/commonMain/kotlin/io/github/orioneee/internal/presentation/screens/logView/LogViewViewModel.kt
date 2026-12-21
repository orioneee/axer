package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.runtime.Immutable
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
import io.github.orioneee.internal.logger.formateAsDay
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import io.github.orioneee.internal.utils.DataExporter
import io.github.orioneee.internal.utils.copyText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.seconds

@Immutable
internal data class LogRange(val anchor: Long, val end: Long) {
    operator fun contains(id: Long) = id in minOf(anchor, end)..maxOf(anchor, end)

    fun extendedTo(id: Long): LogRange? = when {
        anchor != end -> LogRange(id, id)
        anchor == id -> null
        else -> LogRange(anchor, id)
    }
}

@Immutable
internal sealed interface LogItem {
    val key: Any

    class Line(val log: LogLine) : LogItem {
        override val key: Any get() = log.id
    }

    class Divider(newerId: Long, val day: String, val isLaunch: Boolean) : LogItem {
        override val key: Any = "divider:$newerId"
    }
}

internal fun logItems(logs: List<LogLine>): List<LogItem> = buildList(logs.size) {
    var day = ""
    logs.forEachIndexed { index, log ->
        val newer = logs.getOrNull(index - 1)
        val isLaunch = newer != null && newer.sessionIdentifier != log.sessionIdentifier
        val nextDay = if (newer == null || newer.time / SAME_DAY_SPAN_MS != log.time / SAME_DAY_SPAN_MS) log.time.formateAsDay() else day
        if (newer != null && (isLaunch || nextDay != day)) add(LogItem.Divider(newer.id, day, isLaunch))
        day = nextDay
        add(LogItem.Line(log))
    }
}

private const val SAME_DAY_SPAN_MS = 15 * 60_000L

internal class LogViewViewModel(
    private val dataProvider: AxerDataProvider,
) : ViewModel() {
    private var currentJob: Job? = null
    private val _selectedTags = MutableStateFlow<List<String>>(listOf())
    private val _selectedLevels = MutableStateFlow<List<LogLevel>>(listOf())
    private val _selection = MutableStateFlow<LogRange?>(null)
    private val _isShowLoadingDialog = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    val selectedTags = _selectedTags.asStateFlow()
    val selectedLevels = _selectedLevels.asStateFlow()
    val selection = _selection.asStateFlow()

    @OptIn(FlowPreview::class)
    val isShowLoadingDialog = _isShowLoadingDialog.asStateFlow().debounce(100)

    val logsState by lazy {
        dataProvider.getAllLogs()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(3.seconds),
                initialValue = DataState.Loading()
            )
    }
    val logs = logsState.successData().filterNotNull()
    val filteredLogs = combine(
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
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), null)
    val items = filteredLogs.filterNotNull()
        .map(::logItems)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), null)
    val selectedCount = combine(filteredLogs, _selection) { logs, range ->
        if (range == null) 0 else logs.orEmpty().count { it.id in range }
    }.flowOn(Dispatchers.Default)
    val tags = logs.map {
        it.mapNotNullTo(HashSet()) { log -> log.tag?.takeIf(String::isNotBlank) }.sorted()
    }.flowOn(Dispatchers.Default)
    val levels = logs.map {
        it.mapTo(HashSet()) { log -> log.level }.sorted()
    }.flowOn(Dispatchers.Default)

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
        clearTags()
        clearLevels()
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
                clearSelection()
                val res = dataProvider.deleteAllLogs()
                res.onFailure {
                    SnackBarController.showSnackBar(text = "Failed to clear logs: ${it.message}")
                }
            } finally {
                _isShowLoadingDialog.value = false
            }
        }
    }

    fun selectLine(id: Long) {
        val current = _selection.value
        _selection.value = if (current == null) LogRange(id, id) else current.extendedTo(id)
    }

    fun clearSelection() {
        _selection.value = null
    }

    fun copy() = share { logs ->
        val text = withContext(Dispatchers.Default) { logs.joinToString("\n") }
        copyText(text)
        SnackBarController.showSnackBar(getString(Res.string.logs_copied))
    }

    fun save() = share { logs -> withContext(Dispatchers.IO) { DataExporter.exportLogs(logs) } }

    private fun share(action: suspend (List<LogLine>) -> Unit) {
        val range = _selection.value
        val visible = filteredLogs.value.orEmpty()
        val selected = if (range == null) emptyList() else visible.filter { it.id in range }
        val logs = selected.ifEmpty { visible }.asReversed()
        currentJob = viewModelScope.launch {
            try {
                action(logs)
                clearSelection()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SnackBarController.showSnackBar(getString(Res.string.oops_something_went_wrong, e.message ?: ""))
            }
        }
    }

    fun cancelCurrentJob() {
        currentJob?.cancel()
        currentJob = null
        _isShowLoadingDialog.value = false
    }
}
