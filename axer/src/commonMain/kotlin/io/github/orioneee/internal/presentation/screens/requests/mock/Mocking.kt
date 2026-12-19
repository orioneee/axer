package io.github.orioneee.internal.presentation.screens.requests.mock

import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.extentions.successData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal data class Mocking(val config: MockConfig, val canEdit: Boolean)

/** Null while loading, and for a device whose Axer is too old to mock. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun AxerDataProvider.mocking(): Flow<Mocking?> =
    getEnabledFeatures().successData().filterNotNull()
        .map { it.isMockingSupported to !it.isReadOnly }
        .distinctUntilChanged()
        .flatMapLatest { (isSupported, canEdit) ->
            if (isSupported) getMocks().successData().map { config -> config?.let { Mocking(it, canEdit) } } else flowOf(null)
        }
