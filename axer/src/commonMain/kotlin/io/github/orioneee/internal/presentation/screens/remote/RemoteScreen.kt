package io.github.orioneee.internal.presentation.screens.remote

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alexzhirkevich.compottie.LottieComposition
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.access_token
import io.github.orioneee.axer.generated.resources.access_token_generate
import io.github.orioneee.axer.generated.resources.access_token_off
import io.github.orioneee.axer.generated.resources.access_token_on
import io.github.orioneee.axer.generated.resources.access_token_placeholder
import io.github.orioneee.axer.generated.resources.access_token_save
import io.github.orioneee.axer.generated.resources.access_token_turn_off
import io.github.orioneee.axer.generated.resources.axer_server
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.axer.generated.resources.mcp_off
import io.github.orioneee.axer.generated.resources.mcp_title
import io.github.orioneee.axer.generated.resources.remote_address
import io.github.orioneee.axer.generated.resources.remote_browser
import io.github.orioneee.axer.generated.resources.remote_claude_code
import io.github.orioneee.axer.generated.resources.remote_debugger
import io.github.orioneee.axer.generated.resources.remote_emulator
import io.github.orioneee.axer.generated.resources.server_off
import io.github.orioneee.axer.generated.resources.start_server
import io.github.orioneee.axer.generated.resources.stop_server
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.presentation.components.accessTokenState
import io.github.orioneee.internal.presentation.components.generateAccessToken
import io.github.orioneee.internal.presentation.components.getServerIp
import io.github.orioneee.internal.presentation.components.isAccessTokenChar
import io.github.orioneee.internal.presentation.components.mcpStatusFlow
import io.github.orioneee.internal.presentation.components.startMcpIfCan
import io.github.orioneee.internal.presentation.components.startServerIfCan
import io.github.orioneee.internal.presentation.components.stopMcpIfCan
import io.github.orioneee.internal.presentation.components.stopServerIfCan
import io.github.orioneee.internal.presentation.components.toLottieColor
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerToolbar
import io.github.orioneee.internal.remote.axerWebUiUrl
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.utils.replaceColorsInLottieJson
import org.jetbrains.compose.resources.stringResource

private const val PLAY = 0.07462f
private const val PAUSE = 0.537f
private const val WIFI_SPLIT = 0.8f
private val wifiRange = 0f to 62f / 72f
private val noInternetRange = 0f to 20f / 61f
private val LABEL_WIDTH = 120.dp
private val NARROW = 480.dp

@Composable
internal fun RemoteScreen(onBack: () -> Unit) {
    val provider = LocalAxerDataProvider.current
    val serverStatus by remember(provider) { provider.isServerRunning() }
        .collectAsStateWithLifecycle(AxerServerStatus.NotSupported)
    val mcpStatus by remember { mcpStatusFlow() }.collectAsStateWithLifecycle(AxerServerStatus.NotSupported)
    val pausePlay by rememberLottieComposition {
        LottieCompositionSpec.JsonString(Res.readBytes("files/pause_play.json").decodeToString())
    }
    val ip = getServerIp()
    val showLocal = provider.isLocal

    Column(Modifier.fillMaxSize().background(AxerDesign.colors.surface)) {
        AxerToolbar(
            title = stringResource(Res.string.remote_debugger),
            leading = { AxerBackButton(onClick = onBack) },
        )
        AxerHairline()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (serverStatus != AxerServerStatus.NotSupported) {
                val server = serverStatus as? AxerServerStatus.Started
                ServerHero(server?.let { "${ip ?: "localhost"}:${it.port}" }, pausePlay)
                if (server != null && showLocal && ip != null) {
                    val url = axerWebUiUrl(ip, server.port)
                    PropertyRow(stringResource(Res.string.remote_browser), url, valueColor = AxerDesign.colors.accent) {
                        OpenButton(url)
                        CopyButton(url)
                    }
                }
            }
            if (showLocal && mcpStatus != AxerServerStatus.NotSupported) {
                McpSection(mcpStatus as? AxerServerStatus.Started, ip, pausePlay)
                TokenSection()
            }
        }
    }
}

