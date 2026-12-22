package io.github.orioneee.internal.presentation.screens.requests.details

import io.github.orioneee.axer.generated.resources.messages_tab
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.domain.requests.data.closeDescription
import io.github.orioneee.internal.domain.requests.data.webSocketStatus
import io.github.orioneee.internal.presentation.screens.requests.websocket.WebSocketMessagesPage
import io.github.orioneee.internal.presentation.screens.requests.websocket.shareText

import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.FileDownload
import io.github.orioneee.axer.generated.resources.export_har
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.copy_curl
import io.github.orioneee.axer.generated.resources.developer_mark_this_as_important
import io.github.orioneee.axer.generated.resources.har
import io.github.orioneee.axer.generated.resources.important
import io.github.orioneee.axer.generated.resources.mock_this
import io.github.orioneee.axer.generated.resources.no_request_found_with_id
import io.github.orioneee.axer.generated.resources.request_tab
import io.github.orioneee.axer.generated.resources.response_tab
import io.github.orioneee.axer.generated.resources.share
import io.github.orioneee.axer.generated.resources.what_is_important
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.presentation.navigation.requests.navigateToMockRule
import io.github.orioneee.internal.presentation.screens.requests.mock.MockNote
import io.github.orioneee.internal.presentation.screens.requests.mock.mocking
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.presentation.components.MultiplatformAlertDialog
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.canSwipePage
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import io.github.orioneee.internal.utils.DataExporter
import io.github.orioneee.internal.utils.HarSource
import io.github.orioneee.internal.utils.readableBody
import io.github.orioneee.internal.utils.toCurl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import io.github.orioneee.internal.utils.copyText

internal class RequestDetailsScreen {

    fun getSizeText(size: Long): String {
        return if (
            size < 1024
        ) {
            "$size bytes"
        } else if (size < 1024 * 1024) {
            "${size / 1024} KB"
        } else {
            "${size / (1024 * 1024)} MB"
        }
    }

    fun formatShareText(
        request: TransactionFull,
        connection: WebSocketConnection? = null,
        messages: List<WebSocketMessage> = emptyList(),
    ): String {
        val sb = StringBuilder()
        val ssl = request.fullUrl.startsWith("https", ignoreCase = true)
        sb.appendLine("URL: ${request.fullUrl}")
        sb.appendLine("Method: ${request.method}")
        if (request.responseStatus != null) {
            sb.appendLine("Status: Complete")
            sb.appendLine("Response: ${request.responseStatus}")
        } else if (request.error != null) {
            sb.appendLine("Status: Failed")
        } else {
            sb.appendLine("Status: In Progress")
        }
        if (ssl) sb.appendLine("SSL: Yes")
        sb.appendLine()

        val tz = TimeZone.currentSystemDefault()
        val requestTime = Instant.fromEpochMilliseconds(request.sendTime).toLocalDateTime(tz)
        sb.appendLine("Request time: $requestTime")
        if (request.responseTime != null) {
            val responseTime = Instant.fromEpochMilliseconds(request.responseTime).toLocalDateTime(tz)
            sb.appendLine("Response time: $responseTime")
            sb.appendLine("Duration: ${request.totalTime} ms")
        }
        sb.appendLine()

        val reqSize = request.requestBody?.size?.toLong() ?: 0L
        val respSize = request.responseBody?.size?.toLong() ?: 0L
        sb.appendLine("Request size: ${getSizeText(reqSize)}")
        sb.appendLine("Response size: ${getSizeText(respSize)}")
        sb.appendLine("Total size: ${getSizeText(reqSize + respSize)}")

        sb.appendLine()
        sb.appendLine("---------- Request ----------")
        sb.appendLine()
        request.requestHeaders.forEach { (key, value) ->
            sb.appendLine("$key: $value")
        }
        if (request.requestBody != null && request.requestBody.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(request.requestBody.decodeToString())
        }

        sb.appendLine()
        sb.appendLine("---------- Response ----------")
        sb.appendLine()
        request.responseHeaders.forEach { (key, value) ->
            sb.appendLine("$key: $value")
        }
        if (request.error != null) {
            sb.appendLine()
            sb.appendLine("Error: ${request.error.name}: ${request.error.message}")
            sb.appendLine(request.error.stackTrace)
        } else if (request.responseBody != null && request.responseBody.isNotEmpty()) {
            sb.appendLine()
            if (request.responseDefaultType != BodyType.IMAGE) {
                val mime = request.responseHeaders.entries
                    .firstOrNull { it.key.equals("Content-Type", true) }?.value.orEmpty()
                sb.appendLine(
                    readableBody(request.responseBody, mime)?.text ?: request.responseBody.decodeToString()
                )
            } else {
                sb.appendLine("[Image: ${getSizeText(request.responseBody.size.toLong())}]")
            }
        }

        if (connection != null) {
            sb.appendLine()
            sb.appendLine("---------- WebSocket ----------")
            sb.appendLine()
            sb.appendLine("State: ${webSocketStatus(request, connection).name}")
            connection.closeDescription()?.let { sb.appendLine("Closed: $it") }
            sb.appendLine("Messages: ${connection.sentCount} sent, ${connection.receivedCount} received")
            val opened = connection.openedTime ?: request.sendTime
            messages.forEach {
                sb.appendLine()
                sb.appendLine(it.shareText(opened))
            }
        }

        return sb.toString()
    }

