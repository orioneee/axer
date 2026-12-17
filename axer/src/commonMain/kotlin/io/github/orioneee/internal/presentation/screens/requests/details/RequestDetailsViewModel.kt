package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.extentions.successData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

internal class RequestDetailsViewModel(
    private val dataProvider: AxerDataProvider,
    requestId: Long
) : ViewModel() {
    private val _requestByIDState by lazy {
        dataProvider.getRequestById(requestId)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(3.seconds),
                DataState.Loading()
            )
    }
    val requestByIDState = _requestByIDState
    val requestByID = requestByIDState.successData()

    // Only collected for WebSockets.
    val webSocketConnection by lazy {
        dataProvider.getWebSocketConnection(requestId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), DataState.Loading())
    }
    val webSocketMessages by lazy {
        dataProvider.getWebSocketMessages(requestId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3.seconds), DataState.Loading())
    }

    fun onViewed(transaction: Transaction) {
        viewModelScope.launch(Dispatchers.IO) {
            if (transaction.isViewed) return@launch
            dataProvider.markAsViewed(transaction.id)
        }
    }
}