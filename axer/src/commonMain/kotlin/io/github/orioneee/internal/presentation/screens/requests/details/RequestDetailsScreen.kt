package io.github.orioneee.internal.presentation.screens.requests.details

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
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.developer_mark_this_as_important
import io.github.orioneee.axer.generated.resources.har
import io.github.orioneee.axer.generated.resources.important
import io.github.orioneee.axer.generated.resources.no_request_found_with_id
import io.github.orioneee.axer.generated.resources.request_tab
import io.github.orioneee.axer.generated.resources.response_tab
import io.github.orioneee.axer.generated.resources.share
import io.github.orioneee.axer.generated.resources.what_is_important
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.presentation.components.BodySection
import io.github.orioneee.internal.presentation.components.MultiplatformAlertDialog
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.buildStringSection
import io.github.orioneee.internal.presentation.components.canSwipePage
import io.github.orioneee.internal.utils.DataExporter
import io.github.orioneee.internal.utils.toHarFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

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

    fun formatShareText(request: TransactionFull): String {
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
                sb.appendLine(request.responseBody.decodeToString())
            } else {
                sb.appendLine("[Image: ${getSizeText(request.responseBody.size.toLong())}]")
            }
        }

        return sb.toString()
    }

    @Composable
    fun DisplayImportantSection(
        data: List<String>
    ) {
        var isVisibleInfoDialog by remember { mutableStateOf(false) }

        BodySection(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            titleContent = {
                Row(
                    verticalAlignment = Alignment.Companion.CenterVertically,
                ) {
                    Text(
                        buildStringSection(
                            title = stringResource(Res.string.important),
                            content = "",
                            separator = ""
                        )
                    )
                    IconButton(
                        onClick = {
                            isVisibleInfoDialog = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                        )
                    }
                }
            }
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier.Companion
                        .padding(8.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.Companion.Start,
                ) {
                    data.forEach {
                        Text(it)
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
                Text(stringResource(Res.string.developer_mark_this_as_important))
            }
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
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
        val clipboardManager = LocalClipboardManager.current
        val request by viewModel.requestByID.collectAsState(initial = null)
        val state by viewModel.requestByIDState.collectAsStateWithLifecycle(DataState.Loading())
        LaunchedEffect(request) {
            if (request != null && request?.isViewed != true) {
                viewModel.onViewed(request!!)
            }
        }
        val title = request?.let { "${it.method} ${it.host}${it.path}" }.orEmpty()
        ScreenLayout(
            state = state,
            isEmpty = {
                it == null
            },
            topAppBarTitle = title,
            emptyContent = {
                Text(stringResource(Res.string.no_request_found_with_id, requestId))
            },
            navigationIcon = {
                IconButton(
                    onClick = {
                        navController.popBackStack()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBackIosNew,
                        contentDescription = "Back"
                    )
                }
            },
            actions = {
                if (request?.isInProgress() == false) {
                    IconButton(
                        onClick = {
                            val snapshot = request ?: return@IconButton
                            scope.launch {
                                val text = kotlinx.coroutines.withContext(Dispatchers.Default) {
                                    formatShareText(snapshot)
                                }
                                clipboardManager.setText(AnnotatedString(text))
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(Res.string.share)
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val har = listOfNotNull(request).toHarFile()
                                DataExporter.exportHar(har)
                            }
                        }
                    ) {
                        Text(stringResource(Res.string.har))
                    }
                }
            }
        ) { request ->
            Column(
                modifier = Modifier
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                val scope = rememberCoroutineScope()
                val pager = rememberPagerState(
                    initialPage = 1,
                    pageCount = {
                        2
                    }
                )
                TabRow(
                    selectedTabIndex = pager.currentPage,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tab(
                        modifier = Modifier.clip(
                            RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp
                            )
                        ),
                        selected = pager.currentPage == 0,
                        onClick = {
                            scope.launch {
                                pager.animateScrollToPage(0)
                            }
                        },
                        text = { Text(stringResource(Res.string.request_tab)) }
                    )
                    Tab(
                        modifier = Modifier.clip(
                            RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp
                            )
                        ),
                        selected = pager.currentPage == 1,
                        onClick = {
                            scope.launch {
                                pager.animateScrollToPage(1)
                            }
                        },
                        text = { Text(stringResource(Res.string.response_tab)) }
                    )
                }
                if (request != null) {
                    HorizontalPager(
                        userScrollEnabled = canSwipePage,
                        state = pager
                    ) {
                        InspectorPage(request, response = it == 1) {
                            DisplayImportantSection(it)
                        }
                    }
                }
            }
        }
    }
}
