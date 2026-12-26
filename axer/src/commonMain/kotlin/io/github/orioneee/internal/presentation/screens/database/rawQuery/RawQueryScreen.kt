package io.github.orioneee.internal.presentation.screens.database.rawQuery

import androidx.compose.material.icons.outlined.FileDownload
import io.github.orioneee.axer.generated.resources.export_csv
import io.github.orioneee.internal.presentation.design.AxerIconButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.cancel
import io.github.orioneee.axer.generated.resources.query_failed
import io.github.orioneee.axer.generated.resources.query_results_body
import io.github.orioneee.axer.generated.resources.query_results_title
import io.github.orioneee.axer.generated.resources.query_truncated
import io.github.orioneee.axer.generated.resources.recent_queries
import io.github.orioneee.axer.generated.resources.run_query
import io.github.orioneee.axer.generated.resources.sql_hint
import io.github.orioneee.axer.generated.resources.sql_placeholder
import io.github.orioneee.axer.generated.resources.try_again
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.extentions.formate
import io.github.orioneee.internal.extentions.sortBySortingItemAndChunck
import io.github.orioneee.internal.presentation.components.CellInspector
import io.github.orioneee.internal.presentation.components.PaginationUI
import io.github.orioneee.internal.presentation.components.SqlGrid
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSectionHeader
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerToolbar
import io.github.orioneee.internal.presentation.screens.database.TableDetailsViewModel
import io.github.orioneee.internal.presentation.screens.database.rawQuery.sql.SqlEditor
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds

internal class RawQueryScreen {

