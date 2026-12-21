package io.github.orioneee.internal.presentation.screens.database.allQueries

import io.github.orioneee.internal.domain.database.SqlQuery
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.extentions.successData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

internal class AllQueriesViewModel(
    provider: AxerDataProvider
) : ViewModel() {
    val allQueryFlow = MutableStateFlow<List<SqlQuery>>(listOf())
    private val _isPaused = MutableStateFlow(false)

    /** While paused, new queries are dropped so the list holds still for reading. */
    val isPaused = _isPaused.asStateFlow()

    fun togglePause() {
        _isPaused.value = !_isPaused.value
    }


    init {
        provider.getAllQueries()
            .successData()
            // Collected directly: a StateFlow would drop queries that arrive in a burst
            // and repeats of the same statement.
            .filterNotNull()
            .onEach {
                if (_isPaused.value) return@onEach
                val currentQueries = allQueryFlow.value
                val newQueries = listOf(it) + currentQueries.take(MAX_QUERIES - 1)
                allQueryFlow.value = newQueries
            }
            .launchIn(viewModelScope)
    }

    private companion object {
        const val MAX_QUERIES = 1_000
    }

    fun clearQueries() {
        allQueryFlow.value = listOf()
    }
}
