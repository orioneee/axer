package io.github.orioneee.internal.utils

import kotlinx.coroutines.flow.Flow
import io.github.orioneee.internal.domain.logs.LogLine
import kotlin.time.Clock

internal actual object DataExporter {
    private fun now() = Clock.System.now().toEpochMilliseconds()

    actual fun exportLogs(logs: List<LogLine>) {
        exportText(logs.joinToString("\n") { it.toString() }, "logs_${now()}.txt")
    }

    actual fun exportText(text: String, filename: String) {
        downloadTextFile(text, filename)
    }

    actual fun exportHar(har: HarFile) {
        downloadTextFile(HarJson.encodeToString(HarFile.serializer(), har), "har_${now()}.har")
    }

    actual suspend fun exportHarStreaming(requests: Flow<HarSource>) {
        val sb = StringBuilder()
        streamHarJson(requests) { chunk -> sb.append(chunk) }
        downloadTextFile(sb.toString(), "har_${now()}.har")
    }
}
