package io.github.orioneee.internal.presentation.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

internal enum class AxerButtonKind { Primary, Secondary, Danger }

/**
 * 32dp action button. One [AxerButtonKind.Primary] per surface at most: the
 * action the screen exists for (run a query, save a cell).
 */
@Composable
internal fun AxerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: AxerButtonKind = AxerButtonKind.Secondary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = AxerDesign.colors
    val shape = RoundedCornerShape(AxerRadius.m)
    val background = when (kind) {
        AxerButtonKind.Primary -> colors.accent
        AxerButtonKind.Secondary -> colors.surface
        AxerButtonKind.Danger -> colors.danger
    }
    val content = when (kind) {
        AxerButtonKind.Primary -> colors.onAccent
        AxerButtonKind.Secondary -> colors.ink
        AxerButtonKind.Danger -> colors.surface
    }
    val border = if (kind == AxerButtonKind.Secondary) colors.lineStrong else Color.Transparent
    Row(
        modifier = modifier
            .height(32.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AxerSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        }
        Text(text = text, style = AxerDesign.type.label, color = content, maxLines = 1)
    }
}

@Composable
internal fun AxerBackButton(onClick: () -> Unit, label: String = "Back") {
    AxerIconButton(
        icon = Icons.AutoMirrored.Outlined.ArrowBack,
        label = label,
        onClick = onClick,
        tint = AxerDesign.colors.ink,
    )
}

/**
 * Mutually exclusive views of the same thing (Request / Response, theme).
 * Segments share the width of the longest label.
 */
@Composable
internal fun AxerSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val inner = RoundedCornerShape(AxerRadius.s)
    Row(
        modifier = modifier
            .width(IntrinsicSize.Max)
            .height(30.dp)
            .clip(RoundedCornerShape(AxerRadius.m))
            .background(colors.surfaceRaised)
            .padding(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            // Fade to the same color at alpha 0, not Color.Transparent (transparent black):
            // interpolating towards black flashes gray mid-animation.
            val background by animateColorAsState(
                colors.surface.copy(alpha = if (selected) 1f else 0f),
                label = "segmentBackground",
            )
            val border by animateColorAsState(
                colors.line.copy(alpha = if (selected) 1f else 0f),
                label = "segmentBorder",
            )
            val content by animateColorAsState(
                if (selected) colors.ink else colors.inkMuted,
                label = "segmentContent",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(inner)
                    .background(background)
                    .border(1.dp, border, inner)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = AxerSpace.m),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = option, style = AxerDesign.type.label, color = content, maxLines = 1)
            }
        }
    }
}

/** Short state label in its own color: "Fatal", "PK", a log level. */
@Composable
internal fun AxerBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = AxerDesign.type.caption,
) {
    val colors = AxerDesign.colors
    Box(
        modifier = modifier
            .height(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = if (colors.isDark) 0.18f else 0.10f))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = style, color = color, maxLines = 1)
    }
}

/** Heading of a block inside a panel, with an optional count and trailing actions. */
@Composable
internal fun AxerSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = AxerDesign.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .padding(start = AxerSpace.l, end = AxerSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Text(text = title, style = AxerDesign.type.label, color = colors.inkMuted, maxLines = 1)
        if (detail != null) {
            Text(text = detail, style = AxerDesign.type.numeric, color = colors.inkFaint, maxLines = 1)
        }
        Box(Modifier.weight(1f))
        trailing()
    }
}

@Composable
internal fun AxerSpinner(modifier: Modifier = Modifier, size: Int = 20) {
    CircularProgressIndicator(
        modifier = modifier.size(size.dp),
        color = AxerDesign.colors.inkFaint,
        strokeWidth = if (size > 14) 2.dp else 1.5.dp,
    )
}

@Composable
internal fun AxerLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AxerSpinner()
    }
}

/** Multi-line monospace editor (SQL, cell values). The border turns accent while focused. */
@Composable
internal fun AxerCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    singleLine: Boolean = false,
) {
    val colors = AxerDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        textStyle = AxerDesign.type.code.copy(color = if (enabled) colors.ink else colors.inkMuted),
        cursorBrush = SolidColor(colors.accent),
        interactionSource = interactionSource,
        modifier = modifier,
        decorationBox = { innerTextField ->
            CodeFieldDecoration(value.isEmpty(), placeholder, interactionSource, innerTextField)
        },
    )
}

/** [AxerCodeField] with caret control, highlighting and keyboard options, for editors. */
@Composable
internal fun AxerCodeField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = AxerDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = AxerDesign.type.code.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.accent),
        interactionSource = interactionSource,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        modifier = modifier,
        decorationBox = { innerTextField ->
            CodeFieldDecoration(value.text.isEmpty(), placeholder, interactionSource, innerTextField)
        },
    )
}

@Composable
private fun CodeFieldDecoration(
    isEmpty: Boolean,
    placeholder: String,
    interactionSource: MutableInteractionSource,
    innerTextField: @Composable () -> Unit,
) {
    val colors = AxerDesign.colors
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        if (isFocused) colors.accent else colors.line,
        label = "codeFieldBorder",
    )
    val shape = RoundedCornerShape(AxerRadius.m)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceRaised)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = AxerSpace.m, vertical = 10.dp),
    ) {
        if (isEmpty && placeholder.isNotEmpty()) {
            Text(text = placeholder, style = AxerDesign.type.code, color = colors.inkFaint)
        }
        innerTextField()
    }
}

/** Empty detail pane on wide layouts: says what appears here. */
@Composable
internal fun AxerPanePlaceholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AxerDesign.colors.canvas)
            .padding(AxerSpace.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = AxerDesign.type.body,
            color = AxerDesign.colors.inkFaint,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
