package io.github.orioneee.internal.utils

import kotlinx.coroutines.flow.Flow
import io.github.orioneee.internal.domain.logs.LogLine
import kotlinx.serialization.json.Json

import java.io.File
import javax.swing.JFileChooser

internal actual object DataExporter {
    val json = Json {
        prettyPrint = true
        isLenient = true
    }
    actual fun exportLogs(logs: List<LogLine>) {
        val textContent = logs.joinToString("\n") { it.toString() }
        exportText(textContent, "logs_${System.currentTimeMillis()}.txt")
    }

    fun chooseFile(
        filename: String
    ): File? {
        val fileChooser = JFileChooser().apply {
            dialogTitle = "Save As"
            selectedFile = File(filename)
        }

        val userSelection = fileChooser.showSaveDialog(null)
        return if (userSelection == JFileChooser.APPROVE_OPTION) {
            fileChooser.selectedFile
        } else {
            null
        }
    }

    actual fun exportText(text: String, filename: String) {
        val file = chooseFile(filename) ?: return
        file.writeText(text)
    }

    actual suspend fun exportHarStreaming(requests: Flow<HarSource>) {
        val file = chooseFile("har_${System.currentTimeMillis()}.har") ?: return
        try {
            file.bufferedWriter().use { writer ->
                streamHarJson(requests) { writer.write(it) }
            }
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }

}