@Composable
private fun ServerHero(address: String?, pausePlay: LottieComposition?) {
    val colors = AxerDesign.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val isNarrow = maxWidth < NARROW
        val button = @Composable {
            RunButton(address != null, pausePlay) { if (address != null) stopServerIfCan() else startServerIfCan() }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = AxerSpace.l, vertical = AxerSpace.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) { ServerAnimation(address != null) }
                Column(
                    modifier = Modifier.weight(1f).padding(start = AxerSpace.l),
                    verticalArrangement = Arrangement.spacedBy(AxerSpace.xs),
                ) {
                    Text(stringResource(Res.string.axer_server), style = AxerDesign.type.meta, color = colors.inkMuted)
                    AnimatedContent(address) { text ->
                        SelectionContainer {
                            Text(
                                text = text ?: stringResource(Res.string.server_off),
                                style = if (text != null) {
                                    AxerDesign.type.code.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                                } else {
                                    AxerDesign.type.heading.copy(fontSize = 24.sp, lineHeight = 30.sp)
                                },
                                color = if (text != null) colors.ink else colors.inkFaint,
                            )
                        }
                    }
                }
                if (!isNarrow) button()
            }
            if (isNarrow) {
                Box(Modifier.padding(top = AxerSpace.m)) { button() }
            }
        }
    }
    AxerHairline()
}

@Composable
private fun McpSection(running: AxerServerStatus.Started?, ip: String?, pausePlay: LottieComposition?) {
    val address = running?.let { "${ip ?: "localhost"}:${it.port}" }
    GroupHeader(
        title = stringResource(Res.string.mcp_title),
        state = if (running != null) null else stringResource(Res.string.mcp_off),
    ) {
        RunButton(running != null, pausePlay) { if (running != null) stopMcpIfCan() else startMcpIfCan() }
    }
    if (running == null || address == null) return
    val token = accessTokenState()
    val claude = "claude mcp add --transport http axer http://$address/mcp" +
            if (token.isEmpty()) "" else " --header \"Authorization: Bearer $token\""
    val adb = "adb forward tcp:${running.port} tcp:${running.port}"
    PropertyRow(stringResource(Res.string.remote_address), address) { CopyButton(address) }
    PropertyRow(stringResource(Res.string.remote_claude_code), claude) { CopyButton(claude) }
    PropertyRow(stringResource(Res.string.remote_emulator), adb) { CopyButton(adb) }
}

@Composable
private fun TokenSection() {
    val saved = accessTokenState()
    var draft by remember(saved) { mutableStateOf(saved) }
    GroupHeader(
        title = stringResource(Res.string.access_token),
        state = stringResource(if (saved.isEmpty()) Res.string.access_token_off else Res.string.access_token_on),
    ) {
        AxerButton(
            text = stringResource(if (saved.isEmpty()) Res.string.access_token_generate else Res.string.access_token_turn_off),
            onClick = { AxerSettings.accessToken.set(if (saved.isEmpty()) generateAccessToken() else "") },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AxerSpace.l, vertical = AxerSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        AxerCodeField(
            value = draft,
            onValueChange = { text -> draft = text.filter(::isAccessTokenChar) },
            placeholder = stringResource(Res.string.access_token_placeholder),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        if (draft != saved) {
            AxerButton(
                text = stringResource(Res.string.access_token_save),
                onClick = { AxerSettings.accessToken.set(draft) },
                kind = AxerButtonKind.Primary,
            )
        } else if (saved.isNotEmpty()) {
            CopyButton(saved)
        }
    }
    AxerHairline()
}

@Composable
private fun GroupHeader(title: String, state: String?, action: @Composable () -> Unit) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceRaised)
            .heightIn(min = 48.dp)
            .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AxerDesign.type.bodyStrong, color = colors.ink)
            if (state != null) Text(state, style = AxerDesign.type.meta, color = colors.inkFaint)
        }
        action()
    }
    AxerHairline()
}

