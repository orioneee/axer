package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.axer.generated.resources.mcp_adb_hint
import io.github.orioneee.axer.generated.resources.mcp_connect_hint
import io.github.orioneee.axer.generated.resources.mcp_off
import io.github.orioneee.axer.generated.resources.mcp_running
import io.github.orioneee.axer.generated.resources.mcp_title
import io.github.orioneee.axer.generated.resources.start_mcp
import io.github.orioneee.axer.generated.resources.stop_mcp
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource

internal expect fun mcpStatusFlow(): Flow<AxerServerStatus>
internal expect fun startMcpIfCan()
internal expect fun stopMcpIfCan()

/** Start/stop switch for the MCP server, with the commands to connect an agent while it runs. */
@Composable
internal fun McpSection(modifier: Modifier = Modifier) {
    val status by remember { mcpStatusFlow() }.collectAsStateWithLifecycle(AxerServerStatus.NotSupported)
    if (status == AxerServerStatus.NotSupported) return
    val running = status as? AxerServerStatus.Started
    val address = running?.let { "${getServerIp() ?: "localhost"}:${it.port}" }
    val colors = AxerDesign.colors
    val type = AxerDesign.type

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        AxerHairline()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AxerSpace.xxs)) {
                Text(stringResource(Res.string.mcp_title), style = type.bodyStrong, color = colors.ink)
                Text(
                    text = if (running != null) stringResource(Res.string.mcp_running, address.orEmpty())
                    else stringResource(Res.string.mcp_off),
                    style = type.meta,
                    color = if (running != null) colors.success else colors.inkMuted,
                )
            }
            AxerButton(
                text = stringResource(if (running != null) Res.string.stop_mcp else Res.string.start_mcp),
                onClick = { if (running != null) stopMcpIfCan() else startMcpIfCan() },
                kind = if (running != null) AxerButtonKind.Secondary else AxerButtonKind.Primary,
            )
        }
        if (running != null) {
            val token = accessTokenState()
            CommandLine(
                caption = stringResource(Res.string.mcp_connect_hint),
                command = "claude mcp add --transport http axer http://$address/mcp" +
                        if (token.isEmpty()) "" else " --header \"Authorization: Bearer $token\"",
            )
            CommandLine(
                caption = stringResource(Res.string.mcp_adb_hint),
                command = "adb forward tcp:${running.port} tcp:${running.port}",
            )
        }
    }
}

@Composable
private fun CommandLine(caption: String, command: String) {
    val clipboard = LocalClipboardManager.current
    val colors = AxerDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(AxerSpace.xs)) {
        Text(caption, style = AxerDesign.type.meta, color = colors.inkMuted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceRaised, RoundedCornerShape(AxerRadius.m))
                .padding(start = AxerSpace.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionContainer(Modifier.weight(1f).padding(vertical = AxerSpace.s)) {
                Text(command, style = AxerDesign.type.code, color = colors.ink)
            }
            AxerIconButton(
                icon = Icons.Outlined.ContentCopy,
                label = stringResource(Res.string.copy),
                onClick = { clipboard.setText(AnnotatedString(command)) },
            )
        }
    }
}
