package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.SubtitlesOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aakira.napier.LogLevel
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.clear
import io.github.orioneee.axer.generated.resources.clear_filters
import io.github.orioneee.axer.generated.resources.clear_logs
import io.github.orioneee.axer.generated.resources.logs
import io.github.orioneee.axer.generated.resources.logs_filter_hint
import io.github.orioneee.axer.generated.resources.logs_no_matches_title
import io.github.orioneee.axer.generated.resources.no_logs_desc
import io.github.orioneee.axer.generated.resources.requests_count_filtered
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.FollowTop
import io.github.orioneee.internal.presentation.components.LoadingDialog
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerFilterToken
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline
import io.github.orioneee.internal.presentation.design.label
import io.github.orioneee.internal.presentation.screens.requests.EmptyScreen
import io.github.orioneee.internal.presentation.screens.requests.details.SelectionPins
import io.github.orioneee.internal.presentation.screens.requests.details.scrollOnSelection
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class LogViewScreen {

    @Composable
    fun Screen() {
        val dataProvider = LocalAxerDataProvider.current
        val viewModel: LogViewViewModel = koinViewModel {
            parametersOf(dataProvider)
        }
        val state by viewModel.logsState.collectAsStateWithLifecycle(DataState.Loading())
        val isShowLoadingDialog by viewModel.isShowLoadingDialog.collectAsState(false)
        val filteredLogs by viewModel.filteredLogs.collectAsStateWithLifecycle()
        val items by viewModel.items.collectAsStateWithLifecycle()
        val tags by viewModel.tags.collectAsStateWithLifecycle(listOf())
        val levels by viewModel.levels.collectAsStateWithLifecycle(listOf())
        val selectedTags by viewModel.selectedTags.collectAsState()
        val selectedLevels by viewModel.selectedLevels.collectAsState()
        val searchQuery by viewModel.searchQuery.collectAsState()
        val selection by viewModel.selection.collectAsState()
        val selectedCount by viewModel.selectedCount.collectAsStateWithLifecycle(0)
        val colors = AxerDesign.colors
        val allLogs = (state as? DataState.Success)?.data.orEmpty()
        val isFiltered = selectedTags.isNotEmpty() || selectedLevels.isNotEmpty() || searchQuery.isNotBlank()

        LoadingDialog(
            isShow = isShowLoadingDialog,
            onCancel = viewModel::cancelCurrentJob
        )

        ScreenLayout(
            state = state,
            isEmpty = { it.isEmpty() },
            topAppBarTitle = stringResource(Res.string.logs),
            navigationIcon = { AxerLogoDialog() },
            titleDetail = {
                if (allLogs.isNotEmpty()) {
                    Text(
                        text = if (isFiltered) {
                            stringResource(Res.string.requests_count_filtered, filteredLogs.orEmpty().size, allLogs.size)
                        } else {
                            allLogs.size.toString()
                        },
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                        maxLines = 1,
                    )
                }
            },
            actions = {
                ServerRunStatus(dataProvider)
                AxerIconButton(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(Res.string.clear_logs),
                    onClick = viewModel::clear,
                )
            },
            subheader = {
                if (allLogs.isNotEmpty()) {
                    AxerSearchField(
                        value = searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = stringResource(Res.string.logs_filter_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AxerSpace.m)
                            .padding(bottom = AxerSpace.s),
                    )
                    if (levels.size > 1 || tags.isNotEmpty()) {
                        LogFilters(
                            levels = levels,
                            selectedLevels = selectedLevels,
                            tags = tags,
                            selectedTags = selectedTags,
                            onToggleLevel = viewModel::toggleLevel,
                            onToggleTag = viewModel::toggleTag,
                            onClear = {
                                viewModel.clearLevels()
                                viewModel.clearTags()
                            },
                        )
                    }
                }
            },
            emptyContent = {
                EmptyScreen().Screen(
                    image = rememberVectorPainter(Icons.Outlined.SubtitlesOff),
                    description = stringResource(Res.string.no_logs_desc)
                )
            },
        ) {
            val shown = items
            when {
                shown == null -> AxerLoading()
                shown.isEmpty() -> AxerEmptyState(
                    icon = Icons.Outlined.FilterAltOff,
                    title = stringResource(Res.string.logs_no_matches_title),
                    message = stringResource(Res.string.requests_no_matches_body),
                ) {
                    Spacer(Modifier.height(AxerSpace.m))
                    AxerTextButton(
                        text = stringResource(Res.string.clear_filters),
                        onClick = viewModel::clearFilters,
                    )
                }

                else -> LogTable(
                    items = shown,
                    query = searchQuery,
                    selection = selection,
                    selectedCount = selectedCount,
                    onSelect = viewModel::selectLine,
                    onClearSelection = viewModel::clearSelection,
                    onCopy = viewModel::copy,
                    onSave = viewModel::save,
                )
            }
        }
    }

    @Composable
    private fun LogFilters(
        levels: List<LogLevel>,
        selectedLevels: List<LogLevel>,
        tags: List<String>,
        selectedTags: List<String>,
        onToggleLevel: (LogLevel) -> Unit,
        onToggleTag: (String) -> Unit,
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
            items(levels, key = { "level:${it.name}" }) { level ->
                AxerFilterToken(
                    text = level.label(),
                    selected = level in selectedLevels,
                    onToggle = { onToggleLevel(level) },
                )
            }
            if (levels.isNotEmpty() && tags.isNotEmpty()) {
                item(key = "divider") { AxerVerticalHairline(Modifier.height(16.dp)) }
            }
            items(tags, key = { "tag:$it" }) { tag ->
                AxerFilterToken(
                    text = tag,
                    selected = tag in selectedTags,
                    onToggle = { onToggleTag(tag) },
                    protocol = true,
                )
            }
            if (selectedLevels.isNotEmpty() || selectedTags.isNotEmpty()) {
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
}

@Composable
internal fun LogTable(
    items: List<LogItem>,
    query: String,
    selection: LogRange?,
    selectedCount: Int,
    onSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    val listState = rememberLazyListState()
    val pins = remember { SelectionPins() }
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    val hasSelection = selection != null && selectedCount > 0
    listState.FollowTop(items.first().key) { !hasSelection && !pins.isHeld }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollBackward }.collect { if (!it) pins.resume() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = rememberLogColumns(maxWidth)
        Column(Modifier.fillMaxSize()) {
            LogTableHeader(
                columns = columns,
                selectedCount = if (hasSelection) selectedCount else 0,
                onClearSelection = onClearSelection,
                onCopy = onCopy,
                onSave = onSave,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SelectionContainer(Modifier.fillMaxSize().scrollOnSelection(listState, pins)) {
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(items, key = { it.key }, contentType = { it is LogItem.Line }) { item ->
                            when (item) {
                                is LogItem.Divider -> LogDivider(item)
                                is LogItem.Line -> {
                                    val id = item.log.id
                                    pins.Track(-id)
                                    LogRow(
                                        log = item.log,
                                        columns = columns,
                                        query = query,
                                        isSelected = selection != null && id in selection,
                                        isExpanded = expanded[id] == true,
                                        onClick = { onSelect(id) },
                                        onToggle = { expanded[id] = expanded[id] != true },
                                    )
                                }
                            }
                        }
                    }
                }
                PlatformVerticalScrollBar(listState)
            }
        }
    }
}