@Composable
private fun PropertyRow(
    label: String,
    value: String,
    valueColor: Color = AxerDesign.colors.ink,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = AxerDesign.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < NARROW) {
            Column(Modifier.fillMaxWidth().padding(start = AxerSpace.l, end = AxerSpace.xs, top = AxerSpace.s)) {
                Text(label, style = AxerDesign.type.meta, color = colors.inkMuted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(value, style = AxerDesign.type.code, color = valueColor)
                    }
                    actions()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = AxerSpace.l, end = AxerSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = AxerDesign.type.meta, color = colors.inkMuted, modifier = Modifier.width(LABEL_WIDTH))
                SelectionContainer(Modifier.weight(1f).padding(vertical = AxerSpace.s)) {
                    Text(value, style = AxerDesign.type.code, color = valueColor)
                }
                actions()
            }
        }
    }
    AxerHairline(Modifier.padding(start = AxerSpace.l))
}

@Composable
private fun CopyButton(text: String) {
    val clipboard = LocalClipboardManager.current
    AxerIconButton(
        icon = Icons.Outlined.ContentCopy,
        label = stringResource(Res.string.copy),
        onClick = { clipboard.setText(AnnotatedString(text)) },
    )
}

@Composable
private fun OpenButton(url: String) {
    val uriHandler = LocalUriHandler.current
    AxerIconButton(
        icon = Icons.Outlined.OpenInBrowser,
        label = url,
        onClick = { runCatching { uriHandler.openUri(url) } },
    )
}

@Composable
private fun RunButton(isRunning: Boolean, composition: LottieComposition?, onClick: () -> Unit) {
    val colors = AxerDesign.colors
    val progress = remember { Animatable(if (isRunning) PAUSE else PLAY) }
    LaunchedEffect(isRunning) {
        if (isRunning) progress.animateBetween(to = PAUSE, target = 0.5f)
        else progress.animateBetween(to = PLAY, target = 1f)
    }
    val background by animateColorAsState(if (isRunning) colors.surface else colors.accent)
    val content by animateColorAsState(if (isRunning) colors.ink else colors.onAccent)
    val border by animateColorAsState(if (isRunning) colors.lineStrong else Color.Transparent)
    val shape = RoundedCornerShape(AxerRadius.m)
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp, end = AxerSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = rememberLottiePainter(composition = composition, progress = { progress.value }),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(if (isRunning) Res.string.stop_server else Res.string.start_server),
            style = AxerDesign.type.label,
            color = content,
        )
    }
}

@Composable
private fun ServerAnimation(isRunning: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val wifi by rememberLottieComposition(primary) {
        LottieCompositionSpec.JsonString(
            Res.readBytes("files/server_run.json").decodeToString().replace("[1,1,1]", primary.toLottieColor())
        )
    }
    val noInternet by rememberLottieComposition(error, outline) {
        val json = Res.readBytes("files/no_internet.json").decodeToString().replaceColorsInLottieJson {
            when (it) {
                Color(0.90588236f, 0.2627451f, 0.2627451f, 1.0f) -> error
                Color(0.050980393f, 0.48235294f, 0.98039216f, 1.0f) -> outline
                else -> it
            }
        }
        LottieCompositionSpec.JsonString(json)
    }
    val state = remember { Animatable(if (isRunning) 0f else 2f) }
    LaunchedEffect(isRunning) {
        val target = if (isRunning) 0f else 2f
        val duration = (kotlin.math.abs(state.value - target) * 750).toInt()
        state.animateTo(target, tween(duration, easing = LinearEasing))
    }
    Box(contentAlignment = Alignment.Center) {
        Image(
            painter = rememberLottiePainter(
                composition = wifi,
                progress = { (WIFI_SPLIT - state.value.coerceIn(0f, WIFI_SPLIT)).scale(WIFI_SPLIT, wifiRange) },
            ),
            contentDescription = null,
            modifier = Modifier.requiredSize(64.dp),
        )
        Image(
            painter = rememberLottiePainter(
                composition = noInternet,
                progress = { (state.value.coerceIn(WIFI_SPLIT, 2f) - WIFI_SPLIT).scale(WIFI_SPLIT, noInternetRange) },
            ),
            contentDescription = null,
            modifier = Modifier.requiredSize(128.dp),
        )
    }
}

private fun Float.scale(max: Float, range: Pair<Float, Float>): Float =
    range.first + this / max * (range.second - range.first)

private suspend fun Animatable<Float, AnimationVector1D>.animateBetween(to: Float, target: Float) {
    if (value == to) return
    animateTo(target, tween(700))
    snapTo(to)
}
