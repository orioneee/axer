package io.github.orioneee.internal.presentation.screens.database.allQueries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
            if (filter.isBlank()) queries else queries.filter { it.contains(filter, ignoreCase = true) }
        }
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
            Box(Modifier.fillMaxSize()) {
                SelectionContainer {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(visible) { _, query ->
                            QueryRow(query)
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
    private fun QueryRow(query: String) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val trimmed = query.trimStart()
        val keyword = trimmed.substringBefore(' ').uppercase()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AxerSpace.l, vertical = 8.dp),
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
