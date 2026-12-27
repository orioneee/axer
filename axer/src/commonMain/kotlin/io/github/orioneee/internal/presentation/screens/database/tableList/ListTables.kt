package io.github.orioneee.internal.presentation.screens.database.tableList

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.all_queries
import io.github.orioneee.axer.generated.resources.database
import io.github.orioneee.axer.generated.resources.ic_database_remove
import io.github.orioneee.axer.generated.resources.no_databases_desc
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.run_sql
import io.github.orioneee.axer.generated.resources.tables_filter_hint
import io.github.orioneee.axer.generated.resources.tables_no_matches_title
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.Table
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.extentions.formate
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.navigation.Routes
import io.github.orioneee.internal.presentation.navigation.encodeRouteArgument
import io.github.orioneee.internal.presentation.screens.requests.EmptyScreen
import io.github.orioneee.axer.generated.resources.columns_count
import io.github.orioneee.axer.generated.resources.rows_count
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class ListTables {

    @Composable
    fun Screen(
        navController: NavHostController,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: ListDatabaseViewModel = koinViewModel {
            parametersOf(provider)
        }
        val state by viewModel.databases.collectAsStateWithLifecycle(DataState.Loading())
        var filter by rememberSaveable { mutableStateOf("") }
        val databases = (state as? DataState.Success)?.data.orEmpty()
        val visible = remember(databases, filter) {
            if (filter.isBlank()) databases else databases.mapNotNull { db ->
                val tables = db.tables.filter { it.name.contains(filter, ignoreCase = true) }
                if (tables.isEmpty()) null else db.copy(tables = tables)
            }
        }
        val hasTables = databases.any { it.tables.isNotEmpty() }

        ScreenLayout(
            state = state,
            isEmpty = { it.isEmpty() },
            topAppBarTitle = stringResource(Res.string.database),
            navigationIcon = { AxerLogoDialog() },
            actions = {
                ServerRunStatus(provider)
                AxerIconButton(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    label = stringResource(Res.string.all_queries),
                    onClick = { navController.navigate(Routes.ALL_QUERIES.route) },
                )
            },
            subheader = {
                if (hasTables) {
                    AxerSearchField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = stringResource(Res.string.tables_filter_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AxerSpace.m)
                            .padding(bottom = AxerSpace.s),
                    )
                }
            },
            emptyContent = {
                EmptyScreen().Screen(
                    image = painterResource(Res.drawable.ic_database_remove),
                    description = stringResource(Res.string.no_databases_desc)
                )
            }
        ) {
            if (visible.isEmpty()) {
                AxerEmptyState(
                    icon = Icons.Outlined.FilterAltOff,
                    title = stringResource(Res.string.tables_no_matches_title),
                    message = stringResource(Res.string.requests_no_matches_body),
                )
                return@ScreenLayout
            }
            DatabaseList(
                databases = visible,
                onOpenTable = { table, file ->
                    navController.navigate(
                        Routes.TABLE_DETAILS.route + "/${encodeRouteArgument(file)}/${encodeRouteArgument(table.name)}"
                    )
                },
                onRunSql = { file -> navController.navigate(Routes.RAW_QUERY.route + "/" + encodeRouteArgument(file)) },
            )
        }
    }

    @Composable
    private fun DatabaseList(
        databases: List<DatabaseWrapped>,
        onOpenTable: (Table, String) -> Unit,
        onRunSql: (String) -> Unit,
    ) {
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                databases.forEachIndexed { index, database ->
                    item(key = "db:${database.name}") {
                        DatabaseHeader(
                            database = database,
                            isFirst = index == 0,
                            onRunSql = { onRunSql(database.name) },
                        )
                    }
                    items(database.tables, key = { "table:${database.name}/${it.name}" }) { table ->
                        TableRow(table = table, onClick = { onOpenTable(table, database.name) })
                    }
                }
            }
            PlatformVerticalScrollBar(listState)
        }
    }

    @Composable
    private fun DatabaseHeader(
        database: DatabaseWrapped,
        isFirst: Boolean,
        onRunSql: () -> Unit,
    ) {
        val colors = AxerDesign.colors
        if (!isFirst) Spacer(Modifier.height(AxerSpace.s))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceRaised)
                .height(40.dp)
                .padding(start = AxerSpace.l, end = AxerSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            Icon(
                imageVector = Icons.Outlined.Storage,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier.size(16.dp),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                Text(
                    text = database.name,
                    style = AxerDesign.type.bodyStrong,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (database.error == null) {
                    Text(
                        text = database.tables.size.toString(),
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                    )
                }
            }
            if (database.error == null) {
                AxerTextButton(text = stringResource(Res.string.run_sql), onClick = onRunSql)
            }
        }
        AxerHairline()
        if (database.error != null) {
            Text(
                text = database.error,
                style = AxerDesign.type.body,
                color = colors.inkMuted,
                modifier = Modifier.padding(horizontal = AxerSpace.l, vertical = AxerSpace.m),
            )
        }
    }

    /** Table name, then size in two aligned numeric columns. */
    @Composable
    private fun TableRow(table: Table, onClick: () -> Unit) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val rows by animateIntAsState(table.rowCount, label = "rowCount")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .height(44.dp)
                .padding(horizontal = AxerSpace.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Icon(
                imageVector = Icons.Outlined.TableChart,
                contentDescription = null,
                tint = colors.inkFaint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = table.name,
                style = type.body,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = pluralStringResource(Res.plurals.rows_count, rows, rows.formate()),
                style = type.numeric,
                color = colors.inkMuted,
                maxLines = 1,
            )
            Text(
                text = pluralStringResource(Res.plurals.columns_count, table.columnCount, table.columnCount),
                style = type.numeric,
                color = colors.inkFaint,
                maxLines = 1,
                modifier = Modifier.width(76.dp),
            )
        }
        AxerHairline(Modifier.padding(start = 47.dp))
    }
}
