package io.github.orioneee.internal.presentation.screens.requests.mock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.mock_badge
import io.github.orioneee.axer.generated.resources.mock_banner_rules
import io.github.orioneee.axer.generated.resources.mock_note_delay
import io.github.orioneee.axer.generated.resources.mock_note_edited
import io.github.orioneee.axer.generated.resources.mock_note_failed
import io.github.orioneee.axer.generated.resources.mock_note_problem
import io.github.orioneee.axer.generated.resources.mock_note_redirected
import io.github.orioneee.axer.generated.resources.mock_note_replaced
import io.github.orioneee.axer.generated.resources.mock_turn_off
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockEffect
import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.screens.requests.list.formatDuration
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Over the request list while anything is mocked: a forgotten rule looks like a bug of the app. */
@Composable
internal fun MockBanner(config: MockConfig, onClick: () -> Unit, onTurnOff: (() -> Unit)?) {
    if (!config.isActive) return
    val rules = config.enabledRules.size
    val parts = listOfNotNull(
        if (rules > 0) pluralStringResource(Res.plurals.mock_banner_rules, rules, rules) else null,
        config.settings.delay?.let { "+$it" },
    )
    Strip(onClick) {
        Text(parts.joinToString(" · "), style = AxerDesign.type.label, color = AxerDesign.colors.ink, modifier = Modifier.weight(1f).padding(vertical = AxerSpace.xs))
        onTurnOff?.let { AxerTextButton(stringResource(Res.string.mock_turn_off), onClick = it) }
    }
}

/** In the details of a request: what Axer did to it. */
@Composable
internal fun MockNote(mark: MockMark, onClick: (() -> Unit)?) {
    val colors = AxerDesign.colors
    val effect = when (mark.effect) {
        MockEffect.DELAYED -> stringResource(Res.string.mock_note_delay)
        MockEffect.EDITED -> stringResource(Res.string.mock_note_edited)
        MockEffect.REPLACED -> stringResource(Res.string.mock_note_replaced)
        MockEffect.FAILED -> stringResource(Res.string.mock_note_failed)
        MockEffect.REDIRECTED -> stringResource(Res.string.mock_note_redirected)
    }
    val problem = mark.problem
    Strip(onClick) {
        Column(Modifier.weight(1f).padding(vertical = AxerSpace.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = listOfNotNull(
                    if (problem == null) effect else stringResource(Res.string.mock_note_problem),
                    if (mark.delayMs > 0) "+${formatDuration(mark.delayMs)}" else null,
                ).joinToString(" · "),
                style = AxerDesign.type.label,
                color = if (problem == null) colors.ink else colors.danger,
            )
            if (problem == null) mark.target?.let { Text("→ $it", style = AxerDesign.type.code, color = colors.inkMuted) }
            (problem ?: mark.rule)?.let {
                Text(it, style = AxerDesign.type.meta, color = colors.inkMuted)
            }
        }
    }
}

@Composable
private fun Strip(onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.m)
            .padding(bottom = AxerSpace.s)
            .clip(RoundedCornerShape(AxerRadius.m))
            .background(colors.warning.copy(alpha = if (colors.isDark) 0.18f else 0.10f))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = AxerSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Icon(Icons.AutoMirrored.Outlined.AltRoute, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
        content()
    }
}

/** In the request list: "mock", or the added time when only that changed. */
@Composable
internal fun MockBadge(mark: MockMark) {
    val colors = AxerDesign.colors
    when {
        mark.problem != null -> AxerBadge(stringResource(Res.string.mock_badge), colors.danger)
        mark.effect == MockEffect.DELAYED -> AxerBadge("+${formatDuration(mark.delayMs)}", colors.warning)
        else -> AxerBadge(stringResource(Res.string.mock_badge), colors.warning)
    }
}

@Composable
internal fun MockSwitch(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = AxerDesign.colors
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = colors.accent,
            checkedThumbColor = colors.onAccent,
            uncheckedTrackColor = colors.surfaceRaised,
            uncheckedThumbColor = colors.inkFaint,
            uncheckedBorderColor = colors.lineStrong,
        ),
    )
}

/** From and to in milliseconds; only the first one for a fixed delay. */
@Composable
internal fun DelayFields(min: String, max: String, enabled: Boolean, onChange: (min: String, max: String) -> Unit) {
    val colors = AxerDesign.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
        AxerCodeField(min, { onChange(it, max) }, Modifier.width(96.dp), placeholder = "min", enabled = enabled, singleLine = true)
        Text("–", style = AxerDesign.type.body, color = colors.inkFaint)
        AxerCodeField(max, { onChange(min, it) }, Modifier.width(96.dp), placeholder = min.ifBlank { "max" }, enabled = enabled, singleLine = true)
        Text("ms", style = AxerDesign.type.body, color = colors.inkMuted)
    }
}
