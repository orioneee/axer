package io.github.orioneee.internal.presentation.screens.requests.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.modules
import io.github.orioneee.axer.generated.resources.modules_all
import io.github.orioneee.axer.generated.resources.modules_app_only
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import org.jetbrains.compose.resources.stringResource

internal data class RequestModule(
    val name: String,
    val isApp: Boolean,
    val requests: Int,
    val isShown: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModulesSheet(
    modules: List<RequestModule>,
    onToggle: (RequestModule) -> Unit,
    onShowAll: () -> Unit,
    onShowApp: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = AxerSpace.l, end = AxerSpace.s, bottom = AxerSpace.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.modules),
                style = type.bodyStrong,
                modifier = Modifier.weight(1f),
            )
            AxerTextButton(text = stringResource(Res.string.modules_app_only), onClick = onShowApp)
            AxerTextButton(text = stringResource(Res.string.modules_all), onClick = onShowAll)
        }
        AxerHairline()
        LazyColumn(Modifier.fillMaxWidth()) {
            items(modules, key = { it.name }) { module ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(module.isShown, role = Role.Checkbox) { onToggle(module) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
                    horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = module.isShown,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = colors.accent, uncheckedColor = colors.inkFaint),
                    )
                    Text(
                        text = module.name,
                        style = if (module.isApp) type.bodyStrong else type.body,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = module.requests.toString(), style = type.numeric, color = colors.inkMuted)
                }
            }
        }
        Spacer(Modifier.padding(bottom = AxerSpace.s))
    }
}