    private fun <T> DataState<T>.data(): T? = (this as? DataState.Success)?.data

    @Composable
    fun DisplayImportantSection(
        data: List<String>
    ) {
        var isVisibleInfoDialog by remember { mutableStateOf(false) }
        val colors = AxerDesign.colors
        val type = AxerDesign.type
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AxerSpace.s, vertical = AxerSpace.xs)
                .clip(RoundedCornerShape(AxerRadius.m))
                .background(colors.accentSoft)
                .padding(start = AxerSpace.m, end = AxerSpace.xs, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.important),
                    style = type.label,
                    color = colors.accent,
                    modifier = Modifier.weight(1f),
                )
                AxerIconButton(
                    icon = Icons.Outlined.Info,
                    label = stringResource(Res.string.what_is_important),
                    onClick = { isVisibleInfoDialog = true },
                )
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    data.forEach {
                        Text(it, style = type.body, color = colors.ink)
                    }
                }
            }
        }
        MultiplatformAlertDialog(
            isShowDialog = isVisibleInfoDialog,
            onDismiss = {
                isVisibleInfoDialog = false
            },
            title = {
                Text(stringResource(Res.string.what_is_important))
            },
            content = {
                Text(stringResource(Res.string.developer_mark_this_as_important), style = AxerDesign.type.body)
            }
        )
    }

    @Composable
    fun Screen(
        navController: NavHostController,
        requestId: Long,
    ) {
        val provider = LocalAxerDataProvider.current
        val viewModel: RequestDetailsViewModel = koinViewModel {
            parametersOf(provider, requestId)
        }
        val scope = rememberCoroutineScope()
        val request by viewModel.requestByID.collectAsState(initial = null)
        val state by viewModel.requestByIDState.collectAsStateWithLifecycle(DataState.Loading())
        val mocking by remember(provider) { provider.mocking() }.collectAsStateWithLifecycle(null)
        // WebSockets get a third tab with their messages, and open on it.
        val isWebSocket = request?.isWebSocket == true
        val pager = rememberPagerState(
            initialPage = 1,
            pageCount = { if (isWebSocket) 3 else 2 }
        )
        LaunchedEffect(isWebSocket) {
            if (isWebSocket) pager.scrollToPage(2)
        }
        LaunchedEffect(request) {
            if (request != null && request?.isViewed != true) {
                viewModel.onViewed(request!!)
            }
        }
        val title = request?.let { "${it.method} ${it.path.substringBefore('?')}" }.orEmpty()
        ScreenLayout(
            state = state,
            isEmpty = {
                it == null
            },
            topAppBarTitle = title,
            emptyContent = {
                Text(
                    text = stringResource(Res.string.no_request_found_with_id, requestId),
                    style = AxerDesign.type.body,
                    color = AxerDesign.colors.inkMuted,
                )
            },
            navigationIcon = {
                AxerBackButton(onClick = { navController.popBackStack() })
            },
            actions = {
                if (request?.isInProgress() == false) {
                    if (!isWebSocket && mocking?.canEdit == true) {
                        AxerIconButton(
                            icon = Icons.AutoMirrored.Outlined.AltRoute,
                            label = stringResource(Res.string.mock_this),
                            onClick = { navController.navigateToMockRule(requestId = requestId) },
                        )
                    }
                    AxerIconButton(
                        icon = Icons.Outlined.ContentCopy,
                        label = stringResource(Res.string.share),
                        onClick = {
                            val snapshot = request ?: return@AxerIconButton
                            scope.launch {
                                val connection = if (snapshot.isWebSocket) viewModel.webSocketConnection.value.data() else null
                                val messages = if (snapshot.isWebSocket) viewModel.webSocketMessages.value.data().orEmpty() else emptyList()
                                val text = kotlinx.coroutines.withContext(Dispatchers.Default) {
                                    formatShareText(snapshot, connection, messages)
                                }
                                copyText(text)
                            }
                        },
                    )
                    if (!isWebSocket) {
                        AxerIconButton(
                            icon = Icons.Outlined.Terminal,
                            label = stringResource(Res.string.copy_curl),
                            onClick = {
                                val snapshot = request ?: return@AxerIconButton
                                scope.launch {
                                    val text = kotlinx.coroutines.withContext(Dispatchers.Default) { snapshot.toCurl() }
                                    copyText(text)
                                }
                            },
                        )
                    }
                    AxerIconButton(
                        icon = Icons.Outlined.FileDownload,
                        label = stringResource(Res.string.export_har),
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val snapshot = request ?: return@launch
                                val messages = if (snapshot.isWebSocket) {
                                    viewModel.webSocketMessages.value.data().orEmpty()
                                } else {
                                    null
                                }
                                try {
                                    DataExporter.exportHarStreaming(flowOf(HarSource(snapshot, messages)))
                                } catch (e: Throwable) {
                                    if (e is CancellationException) throw e
                                    SnackBarController.showSnackBar(text = "Error exporting the request: ${e.message}")
                                }
                            }
                        },
                    )
                }
            },
            subheader = {
                if (request != null) {
                    AxerSegmented(
                        options = listOfNotNull(
                            stringResource(Res.string.request_tab),
                            stringResource(Res.string.response_tab),
                            if (isWebSocket) stringResource(Res.string.messages_tab) else null,
                        ),
                        selectedIndex = pager.currentPage,
                        onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                        modifier = Modifier
                            .padding(horizontal = AxerSpace.m)
                            .padding(bottom = AxerSpace.s),
                    )
                }
                request?.mock?.let { mark ->
                    // The rule may have been deleted since.
                    val rule = mocking?.takeIf { it.canEdit }?.config?.rules?.firstOrNull { it.id == mark.ruleId }
                    MockNote(mark, onClick = rule?.let { { navController.navigateToMockRule(ruleId = it.id) } })
                }
            }
        ) { request ->
            if (request != null) {
                HorizontalPager(
                    userScrollEnabled = canSwipePage,
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 2) {
                        val connection by viewModel.webSocketConnection.collectAsStateWithLifecycle()
                        val messages by viewModel.webSocketMessages.collectAsStateWithLifecycle()
                        WebSocketMessagesPage(request, connection, messages)
                    } else {
                        InspectorPage(request, response = page == 1) {
                            DisplayImportantSection(it)
                        }
                    }
                }
            }
        }
    }
}
