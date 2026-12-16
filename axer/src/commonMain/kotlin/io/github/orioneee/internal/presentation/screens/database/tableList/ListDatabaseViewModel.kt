package io.github.orioneee.internal.presentation.screens.database.tableList

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.other.DataState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
internal class ListDatabaseViewModel(
    dataProvider: AxerDataProvider,
) : ViewModel() {

    // getDatabases() starts with Loading on every subscription. The state already starts
    // as Loading, so later ones only matter on return to the screen (after 3 s away),
    // where they swapped the list for a spinner until the same data came back.
    val databases = dataProvider.getDatabases()
        .filterNot { it is DataState.Loading }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(3.seconds),
            initialValue = DataState.Loading()
        )
}