    @OptIn(FlowPreview::class)
    @Composable
    fun Screen(
        name: String,
        onBack: () -> Unit,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: RawQueryViewModel = koinViewModel {
            parametersOf(provider, name)
        }
        // Remembered: a flow built in composition is a new flow on every recomposition
        // (every keystroke), and collectAsState restarts the debounce each time.
        // A query faster than 100 ms never shows the spinner; once shown it stays 700 ms.
        val isLoading by remember(viewModel) {
            viewModel.loading.debounce { if (it) 100.milliseconds else 700.milliseconds }
        }.collectAsState(false)
        // The editor owns text and caret; the view model gets the text.
        var editor by remember {
            val initial = viewModel.currentQuery.value
            mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        }
        fun setEditor(value: TextFieldValue) {
            editor = value
            viewModel.setQuery(value.text)
        }
        val tables by viewModel.tables.collectAsState()
        val response by viewModel.queryResponse.collectAsState()
        val history by viewModel.history.collectAsState()
        val colors = AxerDesign.colors

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
        ) {
            AxerToolbar(
                title = name,
                leading = { AxerBackButton(onClick = onBack) },
                actions = {
                    AxerIconButton(
                        icon = Icons.Outlined.FileDownload,
                        label = stringResource(Res.string.export_csv),
                        onClick = viewModel::exportCsv,
                        enabled = response.getOrNull()?.schema?.isNotEmpty() == true,
                    )
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.l)
                    .padding(bottom = AxerSpace.m),
                verticalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                SqlEditor(
                    value = editor,
                    onValueChange = ::setEditor,
                    tables = tables,
                    onRun = viewModel::executeQuery,
                    canRun = !isLoading && editor.text.isNotBlank(),
                    placeholder = stringResource(Res.string.sql_placeholder),
                    modifier = Modifier.fillMaxWidth(),
                    editorModifier = Modifier.heightIn(min = 72.dp, max = 200.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.sql_hint),
                        style = AxerDesign.type.meta,
                        color = colors.inkFaint,
                        maxLines = 2,
                        modifier = Modifier.weight(1f).padding(end = AxerSpace.m),
                    )
                    if (isLoading) {
                        AxerButton(
                            text = stringResource(Res.string.cancel),
                            onClick = viewModel::cancelCurrentJob,
                        )
                    } else {
                        AxerButton(
                            text = stringResource(Res.string.run_query),
                            onClick = viewModel::executeQuery,
                            kind = AxerButtonKind.Primary,
                            icon = Icons.Outlined.PlayArrow,
                            enabled = editor.text.isNotBlank(),
                        )
                    }
                }
            }
            AxerHairline()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val data = response.getOrNull()
                val error = response.exceptionOrNull()
                when {
                    isLoading -> AxerLoading()
                    error != null -> QueryError(error, onRetry = viewModel::executeQuery)
                    data == null || (data.schema.isEmpty() && data.rows.isEmpty()) -> History(
                        history = history,
                        onPick = { setEditor(TextFieldValue(it, TextRange(it.length))) },
                    )

                    else -> Results(viewModel, data)
                }
            }
        }
    }

    @Composable
    private fun Results(
        viewModel: RawQueryViewModel,
        queryResponse: QueryResponse,
    ) {
        val sortColumn by viewModel.sortColumn.collectAsState()
        val pages = remember(queryResponse, sortColumn) {
            queryResponse.rows.sortBySortingItemAndChunck(sortColumn)
        }
        var currentPage by remember(queryResponse.schema) { mutableStateOf(0) }
        // Keyed on the schema, not the response: read queries re-emit on every database
        // change, and dropping the selection each time collapsed the inspector.
        var selected: EditableRowItem? by remember(queryResponse.schema) { mutableStateOf(null) }
        if (selected?.item?.let { it !in queryResponse.rows } == true) selected = null
        var shown: EditableRowItem? by remember { mutableStateOf(null) }
        if (selected != null) shown = selected
        val currentItems = pages.getOrNull(currentPage) ?: emptyList()

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SqlGrid(
                    schema = queryResponse.schema,
                    rows = currentItems,
                    sortColumn = sortColumn,
                    onSort = viewModel::onClickSortColumn,
                    selectedRow = selected?.item,
                    selectedColumn = selected?.selectedColumnIndex,
                    firstRowNumber = currentPage * TableDetailsViewModel.PAGE_SIZE + 1,
                    onCellClick = { row, column ->
                        val isSame = selected?.item == row && selected?.selectedColumnIndex == column
                        selected = if (isSame) null else EditableRowItem(
                            schemaItem = queryResponse.schema[column],
                            selectedColumnIndex = column,
                            item = row,
                            editedValue = row.cells.getOrNull(column),
                        )
                    },
                )
            }
            AnimatedVisibility(
                visible = selected != null,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                val item = shown ?: return@AnimatedVisibility
                CellInspector(
                    column = item.schemaItem,
                    value = item.editedValue?.value,
                    editable = false,
                    busy = false,
                    onValueChange = {},
                    onSave = {},
                    onSetNull = {},
                    onDeleteRow = null,
                    onClose = { selected = null },
                )
            }
            AxerHairline()
            if (queryResponse.isTruncated) {
                Text(
                    text = stringResource(Res.string.query_truncated, queryResponse.rows.size.formate()),
                    style = AxerDesign.type.meta,
                    color = AxerDesign.colors.warning,
                    modifier = Modifier.padding(start = AxerSpace.l, end = AxerSpace.l, top = AxerSpace.s),
                )
            }
            PaginationUI(
                totalItems = queryResponse.rows.size,
                page = currentPage,
                onSetPage = {
                    currentPage = it
                    selected = null
                },
                currentItemsSize = currentItems.size,
            )
        }
    }

    @Composable
    private fun History(history: List<String>, onPick: (String) -> Unit) {
        if (history.isEmpty()) {
            AxerEmptyState(
                icon = Icons.Outlined.Terminal,
                title = stringResource(Res.string.query_results_title),
                message = stringResource(Res.string.query_results_body),
            )
            return
        }
        val colors = AxerDesign.colors
        Column(Modifier.fillMaxSize()) {
            AxerSectionHeader(title = stringResource(Res.string.recent_queries))
            LazyColumn(Modifier.fillMaxSize()) {
                items(history) { query ->
                    Text(
                        text = query,
                        style = AxerDesign.type.code,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(query) }
                            .padding(horizontal = AxerSpace.l, vertical = 10.dp),
                    )
                    AxerHairline(Modifier.padding(start = AxerSpace.l))
                }
            }
        }
    }

    @Composable
    private fun QueryError(error: Throwable, onRetry: () -> Unit) {
        val colors = AxerDesign.colors
        val shape = RoundedCornerShape(AxerRadius.m)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(AxerSpace.l),
            verticalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(Res.string.query_failed),
                    style = AxerDesign.type.bodyStrong,
                    color = colors.danger,
                )
            }
            SelectionContainer(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.line, shape)
            ) {
                Text(
                    text = error.message?.takeIf { it.isNotBlank() } ?: error.toString(),
                    style = AxerDesign.type.code,
                    color = colors.ink,
                    modifier = Modifier.padding(horizontal = AxerSpace.m, vertical = 10.dp),
                )
            }
            AxerButton(text = stringResource(Res.string.try_again), onClick = onRetry)
        }
    }
}
