package io.github.orioneee.internal.presentation.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline
import org.jetbrains.compose.resources.stringResource

/**
 * App frame: a slim rail on the left when there is room for panes, a bottom
 * bar on phones. The rail sits on the canvas so panels read as raised sheets.
 */
@Composable
internal fun AxerNavigationFrame(
    destinations: List<FlowDestinations>,
    currentRoute: String?,
    onSelect: (FlowDestinations) -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = AxerDesign.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.canvas)) {
        val showNavigation = destinations.size > 1
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                if (showNavigation) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(76.dp)
                            .windowInsetsPadding(
                                WindowInsets.navigationBars.only(WindowInsetsSides.Start)
                            )
                            .padding(vertical = AxerSpace.m),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AxerSpace.xs),
                    ) {
                        destinations.forEach { destination ->
                            RailItem(
                                destination = destination,
                                selected = destination.route == currentRoute,
                                onClick = { onSelect(destination) },
                            )
                        }
                    }
                    AxerVerticalHairline(color = colors.lineStrong)
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                if (showNavigation) {
                    AxerHairline(color = colors.lineStrong)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .height(56.dp),
                    ) {
                        destinations.forEach { destination ->
                            BarItem(
                                destination = destination,
                                selected = destination.route == currentRoute,
                                onClick = { onSelect(destination) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailItem(
    destination: FlowDestinations,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AxerDesign.colors
    val tile by animateColorAsState(
        if (selected) colors.accentSoft else colors.canvas,
        label = "railTile",
    )
    val icon by animateColorAsState(
        if (selected) colors.accent else colors.inkMuted,
        label = "railIcon",
    )
    val label = stringResource(destination.label)
    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(AxerRadius.m))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 30.dp)
                .clip(RoundedCornerShape(AxerRadius.m))
                .background(tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(destination.icon, contentDescription = null, tint = icon, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(AxerSpace.xs))
        Text(
            text = label,
            style = AxerDesign.type.caption,
            color = if (selected) colors.ink else colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BarItem(
    destination: FlowDestinations,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val icon by animateColorAsState(
        if (selected) colors.accent else colors.inkFaint,
        label = "barIcon",
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            // Keep the ripple a rounded tile inside the bar, not a slab across its height.
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(AxerRadius.m))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(destination.icon, contentDescription = null, tint = icon, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = stringResource(destination.label),
            style = AxerDesign.type.caption,
            color = if (selected) colors.ink else colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
