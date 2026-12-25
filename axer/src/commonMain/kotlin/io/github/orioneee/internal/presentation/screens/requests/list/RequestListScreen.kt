package io.github.orioneee.internal.presentation.screens.requests.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.body_type_image
import io.github.orioneee.axer.generated.resources.body_type_json
import io.github.orioneee.axer.generated.resources.body_type_text
import io.github.orioneee.axer.generated.resources.mocks
import io.github.orioneee.axer.generated.resources.modules
import io.github.orioneee.axer.generated.resources.requests_modules
import io.github.orioneee.axer.generated.resources.clear
import io.github.orioneee.axer.generated.resources.clear_filters
import io.github.orioneee.axer.generated.resources.clear_requests
import io.github.orioneee.axer.generated.resources.export_har
import io.github.orioneee.axer.generated.resources.requests
import io.github.orioneee.axer.generated.resources.requests_count_filtered
import io.github.orioneee.axer.generated.resources.requests_empty_body
import io.github.orioneee.axer.generated.resources.requests_empty_title
import io.github.orioneee.axer.generated.resources.requests_filter_hint
import io.github.orioneee.axer.generated.resources.requests_load_error_title
import io.github.orioneee.axer.generated.resources.requests_maps
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.requests_no_matches_title
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.presentation.screens.requests.mock.MockBanner
import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.LoadingDialog
import io.github.orioneee.internal.presentation.components.FollowTop
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerCodeBlock
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerFilterToken
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.design.AxerToolbar
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class RequestListScreen() {

    @Composable
    fun Screen(
        selectedRequestId: Long? = null,
        onClickToRequestDetails: (Transaction) -> Unit,
        onClearRequests: () -> Unit,
        onOpenMocks: () -> Unit,
    ) {
        val dataProvider = LocalAxerDataProvider.current
        val viewModel: RequestListViewModel = koinViewModel {
            parametersOf(dataProvider)
        }
        val state by viewModel.requestsState.collectAsStateWithLifecycle(DataState.Loading())
        val isShowLoadingDialog by viewModel.isShowLoadingDialog.collectAsStateWithLifecycle(false)
        val allRequests by viewModel.requests.collectAsStateWithLifecycle(emptyList())
        val requests by viewModel.filteredRequests.collectAsStateWithLifecycle(emptyList())
        val methodFilters by viewModel.methodFilters.collectAsStateWithLifecycle(emptyList())
        val typeFilters by viewModel.bodyTypeFilters.collectAsStateWithLifecycle(emptyList())
        val selectedMethods by viewModel.selectedMethods.collectAsStateWithLifecycle()
        val selectedBodyTypes by viewModel.selectedBodyType.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val mocking by viewModel.mocking.collectAsStateWithLifecycle()
        val showMaps by viewModel.showMaps.collectAsStateWithLifecycle()
        val mapRequestsCount by viewModel.mapRequestsCount.collectAsStateWithLifecycle(0)

        val modules by viewModel.modules.collectAsStateWithLifecycle(emptyList())
        var isChoosingModules by remember { mutableStateOf(false) }

        val colors = AxerDesign.colors
        val isFiltered = selectedMethods.isNotEmpty() || selectedBodyTypes.isNotEmpty() ||
                searchQuery.isNotBlank()

        LoadingDialog(
            isShow = isShowLoadingDialog,
            onCancel = viewModel::cancelCurrentJob
        )

        if (isChoosingModules) {
            ModulesSheet(
                modules = modules,
                onToggle = viewModel::toggleModule,
                onShowAll = { viewModel.showAllModules(modules) },
                onShowApp = { viewModel.showAppModule(modules) },
                onDismiss = { isChoosingModules = false },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
        ) {
            AxerToolbar(
                title = stringResource(Res.string.requests),
                leading = { AxerLogoDialog() },
                detail = {
                    if (allRequests.isNotEmpty()) {
                        Text(
                            text = if (isFiltered) {
                                stringResource(
                                    Res.string.requests_count_filtered,
                                    requests.size,
                                    allRequests.size
                                )
                            } else {
                                allRequests.size.toString()
                            },
                            style = AxerDesign.type.numeric,
                            color = colors.inkFaint,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    ServerRunStatus(dataProvider)
                    mocking?.let {
                        AxerIconButton(
                            icon = Icons.AutoMirrored.Outlined.AltRoute,
                            label = stringResource(Res.string.mocks),
                            onClick = onOpenMocks,
                            tint = if (it.config.isActive) colors.warning else colors.inkMuted,
                        )
                    }
                    AnimatedVisibility(
                        visible = allRequests.any { it.isFinished() },
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        AxerIconButton(
                            icon = Icons.Outlined.FileDownload,
                            label = stringResource(Res.string.export_har),
                            onClick = viewModel::exportAsHar,
                        )
                    }
                    AxerIconButton(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(Res.string.clear_requests),
                        onClick = {
                            onClearRequests()
                            viewModel.clearAll()
                        },
                    )
                },
            )

            mocking?.let {
                MockBanner(it.config, onClick = onOpenMocks, onTurnOff = viewModel::turnMocksOff.takeIf { _ -> it.canEdit })
            }
            if (allRequests.isNotEmpty()) {
                AxerSearchField(
                    value = searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = stringResource(Res.string.requests_filter_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AxerSpace.m)
                        .padding(bottom = AxerSpace.s),
                )
            }
            if (methodFilters.isNotEmpty() || typeFilters.isNotEmpty() || mapRequestsCount > 0 || modules.isNotEmpty()) {
                FilterTokens(
                    modules = modules,
                    onChooseModules = { isChoosingModules = true },
                    mapRequestsCount = mapRequestsCount,
                    showMaps = showMaps,
                    onToggleMaps = viewModel::toggleMaps,
                    methods = methodFilters,
                    selectedMethods = selectedMethods,
                    bodyTypes = typeFilters,
                    selectedBodyTypes = selectedBodyTypes,
                    onToggleMethod = viewModel::toggleMethodFilter,
                    onToggleBodyType = viewModel::toggleTypeFilter,
                    onClear = {
                        viewModel.clearMethodFilters()
                        viewModel.clearTypeFilters()
                    },
                )
            }
            AxerHairline()

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val current = state) {
                    is DataState.Loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.inkFaint,
                            strokeWidth = 2.dp,
                        )
                    }

                    is DataState.Error -> AxerEmptyState(
                        icon = Icons.Outlined.ErrorOutline,
                        title = stringResource(Res.string.requests_load_error_title),
                        message = current.message,
                        tint = colors.danger,
                    )

                    is DataState.Success -> when {
                        current.data.none { showMaps || it.source == null } -> NoRequests()
                        requests.isEmpty() -> AxerEmptyState(
                            icon = Icons.Outlined.FilterAltOff,
                            title = stringResource(Res.string.requests_no_matches_title),
                            message = stringResource(Res.string.requests_no_matches_body),
                        ) {
                            Spacer(Modifier.height(AxerSpace.m))
                            if (allRequests.isEmpty()) {
                                AxerTextButton(
                                    text = stringResource(Res.string.modules),
                                    onClick = { isChoosingModules = true },
                                )
                            } else {
                                AxerTextButton(
                                    text = stringResource(Res.string.clear_filters),
                                    onClick = viewModel::clearFilters,
                                )
                            }
                        }

                        else -> RequestList(
                            requests = requests,
                            selectedRequestId = selectedRequestId,
                            onClick = onClickToRequestDetails,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun RequestList(
        requests: List<Transaction>,
        selectedRequestId: Long?,
        onClick: (Transaction) -> Unit,
    ) {
        val listState = rememberLazyListState()
        listState.FollowTop(requests.firstOrNull()?.id)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(requests, key = { it.id }) { request ->
                    RequestRow(
                        request = request,
                        isSelected = request.id == selectedRequestId,
                        onClick = { onClick(request) },
                    )
                }
            }
            PlatformVerticalScrollBar(listState)
        }
    }

    @Composable
    private fun FilterTokens(
        modules: List<RequestModule>,
        onChooseModules: () -> Unit,
        mapRequestsCount: Int,
        showMaps: Boolean,
        onToggleMaps: () -> Unit,
        methods: List<String>,
        selectedMethods: List<String>,
        bodyTypes: List<BodyType>,
        selectedBodyTypes: List<BodyType>,
        onToggleMethod: (String) -> Unit,
        onToggleBodyType: (BodyType) -> Unit,
        onClear: () -> Unit,
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = AxerSpace.s),
            contentPadding = PaddingValues(horizontal = AxerSpace.m),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (modules.isNotEmpty()) {
                item(key = "modules") {
                    AxerFilterToken(
                        text = stringResource(Res.string.requests_modules, modules.count { it.isShown }, modules.size),
                        selected = modules.any { it.isShown != it.isApp },
                        onToggle = onChooseModules,
                    )
                }
                if (mapRequestsCount > 0 || methods.isNotEmpty() || bodyTypes.isNotEmpty()) {
                    item(key = "modulesDivider") {
                        AxerVerticalHairline(Modifier.height(16.dp))
                    }
                }
            }
            if (mapRequestsCount > 0) {
                item(key = "maps") {
                    AxerFilterToken(
                        text = stringResource(Res.string.requests_maps, mapRequestsCount),
                        selected = showMaps,
                        onToggle = onToggleMaps,
                    )
                }
                if (methods.isNotEmpty() || bodyTypes.isNotEmpty()) {
                    item(key = "mapsDivider") {
                        AxerVerticalHairline(Modifier.height(16.dp))
                    }
                }
            }
            items(methods, key = { "method:$it" }) { method ->
                AxerFilterToken(
                    text = method,
                    selected = method in selectedMethods,
                    onToggle = { onToggleMethod(method) },
                    protocol = true,
                )
            }
            if (methods.isNotEmpty() && bodyTypes.isNotEmpty()) {
                item(key = "divider") {
                    AxerVerticalHairline(Modifier.height(16.dp))
                }
            }
            items(bodyTypes, key = { "type:${it.name}" }) { bodyType ->
                AxerFilterToken(
                    text = bodyType.label(),
                    selected = bodyType in selectedBodyTypes,
                    onToggle = { onToggleBodyType(bodyType) },
                )
            }
            if (selectedMethods.isNotEmpty() || selectedBodyTypes.isNotEmpty()) {
                item(key = "clear") {
                    AxerTextButton(
                        text = stringResource(Res.string.clear),
                        onClick = onClear,
                        color = AxerDesign.colors.inkMuted,
                    )
                }
            }
        }
    }

    @Composable
    private fun NoRequests() {
        AxerEmptyState(
            icon = Icons.Outlined.SwapVert,
            title = stringResource(Res.string.requests_empty_title),
            message = stringResource(Res.string.requests_empty_body),
        ) {
            Spacer(Modifier.height(AxerSpace.l))
            AxerCodeBlock(
                lines = listOf(
                    "// Ktor",
                    "install(Axer.ktorPlugin)",
                    "",
                    "// OkHttp",
                    ".addInterceptor(AxerOkhttpInterceptor.Builder().build())",
                ),
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
    }
}

@Composable
private fun BodyType.label(): String = when (this) {
    BodyType.JSON -> stringResource(Res.string.body_type_json)
    BodyType.IMAGE -> stringResource(Res.string.body_type_image)
    BodyType.RAW_TEXT -> stringResource(Res.string.body_type_text)
}
