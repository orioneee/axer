package io.github.orioneee.internal.presentation.screens.exceptions.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.copy_stack_trace
import io.github.orioneee.axer.generated.resources.events_before_crash
import io.github.orioneee.axer.generated.resources.exception_fatal
import io.github.orioneee.axer.generated.resources.less
import io.github.orioneee.axer.generated.resources.more
import io.github.orioneee.axer.generated.resources.no_exception_found_with_id
import io.github.orioneee.axer.generated.resources.stack_trace
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.exceptions.SessionEvent
import io.github.orioneee.internal.domain.requests.ResponseShort
import io.github.orioneee.internal.logger.formateAsDate
import io.github.orioneee.internal.logger.formateAsTime
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSectionHeader
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.design.letter
import io.github.orioneee.internal.presentation.design.levelColor
import io.github.orioneee.internal.presentation.screens.requests.list.statusColor
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class ExceptionDetails {

    @Composable
    fun Screen(
        navController: NavHostController,
        exceptionID: Long,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: ExceptionDetailsViewModel = koinViewModel {
            parametersOf(provider, exceptionID)
        }
        val data by viewModel.data.collectAsState(null)
        val exception = data?.exception
        val isLoading by viewModel.isLoading.collectAsState(false)
        val clipboard = LocalClipboardManager.current
        val colors = AxerDesign.colors

        ScreenLayout(
            isLoading = isLoading,
            isEmpty = !isLoading && exception == null,
            topAppBarTitle = exception?.error?.name?.substringAfterLast('.').orEmpty(),
            navigationIcon = { AxerBackButton(onClick = { navController.popBackStack() }) },
            titleDetail = {
                if (exception != null) {
                    Text(
                        text = exception.time.formateAsTime(),
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                        maxLines = 1,
                    )
                }
            },
            actions = {
                if (exception != null && exception.error.stackTrace.isNotBlank()) {
                    AxerIconButton(
                        icon = Icons.Outlined.ContentCopy,
                        label = stringResource(Res.string.copy_stack_trace),
                        onClick = { clipboard.setText(AnnotatedString(exception.error.stackTrace)) },
                    )
                }
            },
            emptyContent = {
                Text(
                    text = stringResource(Res.string.no_exception_found_with_id, exceptionID),
                    style = AxerDesign.type.body,
                    color = colors.inkMuted,
                )
            }
        ) {
            if (exception == null) return@ScreenLayout
            val events = data?.events.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = AxerSpace.xl),
            ) {
                Summary(exception)
                if (exception.error.stackTrace.isNotBlank()) {
                    AxerHairline()
                    StackTrace(exception.error.stackTrace)
                }
                if (events.size > 1) {
                    AxerHairline()
                    Timeline(events)
                }
            }
        }
    }

    @Composable
    private fun Summary(exception: AxerException) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.l, vertical = AxerSpace.l),
                verticalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
                ) {
                    if (exception.isFatal) {
                        AxerBadge(text = stringResource(Res.string.exception_fatal), color = colors.danger)
                    }
                    Text(
                        text = exception.error.name,
                        style = type.code,
                        color = colors.inkMuted,
                    )
                }
                if (exception.error.message.isNotBlank()) {
                    Text(
                        text = exception.error.message,
                        style = type.title.copy(fontWeight = type.bodyStrong.fontWeight),
                        color = colors.ink,
                    )
                }
                Text(
                    text = exception.time.formateAsDate(),
                    style = type.numeric,
                    color = colors.inkFaint,
                )
            }
        }
    }

    @Composable
    private fun StackTrace(stackTrace: String) {
        val colors = AxerDesign.colors
        var expanded by rememberSaveable { mutableStateOf(true) }
        val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
        val lines = remember(stackTrace) { stackTrace.lines().filter { it.isNotBlank() } }
        AxerSectionHeader(
            title = stringResource(Res.string.stack_trace),
            detail = lines.size.toString(),
        ) {
            AxerIconButton(
                icon = Icons.Outlined.KeyboardArrowDown,
                label = stringResource(if (expanded) Res.string.less else Res.string.more),
                onClick = { expanded = !expanded },
                modifier = Modifier.rotate(rotation),
            )
        }
        AnimatedVisibility(expanded) {
            val shape = RoundedCornerShape(AxerRadius.m)
            val text = remember(lines, colors) { highlightStackTrace(lines, colors) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.l)
                    .padding(bottom = AxerSpace.l)
                    .clip(shape)
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.line, shape)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = AxerSpace.m, vertical = 10.dp)
            ) {
                SelectionContainer {
                    Text(text = text, style = AxerDesign.type.code, softWrap = false)
                }
            }
        }
    }

    /** Frames recede; the exception lines and their causes stay prominent. */
    private fun highlightStackTrace(lines: List<String>, colors: AxerPalette): AnnotatedString =
        buildAnnotatedString {
            lines.forEachIndexed { index, line ->
                val trimmed = line.trimStart()
                val color = when {
                    index == 0 -> colors.ink
                    trimmed.startsWith("Caused by") -> colors.danger
                    trimmed.startsWith("at ") || trimmed.startsWith("...") -> colors.inkMuted
                    else -> colors.ink
                }
                withStyle(SpanStyle(color = color)) { append(line) }
                if (index != lines.lastIndex) append('\n')
            }
        }

    @Composable
    private fun Timeline(events: List<SessionEvent>) {
        var showAll by rememberSaveable { mutableStateOf(false) }
        val visible = if (showAll) events else events.take(COLLAPSED_EVENTS)
        AxerSectionHeader(
            title = stringResource(Res.string.events_before_crash),
            detail = events.size.toString(),
        )
        Column(Modifier.fillMaxWidth().padding(bottom = AxerSpace.s)) {
            visible.forEachIndexed { index, event ->
                TimelineRow(
                    event = event,
                    isFirst = index == 0,
                    isLast = index == visible.lastIndex,
                )
            }
        }
        if (events.size > COLLAPSED_EVENTS) {
            AxerTextButton(
                text = stringResource(if (showAll) Res.string.less else Res.string.more),
                onClick = { showAll = !showAll },
                modifier = Modifier.padding(start = AxerSpace.s),
                color = AxerDesign.colors.inkMuted,
            )
        }
    }

    @Composable
    private fun TimelineRow(event: SessionEvent, isFirst: Boolean, isLast: Boolean) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        val dot = eventColor(event, colors)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(horizontal = AxerSpace.l),
        ) {
            Text(
                text = event.eventTime.formateAsTime(),
                style = type.numeric,
                color = colors.inkFaint,
                maxLines = 1,
                modifier = Modifier.width(92.dp).padding(top = 7.dp),
            )
            val line = colors.line
            Canvas(Modifier.width(20.dp).fillMaxHeight()) {
                val x = size.width / 2
                val center = 15.dp.toPx()
                val stroke = 1.dp.toPx()
                if (!isFirst) drawLine(line, Offset(x, 0f), Offset(x, center), stroke)
                if (!isLast) drawLine(line, Offset(x, center), Offset(x, size.height), stroke)
                drawCircle(dot, radius = 3.5.dp.toPx(), center = Offset(x, center))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AxerSpace.s, top = 6.dp, bottom = 6.dp),
            ) {
                EventContent(event)
            }
        }
    }

    @Composable
    private fun EventContent(event: SessionEvent) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        when (event) {
            is SessionEvent.Request -> HttpEvent(
                method = event.request.method,
                path = event.request.path,
                trailing = null,
                trailingColor = colors.inkFaint,
            )

            is SessionEvent.Response -> when (val response = event.response) {
                is ResponseShort.Success -> HttpEvent(
                    method = response.method,
                    path = response.path,
                    trailing = response.status.toString(),
                    trailingColor = colors.statusColor(response.status),
                )

                is ResponseShort.Error -> HttpEvent(
                    method = response.method,
                    path = response.path,
                    trailing = response.name.substringAfterLast('.'),
                    trailingColor = colors.danger,
                )
            }

            is SessionEvent.Log -> Row(horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                Text(
                    text = event.logLine.level.letter(),
                    style = type.protocol,
                    color = colors.levelColor(event.logLine.level),
                )
                Text(
                    text = buildString {
                        event.logLine.tag?.let { append(it).append("  ") }
                        append(event.logLine.message)
                    },
                    style = type.code,
                    color = colors.ink,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            is SessionEvent.Exception -> Column {
                Text(
                    text = event.exception.error.name.substringAfterLast('.'),
                    style = type.bodyStrong,
                    color = colors.danger,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (event.exception.error.message.isNotBlank()) {
                    Text(
                        text = event.exception.error.message,
                        style = type.meta,
                        color = colors.inkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    @Composable
    private fun HttpEvent(method: String, path: String, trailing: String?, trailingColor: Color) {
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            Text(
                text = method,
                style = type.protocol.copy(fontWeight = type.bodyStrong.fontWeight),
                color = colors.inkMuted,
            )
            Text(
                text = path,
                style = type.body,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                Text(text = trailing, style = type.protocol, color = trailingColor, maxLines = 1)
            }
        }
    }

    private fun eventColor(event: SessionEvent, colors: AxerPalette): Color = when (event) {
        is SessionEvent.Exception -> colors.danger
        is SessionEvent.Log -> colors.levelColor(event.logLine.level)
        is SessionEvent.Request -> colors.inkFaint
        is SessionEvent.Response -> when (val response = event.response) {
            is ResponseShort.Error -> colors.danger
            is ResponseShort.Success -> colors.statusColor(response.status)
        }
    }

    private companion object {
        const val COLLAPSED_EVENTS = 6
    }
}
