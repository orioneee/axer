package io.github.orioneee.internal.utils

import io.github.orioneee.internal.domain.logs.LogLine
import kotlinx.coroutines.flow.Flow

internal expect object DataExporter {
    fun exportLogs(logs: List<LogLine>)

    fun exportText(text: String, filename: String)
    fun exportHar(har: HarFile)
    suspend fun exportHarStreaming(requests: Flow<HarSource>)
}