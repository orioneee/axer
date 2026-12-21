package io.github.orioneee.internal.presentation.screens.exceptions.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.clear_exceptions
import io.github.orioneee.axer.generated.resources.clear_filters
import io.github.orioneee.axer.generated.resources.exception_fatal
import io.github.orioneee.axer.generated.resources.exceptions
import io.github.orioneee.axer.generated.resources.exceptions_filter_hint
import io.github.orioneee.axer.generated.resources.no_exceptions_desc
import io.github.orioneee.axer.generated.resources.requests_count_filtered
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.exceptions_no_matches_title
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.logger.formateAsTime
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.LoadingDialog
import io.github.orioneee.internal.presentation.components.FollowTop
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.screens.requests.EmptyScreen
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class ExceptionsList {

    /** One crash per row: class name first, then the message, then where it came from. */
    @Composable
    fun ExceptionItem(
        isSelected: Boolean,
        exception: AxerException,
        onClick: () -> Unit,
    ) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val simpleName = exception.error.name.substringAfterLast('.')
        val packageName = exception.error.name.substringBeforeLast('.', "")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (isSelected) {
                        drawRect(colors.accentSoft)
                        drawRect(colors.accent, size = Size(2.dp.toPx(), size.height))
                    }
                    val inset = AxerSpace.l.toPx()
                    drawRect(
                        color = colors.line,
                        topLeft = Offset(inset, size.height - 1.dp.toPx()),
                        size = Size(size.width - inset, 1.dp.toPx()),
                    )
                }
                .clickable(onClick = onClick)
                .padding(horizontal = AxerSpace.l, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
                ) {
                    Text(
                        text = simpleName,
                        style = type.bodyStrong,
                        color = if (exception.isFatal) colors.danger else colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (exception.isFatal) {
                        AxerBadge(text = stringResource(Res.string.exception_fatal), color = colors.danger)
                    }
                }
                Text(
                    text = exception.time.formateAsTime(),
                    style = type.numeric,
                    color = colors.inkFaint,
                    maxLines = 1,
                )
            }
            if (exception.error.message.isNotBlank()) {
                Text(
                    text = exception.error.message,
                    style = type.body,
                    color = colors.inkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (packageName.isNotEmpty()) {
                Text(
                    text = packageName,
                    style = type.meta,
                    color = colors.inkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    fun Screen(
        selectedExceptionID: Long? = null,
        onClickToException: (AxerException) -> Unit,
        onClear: () -> Unit,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: ExceptionListViewModel = koinViewModel {
            parametersOf(provider, null)
        }

        val exceptions by viewModel.exceptionsState.collectAsState(DataState.Loading())
        val isShowLoadingDialog by viewModel.isShowLoadingDialog.collectAsState(false)
        var query by rememberSaveable { mutableStateOf("") }
        val all = (exceptions as? DataState.Success)?.data.orEmpty()
        val filtered = remember(all, query) {
            if (query.isBlank()) all else all.filter {
                it.error.name.contains(query, ignoreCase = true) ||
                        it.error.message.contains(query, ignoreCase = true)
            }
        }
        val colors = AxerDesign.colors

        LoadingDialog(
            isShow = isShowLoadingDialog,
            onCancel = viewModel::cancelCurrentJob
        )

        ScreenLayout(
            state = exceptions,
            isEmpty = { it.isEmpty() },
            topAppBarTitle = stringResource(Res.string.exceptions),
            navigationIcon = { AxerLogoDialog() },
            titleDetail = {
                if (all.isNotEmpty()) {
                    Text(
                        text = if (query.isNotBlank()) {
                            stringResource(Res.string.requests_count_filtered, filtered.size, all.size)
                        } else {
                            all.size.toString()
                        },
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                    )
                }
            },
            actions = {
                ServerRunStatus(provider)
                AxerIconButton(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(Res.string.clear_exceptions),
                    onClick = {
                        onClear()
                        viewModel.deleteAll()
                    },
                )
            },
            subheader = {
                if (all.isNotEmpty()) {
                    AxerSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(Res.string.exceptions_filter_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AxerSpace.m)
                            .padding(bottom = AxerSpace.s),
                    )
                }
            },
            emptyContent = {
                EmptyScreen().Screen(
                    image = rememberVectorPainter(Icons.Outlined.WebAssetOff),
                    description = stringResource(Res.string.no_exceptions_desc)
                )
            }
        ) {
            if (filtered.isEmpty()) {
                AxerEmptyState(
                    icon = Icons.Outlined.FilterAltOff,
                    title = stringResource(Res.string.exceptions_no_matches_title),
                    message = stringResource(Res.string.requests_no_matches_body),
                ) {
                    Spacer(Modifier.height(AxerSpace.m))
                    AxerTextButton(
                        text = stringResource(Res.string.clear_filters),
                        onClick = { query = "" },
                    )
                }
                return@ScreenLayout
            }
            val listState = rememberLazyListState()
            listState.FollowTop(filtered.firstOrNull()?.id)
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { item ->
                        ExceptionItem(
                            isSelected = item.id == selectedExceptionID,
                            exception = item,
                            onClick = { onClickToException(item) }
                        )
                    }
                }
                PlatformVerticalScrollBar(listState)
            }
        }
    }
}
