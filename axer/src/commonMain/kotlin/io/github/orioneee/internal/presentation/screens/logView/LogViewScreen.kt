package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.SubtitlesOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aakira.napier.LogLevel
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.cancel
import io.github.orioneee.axer.generated.resources.clear
import io.github.orioneee.axer.generated.resources.clear_filters
import io.github.orioneee.axer.generated.resources.clear_logs
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.axer.generated.resources.export_lines_selected
import io.github.orioneee.axer.generated.resources.export_logs
import io.github.orioneee.axer.generated.resources.export_pick_range
import io.github.orioneee.axer.generated.resources.logs
import io.github.orioneee.axer.generated.resources.logs_filter_hint
import io.github.orioneee.axer.generated.resources.logs_no_matches_title
import io.github.orioneee.axer.generated.resources.no_logs_desc
import io.github.orioneee.axer.generated.resources.requests_count_filtered
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.save_to_file
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.logger.formateAsPreciseTime
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.LoadingDialog
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerFilterToken
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline
import io.github.orioneee.internal.presentation.design.label
import io.github.orioneee.internal.presentation.design.letter
import io.github.orioneee.internal.presentation.design.levelColor
import io.github.orioneee.internal.presentation.screens.requests.EmptyScreen
import org.jetbrains.compose.resources.pluralStringResource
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
        val state by viewModel.logsState.collectAsState(DataState.Loading())
        val isShowLoadingDialog by viewModel.isShowLoadingDialog.collectAsState(false)
        val filteredLogs by viewModel.filtredLogs.collectAsState(listOf())
        val selectedForExport by viewModel.selectedForExport.collectAsState(listOf())
        val tags by viewModel.tags.collectAsState(listOf())
        val levels by viewModel.levels.collectAsState(listOf())
        val selectedTags by viewModel.selectedTags.collectAsState(listOf())
        val selectedLevels by viewModel.selectedLevels.collectAsState(listOf())
        val searchQuery by viewModel.searchQuery.collectAsState()
        val isExporting by viewModel.isExporting.collectAsState(false)
        val firstExportPointId by viewModel.firstExportPointId.collectAsState(null)
        val lastExportPointId by viewModel.lastExportPointId.collectAsState(null)
        val clipboard = LocalClipboard.current
        val colors = AxerDesign.colors
        val allLogs = (state as? DataState.Success)?.data.orEmpty()
        val isFiltered = selectedTags.isNotEmpty() || selectedLevels.isNotEmpty() || searchQuery.isNotBlank()
        val hasRange = firstExportPointId != null && lastExportPointId != null && selectedForExport.isNotEmpty()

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
                            stringResource(Res.string.requests_count_filtered, filteredLogs.size, allLogs.size)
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
                if (allLogs.isNotEmpty()) {
                    AxerIconButton(
                        icon = if (isExporting) Icons.Outlined.Close else Icons.Outlined.IosShare,
                        label = stringResource(if (isExporting) Res.string.cancel else Res.string.export_logs),
                        onClick = viewModel::onClickExport,
                        tint = if (isExporting) colors.accent else colors.inkMuted,
                    )
                }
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
                AnimatedVisibility(
                    visible = isExporting,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    ExportBar(
                        selectedCount = if (hasRange) selectedForExport.size else 0,
                        onCopy = { viewModel.onClickCopy(clipboard) },
                        onSave = viewModel::onExport,
                        onCancel = viewModel::onClickExport,
                    )
                }
            },
            emptyContent = {
                EmptyScreen().Screen(
                    image = rememberVectorPainter(Icons.Outlined.SubtitlesOff),
                    description = stringResource(Res.string.no_logs_desc)
                )
            },
        ) {
            if (filteredLogs.isEmpty()) {
                AxerEmptyState(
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
                return@ScreenLayout
            }
            val listState = rememberLazyListState()
            val rangeIds = if (hasRange) selectedForExport.mapTo(HashSet()) { it.id } else emptySet()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxWidth < 560.dp
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = AxerSpace.xs),
                ) {
                    items(filteredLogs, key = { it.id }) { line ->
                        LogRow(
                            log = line,
                            compact = compact,
                            isExporting = isExporting,
                            isEndpoint = line.id == firstExportPointId || line.id == lastExportPointId,
                            isInRange = line.id in rangeIds,
                            onSelectPoint = { viewModel.onSelectPoint(line.id) },
                        )
                    }
                }
                PlatformVerticalScrollBar(listState)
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

    /** Shown while picking a range: what to do next, then what to do with it. */
    @Composable
    private fun ExportBar(
        selectedCount: Int,
        onCopy: () -> Unit,
        onSave: () -> Unit,
        onCancel: () -> Unit,
    ) {
        val colors = AxerDesign.colors
        Column {
            AxerHairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentSoft)
                    .padding(start = AxerSpace.l, end = AxerSpace.s)
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                Text(
                    text = if (selectedCount > 0) {
                        pluralStringResource(Res.plurals.export_lines_selected, selectedCount, selectedCount)
                    } else {
                        stringResource(Res.string.export_pick_range)
                    },
                    style = AxerDesign.type.body,
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selectedCount > 0) {
                    AxerButton(
                        text = stringResource(Res.string.copy),
                        onClick = onCopy,
                        icon = Icons.Outlined.ContentCopy,
                    )
                    AxerButton(
                        text = stringResource(Res.string.save_to_file),
                        onClick = onSave,
                        kind = AxerButtonKind.Primary,
                        icon = Icons.Outlined.FileDownload,
                    )
                } else {
                    AxerTextButton(
                        text = stringResource(Res.string.cancel),
                        onClick = onCancel,
                        color = colors.inkMuted,
                    )
                }
            }
        }
    }

    /**
     * Console line: time, level letter, tag, message. While exporting, a tap
     * marks a range boundary; the range is tinted and its ends carry a marker.
     */
    @Composable
    private fun LogRow(
        log: LogLine,
        compact: Boolean,
        isExporting: Boolean,
        isEndpoint: Boolean,
        isInRange: Boolean,
        onSelectPoint: () -> Unit,
    ) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val levelColor = colors.levelColor(log.level)
        val messageColor = when (log.level) {
            LogLevel.ERROR, LogLevel.ASSERT -> colors.danger
            else -> colors.ink
        }
        val rowModifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (isExporting && (isInRange || isEndpoint)) {
                    drawRect(colors.accentSoft)
                }
                if (isExporting && isEndpoint) {
                    drawRect(colors.accent, size = Size(2.dp.toPx(), size.height))
                }
                if (!isExporting && (log.level == LogLevel.ERROR || log.level == LogLevel.ASSERT)) {
                    drawRect(colors.danger, size = Size(2.dp.toPx(), size.height))
                }
            }
            .then(if (isExporting) Modifier.clickable(onClick = onSelectPoint) else Modifier)
            .padding(horizontal = AxerSpace.l, vertical = 5.dp)

        val time: @Composable () -> Unit = {
            Text(
                text = log.time.formateAsPreciseTime(),
                style = type.numeric,
                color = colors.inkFaint,
                maxLines = 1,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        val level: @Composable () -> Unit = {
            Text(
                text = log.level.letter(),
                style = type.protocol,
                color = levelColor,
                modifier = Modifier.width(14.dp),
            )
        }
        val message: @Composable () -> Unit = {
            MaybeSelectable(enabled = !isExporting) {
                Text(text = log.message, style = type.code, color = messageColor)
            }
        }
        val tag = log.tag

        if (compact) {
            Column(rowModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
                ) {
                    level()
                    time()
                    if (tag != null) {
                        Text(
                            text = tag,
                            style = type.meta,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(Modifier.padding(start = 22.dp)) { message() }
            }
        } else {
            Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(AxerSpace.m)) {
                Box(Modifier.width(86.dp)) { time() }
                level()
                Text(
                    text = tag.orEmpty(),
                    style = type.meta,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(120.dp).padding(top = 1.dp),
                )
                Box(Modifier.weight(1f)) { message() }
            }
        }
    }

    @Composable
    private fun MaybeSelectable(enabled: Boolean, content: @Composable () -> Unit) {
        if (enabled) SelectionContainer { content() } else content()
    }
}
