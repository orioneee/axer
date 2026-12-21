package io.github.orioneee.internal.presentation.screens.database.allQueries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateMapOf
import io.github.orioneee.axer.generated.resources.sql_tx_commit
import io.github.orioneee.axer.generated.resources.sql_tx_open
import io.github.orioneee.axer.generated.resources.sql_tx_rollback
import io.github.orioneee.internal.domain.database.SqlQuery
import io.github.orioneee.internal.domain.database.SqlTransactionEnd
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.all_queries
import io.github.orioneee.axer.generated.resources.clear_queries
import io.github.orioneee.axer.generated.resources.live_journal_empty_body
import io.github.orioneee.axer.generated.resources.live_journal_empty_title
import io.github.orioneee.axer.generated.resources.pause
import io.github.orioneee.axer.generated.resources.queries_filter_hint
import io.github.orioneee.axer.generated.resources.queries_no_matches_title
import io.github.orioneee.axer.generated.resources.requests_count_filtered
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.resume
import io.github.orioneee.internal.presentation.components.FollowTop
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class AllQueriesScreen {

    @Composable
    fun Screen(
        navController: NavHostController,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: AllQueriesViewModel = koinViewModel {
            parametersOf(provider)
        }
        val queries by viewModel.allQueryFlow.collectAsState(listOf())
        val isPaused by viewModel.isPaused.collectAsState()
        var filter by rememberSaveable { mutableStateOf("") }
        val visible = remember(queries, filter) {
            if (filter.isBlank()) queries else queries.filter { it.sql.contains(filter, ignoreCase = true) }
        }
        val items = remember(visible) { groupByTransaction(visible) }
        val expanded = remember { mutableStateMapOf<String, Boolean>() }
        val colors = AxerDesign.colors

        ScreenLayout(
            isLoading = false,
            isEmpty = queries.isEmpty(),
            topAppBarTitle = stringResource(Res.string.all_queries),
            navigationIcon = { AxerBackButton(onClick = { navController.popBackStack() }) },
            titleDetail = {
                if (queries.isNotEmpty()) {
                    Text(
                        text = if (filter.isNotBlank()) {
                            stringResource(Res.string.requests_count_filtered, visible.size, queries.size)
                        } else {
                            queries.size.toString()
                        },
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                    )
                }
            },
            actions = {
                AxerIconButton(
                    icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    label = stringResource(if (isPaused) Res.string.resume else Res.string.pause),
                    onClick = viewModel::togglePause,
                    tint = if (isPaused) colors.accent else colors.inkMuted,
                )
                AxerIconButton(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(Res.string.clear_queries),
                    onClick = viewModel::clearQueries,
                )
            },
            subheader = {
                if (queries.isNotEmpty()) {
                    AxerSearchField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = stringResource(Res.string.queries_filter_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AxerSpace.m)
                            .padding(bottom = AxerSpace.s),
                    )
                }
            },
            emptyContent = {
                AxerEmptyState(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    title = stringResource(Res.string.live_journal_empty_title),
                    message = stringResource(Res.string.live_journal_empty_body),
                )
            },
        ) {
            if (visible.isEmpty()) {
                AxerEmptyState(
                    icon = Icons.Outlined.FilterAltOff,
                    title = stringResource(Res.string.queries_no_matches_title),
                    message = stringResource(Res.string.requests_no_matches_body),
                )
                return@ScreenLayout
            }
            val listState = rememberLazyListState()
            listState.FollowTop(items.firstOrNull()?.key)
            Box(Modifier.fillMaxSize()) {
                SelectionContainer {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(items, key = { it.key }) { item ->
                            when (item) {
                                is QueryItem.Single -> QueryRow(item.query.sql)
                                is QueryItem.Transaction -> {
                                    val isExpanded = expanded[item.id] == true
                                    TransactionRow(item, isExpanded) { expanded[item.id] = !isExpanded }
                                    if (isExpanded) item.queries.forEach { query ->
                                        QueryRow(query.sql, indent = (query.transaction?.depth ?: 0) + 1)
                                    }
                                }
                            }
                            AxerHairline(Modifier.padding(start = AxerSpace.l))
                        }
                    }
                }
                PlatformVerticalScrollBar(listState)
            }
        }
    }

    /** Statement keyword in a fixed column, then the SQL. Writes are tinted by what they do. */
    @Composable
    private fun TransactionRow(item: QueryItem.Transaction, isExpanded: Boolean, onClick: () -> Unit) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val main = item.queries.firstOrNull { !it.sql.isTransactionControl() } ?: item.queries.first()
        val status = when (item.queries.lastOrNull()?.transaction?.end) {
            SqlTransactionEnd.COMMIT -> stringResource(Res.string.sql_tx_commit) to colors.success
            SqlTransactionEnd.ROLLBACK -> stringResource(Res.string.sql_tx_rollback) to colors.danger
            null -> stringResource(Res.string.sql_tx_open) to colors.warning
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = AxerSpace.l, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Text(
                text = "TX",
                style = type.protocol,
                color = status.second,
                maxLines = 1,
                modifier = Modifier.width(64.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = main.sql.trim(),
                    style = type.code,
                    color = colors.ink,
                    maxLines = if (isExpanded) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.queries.size} · ${status.first}",
                    style = type.meta,
                    color = colors.inkFaint,
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.inkFaint,
            )
        }
    }

    @Composable
    private fun QueryRow(query: String, indent: Int = 0) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val trimmed = query.trimStart()
        val keyword = trimmed.substringBefore(' ').uppercase()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AxerSpace.l + 16.dp * indent, end = AxerSpace.l, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Text(
                text = keyword.take(8),
                style = type.protocol,
                color = colors.keywordColor(keyword),
                maxLines = 1,
                modifier = Modifier.width(64.dp),
            )
            Text(
                text = trimmed.substringAfter(' ', "").trim(),
                style = type.code,
                color = colors.ink,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }

    private fun AxerPalette.keywordColor(keyword: String): Color = when (keyword) {
        "INSERT", "REPLACE" -> success
        "UPDATE" -> warning
        "DELETE", "DROP" -> danger
        "CREATE", "ALTER" -> redirect
        else -> inkMuted
    }
}

private sealed interface QueryItem {
    val key: Any

    class Single(val query: SqlQuery, override val key: Any) : QueryItem
    class Transaction(val id: String, val queries: List<SqlQuery>) : QueryItem {
        override val key: Any get() = id
    }
}

private fun groupByTransaction(queries: List<SqlQuery>): List<QueryItem> {
    val groups = LinkedHashMap<Any, MutableList<SqlQuery>>()
    queries.forEachIndexed { index, query ->
        groups.getOrPut(query.transaction?.id ?: index) { mutableListOf() } += query
    }
    return groups.map { (key, group) ->
        if (key is String) QueryItem.Transaction(key, group.asReversed()) else QueryItem.Single(group.first(), key)
    }
}

private val TRANSACTION_CONTROL = Regex(
    "^\\s*(BEGIN|COMMIT|END|ROLLBACK|SAVEPOINT|RELEASE|TRANSACTION SUCCESSFUL)\\b",
    RegexOption.IGNORE_CASE,
)

private fun String.isTransactionControl() = TRANSACTION_CONTROL.containsMatchIn(this)
