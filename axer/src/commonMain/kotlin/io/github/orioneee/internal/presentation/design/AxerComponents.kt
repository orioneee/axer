package io.github.orioneee.internal.presentation.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 1dp separator in [AxerPalette.line]. */
@Composable
internal fun AxerHairline(modifier: Modifier = Modifier, color: Color = AxerDesign.colors.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
internal fun AxerVerticalHairline(modifier: Modifier = Modifier, color: Color = AxerDesign.colors.line) {
    Box(modifier.fillMaxHeight().width(1.dp).background(color))
}

/**
 * Panel header: optional leading control, title with an inline detail (a count,
 * a state), and trailing actions. 52dp tall, sits on [AxerPalette.surface].
 */
@Composable
internal fun AxerToolbar(
    title: String,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
    detail: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = AxerSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            Text(
                text = title,
                style = AxerDesign.type.title,
                color = AxerDesign.colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            detail()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** Compact icon action with a tooltip (hover on desktop, long press on touch). */
@Composable
internal fun AxerIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AxerDesign.colors.inkMuted,
    enabled: Boolean = true,
) {
    AxerIconButton(label = label, onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** [AxerIconButton] with custom content (a logo, a painter, a status glyph). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AxerIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        Box(
            modifier = modifier
                .size(36.dp)
                .alpha(if (enabled) 1f else 0.35f)
                .clip(RoundedCornerShape(AxerRadius.m))
                .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** Text action without a container, for secondary actions next to content. */
@Composable
internal fun AxerTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AxerDesign.colors.accent,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AxerRadius.s))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AxerSpace.s, vertical = AxerSpace.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = AxerDesign.type.label, color = color, maxLines = 1)
    }
}

/** Single-line filter input. The border turns accent while focused. */
@Composable
internal fun AxerSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        if (isFocused) colors.accent else colors.surfaceRaised,
        label = "searchBorder",
    )
    val shape = RoundedCornerShape(AxerRadius.m)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = type.body.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.accent),
        interactionSource = interactionSource,
        modifier = modifier.height(34.dp),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(colors.surfaceRaised)
                    .border(1.dp, borderColor, shape)
                    .padding(start = 10.dp, end = AxerSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = colors.inkFaint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(AxerSpace.s))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = type.body,
                            color = colors.inkFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(AxerRadius.s))
                            .clickable(role = Role.Button, onClickLabel = "Clear") { onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear",
                            tint = colors.inkFaint,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        },
    )
}

/**
 * Toggleable filter value. [protocol] renders the label as a protocol literal
 * (HTTP methods) in the mono face.
 */
@Composable
internal fun AxerFilterToken(
    text: String,
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    protocol: Boolean = false,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val shape = RoundedCornerShape(AxerRadius.s)
    val background by animateColorAsState(
        colors.accentSoft.copy(alpha = if (selected) 1f else 0f),
        label = "tokenBackground",
    )
    val content by animateColorAsState(
        if (selected) colors.accent else colors.inkMuted,
        label = "tokenContent",
    )
    val border by animateColorAsState(
        if (selected) colors.accent.copy(alpha = 0.4f) else colors.line,
        label = "tokenBorder",
    )
    Box(
        modifier = modifier
            .height(26.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = if (protocol) type.protocol.copy(lineHeight = type.label.lineHeight) else type.label,
            color = content,
            maxLines = 1,
        )
    }
}

/**
 * Centered state for an empty or failed panel: what happened, and what to do.
 * [extra] holds the way out (a snippet, an action).
 */
@Composable
internal fun AxerEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    tint: Color = AxerDesign.colors.inkMuted,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(AxerSpace.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(AxerRadius.l))
                .background(colors.surfaceRaised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(AxerSpace.l))
        Text(
            text = title,
            style = type.heading,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = type.body,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 340.dp),
        )
        extra()
    }
}

/** Selectable code lines on a raised block. */
@Composable
internal fun AxerCodeBlock(
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val shape = RoundedCornerShape(AxerRadius.m)
    SelectionContainer {
        Column(
            modifier = modifier
                .clip(shape)
                .background(colors.surfaceRaised)
                .border(1.dp, colors.line, shape)
                .padding(horizontal = AxerSpace.m, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(AxerSpace.xxs),
        ) {
            lines.forEach { line ->
                Text(
                    text = line,
                    style = AxerDesign.type.code,
                    color = if (line.trimStart().startsWith("//")) colors.inkFaint else colors.ink,
                )
            }
        }
    }
}
