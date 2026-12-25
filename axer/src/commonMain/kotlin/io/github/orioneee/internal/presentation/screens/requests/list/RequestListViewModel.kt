package io.github.orioneee.internal.presentation.screens.requests.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.data.RequestOrigin
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.successData
import io.github.orioneee.internal.presentation.screens.requests.mock.Mocking
import io.github.orioneee.internal.presentation.screens.requests.mock.mocking
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.utils.DataExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

expect fun onClearAllRequests()
internal class RequestListViewModel(
    private val dataProvider: AxerDataProvider
) : ViewModel() {
    private var currentRequestJob: Job? = null

    private val _selectedMethods = MutableStateFlow<List<String>>(emptyList())
    private val _selectedBodyType = MutableStateFlow<List<BodyType>>(emptyList())
    private val _searchQuery: MutableStateFlow<String> = MutableStateFlow("")
    private val _isShowLoadingDialog = MutableStateFlow(false)

    @OptIn(FlowPreview::class)
    val isShowLoadingDialog = _isShowLoadingDialog.asStateFlow().debounce(100)
    private val _requestsState by lazy {
        dataProvider.getAllRequests()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(3.seconds),
                initialValue = DataState.Loading()
            )
    }
    val requestsState = _requestsState

    private val storedRequests = requestsState.successData().filterNotNull()

    val showMaps = AxerSettings.showMapRequests.asFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), AxerSettings.showMapRequests.get())

    val mapRequestsCount = storedRequests.map { all -> all.count { it.source != null } }

    private val toggledModules = AxerSettings.toggledModules.asFlow().map(::parseModules)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), parseModules(AxerSettings.toggledModules.get()))

    val modules = combine(storedRequests, toggledModules) { all, toggled ->
        all.mapNotNull { it.origin }
            .filter { it.module != null }
            .groupBy { it.module.orEmpty() }
            .map { (name, origins) ->
                val isApp = origins.first().isApp
                RequestModule(name, isApp, origins.size, isShown = origins.first().isShown(toggled))
            }
            .sortedWith(compareBy({ !it.isApp }, { !it.name.startsWith(':') }, { it.name }))
    }

    val requests = combine(storedRequests, showMaps, toggledModules) { all, showMaps, toggled ->
        all.filter { (showMaps || it.source == null) && it.origin.isShown(toggled) }
    }

    fun toggleModule(module: RequestModule) {
        val toggled = parseModules(AxerSettings.toggledModules.get())
        saveModules(if (module.name in toggled) toggled - module.name else toggled + module.name)
    }

    fun showAllModules(modules: List<RequestModule>) = saveModules(
        parseModules(AxerSettings.toggledModules.get()) - modules.filter { it.isApp }.map { it.name }.toSet() +
                modules.filter { !it.isApp }.map { it.name }
    )

    fun showAppModule(modules: List<RequestModule>) =
        saveModules(parseModules(AxerSettings.toggledModules.get()) - modules.map { it.name }.toSet())

    private fun saveModules(modules: Set<String>) = AxerSettings.toggledModules.set(modules.joinToString("\n"))

    private fun parseModules(saved: String): Set<String> = saved.lineSequence().filter { it.isNotEmpty() }.toSet()

    private fun RequestOrigin?.isShown(toggled: Set<String>): Boolean =
        this?.module == null || isApp != (module in toggled)

    fun toggleMaps() = AxerSettings.showMapRequests.set(!AxerSettings.showMapRequests.get())

    val mocking: StateFlow<Mocking?> =
        dataProvider.mocking().stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), null)

    fun turnMocksOff() {
        val settings = mocking.value?.config?.settings ?: return
        viewModelScope.launch {
            dataProvider.saveMockSettings(settings.copy(isEnabled = false))
                .onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) }
        }
    }

    val methodFilters = requests.map {
        it.map { it.method }
            .distinct()
            .sortedBy { it }
            .takeIf { it.size > 1 } ?: emptyList()
    }
    val bodyTypeFilters = requests.map {
        it.map { it.responseDefaultType }
            .distinct()
            .sortedBy { it }
            .filterNotNull()
            .takeIf { it.size > 1 }
            ?: emptyList()
    }

    val selectedMethods = _selectedMethods.asStateFlow()
    val selectedBodyType = _selectedBodyType.asStateFlow()
    val searchQuery = _searchQuery.asStateFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** Resets method, body type and text filters at once. */
    fun clearFilters() {
        _selectedMethods.value = emptyList()
        _selectedBodyType.value = emptyList()
        _searchQuery.value = ""
    }

    val filteredRequests = combine(
        requests,
        _selectedMethods,
        _selectedBodyType,
        _searchQuery,
    ) { requests, selectedMethods, selectedBodyType, searchQuery ->
        val filteredByMethod = if (selectedMethods.isEmpty()) {
            requests
        } else {
            requests.filter { selectedMethods.contains(it.method) }
        }
        val filteredByType = if (selectedBodyType.isEmpty()) {
            filteredByMethod
        } else {
            filteredByMethod.filter {
                selectedBodyType.contains(it.responseDefaultType)
            }
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            filteredByType
        } else {
            filteredByType.filter {
                it.path.contains(query, ignoreCase = true) ||
                        it.host.contains(query, ignoreCase = true) ||
                        it.method.contains(query, ignoreCase = true) ||
                        it.responseStatus?.toString()?.contains(query) == true
            }
        }
    }


    fun toggleMethodFilter(method: String) {
        viewModelScope.launch {
            _selectedMethods.value = if (_selectedMethods.value.contains(method)) {
                _selectedMethods.value - method
            } else {
                _selectedMethods.value + method
            }
        }
    }

    fun toggleTypeFilter(filter: BodyType) {
        viewModelScope.launch {
            _selectedBodyType.value = if (_selectedBodyType.value.contains(filter)) {
                _selectedBodyType.value - filter
            } else {
                _selectedBodyType.value + filter
            }
        }
    }


    fun clearMethodFilters() {
        viewModelScope.launch {
            _selectedMethods.value = emptyList()
        }
    }

    fun clearTypeFilters() {
        viewModelScope.launch {
            _selectedBodyType.value = emptyList()
        }
    }

    fun clearAll() {
        currentRequestJob = viewModelScope.launch {
            try {
                _isShowLoadingDialog.value = true
                val res = dataProvider.deleteAllRequests()
                res.onFailure {
                    SnackBarController.showSnackBar(
                        text = "Error clearing requests: ${it.message}",
                    )
                }
                res.onSuccess {
                    onClearAllRequests()
                }
            } finally {
                _selectedMethods.value = emptyList()
                _selectedBodyType.value = emptyList()
                _searchQuery.value = ""
                _isShowLoadingDialog.value = false
            }
        }
    }

    fun exportAsHar() {
        currentRequestJob = viewModelScope.launch {
            try {
                _isShowLoadingDialog.value = true
                withContext(Dispatchers.IO) {
                    DataExporter.exportHarStreaming(
                        dataProvider.getDataForExportAsHar().filter {
                            (showMaps.value || it.request.source == null) && it.request.origin.isShown(toggledModules.value)
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                SnackBarController.showSnackBar(text = "Error exporting requests: ${e.message}")
            } finally {
                _isShowLoadingDialog.value = false
            }
        }
    }

    fun cancelCurrentJob(){
        currentRequestJob?.cancel()
        currentRequestJob = null
        _isShowLoadingDialog.value = false
    }
}