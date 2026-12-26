package io.github.orioneee.internal.presentation.screens.database

import androidx.compose.material.icons.outlined.FileDownload
import io.github.orioneee.axer.generated.resources.export_csv
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.cancel
import io.github.orioneee.axer.generated.resources.clear_table
import io.github.orioneee.axer.generated.resources.clear_table_confirm_body
import io.github.orioneee.axer.generated.resources.clear_table_confirm_title
import io.github.orioneee.axer.generated.resources.empty_table_body
import io.github.orioneee.axer.generated.resources.empty_table_title
import io.github.orioneee.axer.generated.resources.run_sql
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.RoomCell
import io.github.orioneee.internal.presentation.components.CellInspector
import io.github.orioneee.internal.presentation.components.MultiplatformAlertDialog
import io.github.orioneee.internal.presentation.components.PaginationUI
import io.github.orioneee.internal.presentation.components.SqlGrid
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerToolbar
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.navigation.encodeRouteArgument
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class TableDetails {

    @Composable
    fun Screen(
        name: String,
        tableName: String,
        navController: NavHostController,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: TableDetailsViewModel = koinViewModel {
            parametersOf(provider, name, tableName)
        }
        val schema by viewModel.tableSchema.collectAsState()
        val isUpdatingCell by viewModel.isUpdatingCell.collectAsState(false)
        val selectedItem by viewModel.editableRowItem.collectAsState()
        val message by viewModel.message.collectAsState()
        val currentPage by viewModel.currentPage.collectAsState(0)
        val rows by viewModel.tableContent.collectAsState(emptyList())
        val sortColumn by viewModel.sortColumn.collectAsState()
        val totalItems by viewModel.totalItems.collectAsState()
        var isConfirmingClear by remember { mutableStateOf(false) }
        // Keeps the panel's content while it animates out after deselection.
        var shownItem by remember { mutableStateOf<EditableRowItem?>(null) }
        if (selectedItem != null) shownItem = selectedItem
        val colors = AxerDesign.colors

        LaunchedEffect(message) {
            message?.let {
                SnackBarController.showSnackBar(it)
                viewModel.onHandledError()
            }
        }
        LaunchedEffect(currentPage) {
            viewModel.onSelectItem(null)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
        ) {
            AxerToolbar(
                title = tableName,
                leading = { AxerBackButton(onClick = { navController.popBackStack() }) },
                detail = {
                    Text(
                        text = name,
                        style = AxerDesign.type.meta,
                        color = colors.inkFaint,
                        maxLines = 1,
                    )
                },
                actions = {
                    AxerIconButton(
                        icon = Icons.Outlined.Terminal,
                        label = stringResource(Res.string.run_sql),
                        onClick = { navController.navigate(Routes.RAW_QUERY.route + "/" + encodeRouteArgument(name)) },
                    )
                    AxerIconButton(
                        icon = Icons.Outlined.FileDownload,
                        label = stringResource(Res.string.export_csv),
                        onClick = viewModel::exportCsv,
                        enabled = totalItems > 0,
                    )
                    AxerIconButton(
                        icon = Icons.Outlined.DeleteSweep,
                        label = stringResource(Res.string.clear_table),
                        onClick = { isConfirmingClear = true },
                        enabled = totalItems > 0,
                    )
                },
            )
            AxerHairline()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    schema.isEmpty() -> AxerLoading()
                    rows.isEmpty() && totalItems == 0 -> AxerEmptyState(
                        icon = Icons.Outlined.TableRows,
                        title = stringResource(Res.string.empty_table_title),
                        message = stringResource(Res.string.empty_table_body),
                    )

                    else -> SqlGrid(
                        schema = schema,
                        rows = rows,
                        sortColumn = sortColumn,
                        onSort = viewModel::onClickSortColumn,
                        selectedRow = selectedItem?.item,
                        selectedColumn = selectedItem?.selectedColumnIndex,
                        firstRowNumber = currentPage * TableDetailsViewModel.PAGE_SIZE + 1,
                        onCellClick = { row, column ->
                            val isSame = selectedItem?.item == row &&
                                    selectedItem?.selectedColumnIndex == column
                            viewModel.onSelectItem(
                                if (isSame) null else EditableRowItem(
                                    schemaItem = schema[column],
                                    item = row,
                                    selectedColumnIndex = column,
                                    editedValue = row.cells.getOrNull(column),
                                )
                            )
                        },
                    )
                }
            }
            AnimatedVisibility(
                visible = selectedItem != null,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                val item = shownItem ?: return@AnimatedVisibility
                CellInspector(
                    column = item.schemaItem,
                    value = item.editedValue?.value,
                    editable = !item.schemaItem.isPrimary,
                    busy = isUpdatingCell,
                    onValueChange = { text ->
                        val current = selectedItem ?: return@CellInspector
                        val cell = (current.editedValue ?: RoomCell(text)).copy(value = text)
                        viewModel.onEditableItemChanged(current.copy(editedValue = cell))
                    },
                    onSave = { selectedItem?.let(viewModel::updateCell) },
                    onSetNull = { selectedItem?.let { viewModel.updateCell(it.copy(editedValue = null)) } },
                    onDeleteRow = { selectedItem?.let { viewModel.deleteRow(it.item) } },
                    onClose = { viewModel.onSelectItem(null) },
                )
            }
            AxerHairline()
            PaginationUI(
                totalItems = totalItems,
                page = currentPage,
                onSetPage = viewModel::setPage,
                currentItemsSize = rows.size,
            )
        }

        MultiplatformAlertDialog(
            isShowDialog = isConfirmingClear,
            onDismiss = { isConfirmingClear = false },
            title = { Text(stringResource(Res.string.clear_table_confirm_title, tableName)) },
            content = {
                Text(
                    text = stringResource(Res.string.clear_table_confirm_body),
                    style = AxerDesign.type.body,
                )
            },
            cancelButton = {
                TextButton(onClick = { isConfirmingClear = false }) {
                    Text(stringResource(Res.string.cancel), color = colors.inkMuted)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        isConfirmingClear = false
                        viewModel.clearTable()
                    }
                ) {
                    Text(stringResource(Res.string.clear_table), color = colors.danger)
                }
            },
        )
    }
}
