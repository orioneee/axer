package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.ui.platform.Clipboard
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.utils.copyTextToClipboard

actual suspend fun copyLogs(
    clipboard: Clipboard,
    logs: List<LogLine>
) {
    copyTextToClipboard(logs.joinToString("\n"))
}
