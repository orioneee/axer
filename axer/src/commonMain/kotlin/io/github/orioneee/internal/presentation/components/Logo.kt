package io.github.orioneee.internal.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.BugReport
import io.github.orioneee.axer.generated.resources.about_axer
import io.github.orioneee.axer.generated.resources.appearance
import io.github.orioneee.axer.generated.resources.remote_debugger
import io.github.orioneee.axer.generated.resources.theme_dark
import io.github.orioneee.axer.generated.resources.theme_light
import io.github.orioneee.axer.generated.resources.theme_system
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.axer_description
import io.github.orioneee.axer.generated.resources.github
import io.github.orioneee.axer.generated.resources.ic_logo
import io.github.orioneee.axer.generated.resources.ic_nest_remote
import io.github.orioneee.axer.generated.resources.logo_description
import io.github.orioneee.axer.generated.resources.report_bug
import io.github.orioneee.axer.generated.resources.version_format
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.domain.other.Theme
import io.github.orioneee.internal.storage.AxerSettings
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun AxerLogo(
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(Res.drawable.ic_logo),
        contentDescription = stringResource(Res.string.logo_description),
        tint = Color.Unspecified,
        modifier = modifier
    )
}


@Composable
fun AxerLogoDialog() {
    val currentTheme by AxerSettings.themeFlow.collectAsState(AxerSettings.theme.get())
    val isShowInfoDialog = remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val colors = AxerDesign.colors
    val themes = listOf(Theme.FOLLOW_SYSTEM, Theme.LIGHT, Theme.DARK)
    AxerIconButton(
        label = stringResource(Res.string.about_axer),
        onClick = { isShowInfoDialog.value = true },
    ) {
        AxerLogo(Modifier.size(22.dp))
    }
    MultiplatformAlertDialog(
        state = isShowInfoDialog,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
            ) {
                AxerLogo(Modifier.size(40.dp))
                Column {
                    Text("Axer", style = AxerDesign.type.heading, color = colors.ink)
                    Text(
                        text = stringResource(Res.string.version_format, BuildKonfig.VERSION_NAME),
                        style = AxerDesign.type.numeric,
                        color = colors.inkFaint,
                    )
                }
            }
        },
        content = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AxerSpace.l)
            ) {
                Text(
                    text = stringResource(Res.string.axer_description),
                    style = AxerDesign.type.body,
                    color = colors.inkMuted,
                )
                Column(verticalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                    Text(
                        text = stringResource(Res.string.appearance),
                        style = AxerDesign.type.label,
                        color = colors.ink,
                    )
                    AxerSegmented(
                        options = listOf(
                            stringResource(Res.string.theme_system),
                            stringResource(Res.string.theme_light),
                            stringResource(Res.string.theme_dark),
                        ),
                        selectedIndex = themes.indexOf(currentTheme).coerceAtLeast(0),
                        onSelect = { AxerSettings.theme.set(themes[it]) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                    AxerButton(
                        text = stringResource(Res.string.github),
                        onClick = { uriHandler.openUri("https://github.com/orioneee/Axer") },
                    )
                    AxerButton(
                        text = stringResource(Res.string.report_bug),
                        icon = Icons.Outlined.BugReport,
                        onClick = { uriHandler.openUri("https://github.com/orioneee/Axer/issues") },
                    )
                }
            }
        }
    )
}

internal expect fun getServerIp(): String?
internal expect fun startServerIfCan()
internal expect fun stopServerIfCan()

internal fun Color.toLottieColor(): String {
    val red = red.toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }
    val green = green.toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }
    val blue = blue.toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }
    val alpha = alpha.toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }
    return "[${red},${green},${blue},${alpha}]"
}

@Composable
internal fun ServerRunStatus(
    axerDataProvider: AxerDataProvider
) {
    val status by axerDataProvider.isServerRunning()
        .collectAsStateWithLifecycle(AxerServerStatus.NotSupported)
    if (status == AxerServerStatus.NotSupported) return
    val openRemote = LocalOpenRemote.current
    val color by animateColorAsState(
        if (status is AxerServerStatus.Started) AxerDesign.colors.accent else AxerDesign.colors.inkFaint
    )
    AxerIconButton(
        label = stringResource(Res.string.remote_debugger),
        onClick = openRemote,
    ) {
        Icon(
            painterResource(Res.drawable.ic_nest_remote),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
    }
}

internal val LocalOpenRemote = staticCompositionLocalOf<() -> Unit> { {} }
