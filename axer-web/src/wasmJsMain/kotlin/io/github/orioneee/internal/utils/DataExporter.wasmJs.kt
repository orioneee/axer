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

    actual suspend fun exportHarStreaming(requests: Flow<HarSource>) {
        val parts = newFileParts()
        val pending = StringBuilder()
        streamHarJson(requests) { chunk ->
            pending.append(chunk)
            if (pending.length >= TEXT_STEP) {
                addFilePart(parts, pending.toString())
                pending.clear()
            }
        }
        addFilePart(parts, pending.toString())
        downloadFile(parts, "har_${now()}.har")
    }
}
