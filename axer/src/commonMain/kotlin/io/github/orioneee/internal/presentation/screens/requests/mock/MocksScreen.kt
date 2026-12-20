package io.github.orioneee.internal.presentation.screens.requests.mock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.mock_add
import io.github.orioneee.axer.generated.resources.mock_apply
import io.github.orioneee.axer.generated.resources.mock_body_changes
import io.github.orioneee.axer.generated.resources.mock_delay_all
import io.github.orioneee.axer.generated.resources.mock_empty_title
import io.github.orioneee.axer.generated.resources.mock_enabled
import io.github.orioneee.axer.generated.resources.mock_error_offline
import io.github.orioneee.axer.generated.resources.mock_error_timeout
import io.github.orioneee.axer.generated.resources.mock_fixed_response
import io.github.orioneee.axer.generated.resources.mock_headers
import io.github.orioneee.axer.generated.resources.mock_no_changes
import io.github.orioneee.axer.generated.resources.mock_rules
import io.github.orioneee.axer.generated.resources.mock_rules_order
import io.github.orioneee.axer.generated.resources.mock_status_becomes
import io.github.orioneee.axer.generated.resources.mocks
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockDelay
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSectionHeader
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Everything that changes the app's traffic: the switch for all of it, the common delay and the rules. */
@Composable
internal fun MocksScreen(onBack: () -> Unit, onOpenRule: (MockRule?) -> Unit) {
    val provider = LocalAxerDataProvider.current
    val scope = rememberCoroutineScope()
    val mocking by remember(provider) { provider.mocking() }.collectAsStateWithLifecycle(null)
    val config = mocking?.config
    val canEdit = mocking?.canEdit == true

    fun save(action: suspend () -> Result<Unit>) {
        scope.launch { action().onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) } }
    }

    ScreenLayout(
        isLoading = config == null,
        isEmpty = false,
        topAppBarTitle = stringResource(Res.string.mocks),
        navigationIcon = { AxerBackButton(onBack) },
        actions = {
            if (canEdit) AxerIconButton(Icons.Outlined.Add, stringResource(Res.string.mock_add), onClick = { onOpenRule(null) })
        },
        emptyContent = {},
    ) {
        if (config == null) return@ScreenLayout
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = "switch") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AxerSpace.l, vertical = AxerSpace.m),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
                    ) {
                        Text(
                            text = stringResource(Res.string.mock_enabled),
                            style = AxerDesign.type.bodyStrong,
                            color = AxerDesign.colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        MockSwitch(config.settings.isEnabled, canEdit) { on ->
                            save { provider.saveMockSettings(config.settings.copy(isEnabled = on)) }
                        }
                    }
                    AxerHairline()
                }
                item(key = "delay") {
                    CommonDelay(config.settings, canEdit) { delay ->
                        save { provider.saveMockSettings(config.settings.withDelay(delay)) }
                    }
                    AxerHairline()
                }
                item(key = "rules") {
                    AxerSectionHeader(
                        title = stringResource(Res.string.mock_rules),
                        detail = if (config.rules.size > 1) stringResource(Res.string.mock_rules_order) else null,
                    )
                }
                if (config.rules.isEmpty()) item(key = "empty") {
                    Text(
                        text = stringResource(Res.string.mock_empty_title),
                        style = AxerDesign.type.body,
                        color = AxerDesign.colors.inkFaint,
                        modifier = Modifier.padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
                    )
                }
                items(config.rules, key = { "rule:${it.id}" }) { rule ->
                    RuleRow(
                        rule = rule,
                        isOn = rule.isEnabled && config.settings.isEnabled,
                        canEdit = canEdit,
                        onClick = { onOpenRule(rule) },
                        onToggle = { on -> save { provider.saveMockRule(rule.copy(isEnabled = on)) } },
                    )
                }
            }
            PlatformVerticalScrollBar(listState)
        }
    }
}

@Composable
private fun CommonDelay(settings: MockSettings, canEdit: Boolean, onSave: (MockDelay?) -> Unit) {
    val delay = settings.delay
    // Starts over when the saved delay changes, here or in another debugger.
    var min by rememberSaveable(delay.toString()) { mutableStateOf(delay?.minMs?.toString().orEmpty()) }
    var max by rememberSaveable(delay.toString()) { mutableStateOf(delay?.takeIf { it.maxMs != it.minMs }?.maxMs?.toString().orEmpty()) }
    val typed = remember(min, max) { runCatching { parseDelay(min, max) } }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AxerSpace.l, vertical = AxerSpace.m),
        verticalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.mock_delay_all), style = AxerDesign.type.bodyStrong, color = AxerDesign.colors.ink, modifier = Modifier.weight(1f))
            // While mocking is off the saved delay does not work either, so it can be applied again.
            if (canEdit && typed.isSuccess && (typed.getOrNull() != delay || delay != null && !settings.isEnabled)) {
                AxerTextButton(stringResource(Res.string.mock_apply), onClick = { onSave(typed.getOrNull()) })
            }
        }
        DelayFields(min, max, canEdit) { newMin, newMax ->
            min = newMin
            max = newMax
        }
        (typed.exceptionOrNull() as? MockException)?.let {
            Text(it.message.orEmpty(), style = AxerDesign.type.meta, color = AxerDesign.colors.danger)
        }
    }
}

@Composable
private fun RuleRow(rule: MockRule, isOn: Boolean, canEdit: Boolean, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit, onClick = onClick)
            .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        Column(Modifier.weight(1f).alpha(if (isOn) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(rule.title, style = AxerDesign.type.bodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (rule.name.isNotBlank()) {
                Text(
                    text = listOfNotNull(rule.method, rule.url.ifBlank { "*" }).joinToString(" "),
                    style = AxerDesign.type.code, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(rule.summary(), style = AxerDesign.type.meta, color = colors.inkMuted)
        }
        MockSwitch(rule.isEnabled, canEdit, onToggle)
    }
    AxerHairline(Modifier.padding(start = AxerSpace.l))
}

@Composable
private fun MockRule.summary(): String {
    val effects = when (val action = action) {
        is MockAction.Respond -> listOf(stringResource(Res.string.mock_fixed_response, action.status))
        is MockAction.Fail -> listOf(
            stringResource(if (action.error == MockError.TIMEOUT) Res.string.mock_error_timeout else Res.string.mock_error_offline)
        )
        is MockAction.Redirect -> listOf("→ ${action.url}")
        is MockAction.Edit -> listOfNotNull(
            action.status?.let { stringResource(Res.string.mock_status_becomes, it) },
            if (action.headers.isNotEmpty()) stringResource(Res.string.mock_headers) else null,
            if (action.body.isNotEmpty()) pluralStringResource(Res.plurals.mock_body_changes, action.body.size, action.body.size) else null,
        )
    }
    return (effects + listOfNotNull(delay?.let { "+$it" })).ifEmpty { listOf(stringResource(Res.string.mock_no_changes)) }.joinToString(" · ")
}
