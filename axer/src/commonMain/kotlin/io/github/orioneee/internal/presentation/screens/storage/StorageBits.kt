package io.github.orioneee.internal.presentation.screens.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.storage_added
import io.github.orioneee.axer.generated.resources.storage_changed
import io.github.orioneee.axer.generated.resources.storage_removed
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.logger.formateAsTime
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerSpace
import org.jetbrains.compose.resources.stringResource

internal fun StorageKind.icon(): ImageVector = when (this) {
    StorageKind.SharedPreferences, StorageKind.UserDefaults, StorageKind.JavaPreferences -> Icons.Outlined.Tune
    StorageKind.DataStore -> Icons.Outlined.Storage
    StorageKind.Custom -> Icons.Outlined.DataObject
    StorageKind.Keychain -> Icons.Outlined.Key
    StorageKind.AndroidKeystore -> Icons.Outlined.VpnKey
}

internal fun AxerPalette.typeColor(type: StorageValueType): Color = when (type) {
    StorageValueType.STRING -> success
    StorageValueType.INT, StorageValueType.LONG, StorageValueType.FLOAT, StorageValueType.DOUBLE -> redirect
    StorageValueType.BOOLEAN -> accent
    StorageValueType.STRING_SET, StorageValueType.STRUCTURED -> warning
    StorageValueType.NULL -> inkFaint
    else -> inkMuted
}

/** Types a store can hold, for the editor. */
internal fun StorageKind.editableTypes(): List<StorageValueType> = when (this) {
    // SharedPreferences has no doubles; the Keychain holds bytes, edited as text.
    StorageKind.SharedPreferences -> StorageValueType.entries.filter { it.isEditable && it != StorageValueType.DOUBLE }
    StorageKind.Keychain -> listOf(StorageValueType.STRING)
    StorageKind.AndroidKeystore -> emptyList()
    else -> StorageValueType.entries.filter { it.isEditable }
}

internal const val MASK = "••••••••"

/** One change, as a small diff: key and what happened, then − old and + new. */
@Composable
internal fun ChangeRow(change: StorageChange, showStore: Boolean) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.l, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        Text(
            text = change.time.formateAsTime(),
            style = type.numeric,
            color = colors.inkFaint,
            modifier = Modifier.width(64.dp).padding(top = 1.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                Text(
                    text = change.key,
                    style = type.bodyStrong,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                when {
                    change.isAdded -> AxerBadge(stringResource(Res.string.storage_added), colors.success)
                    change.isRemoved -> AxerBadge(stringResource(Res.string.storage_removed), colors.danger)
                    else -> AxerBadge(stringResource(Res.string.storage_changed), colors.redirect)
                }
                if (showStore) {
                    Text(
                        text = change.storeName,
                        style = type.meta,
                        color = colors.inkFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!change.isAdded) DiffLine("−", change.oldValue, change.oldType, colors.danger)
            if (!change.isRemoved) DiffLine("+", change.newValue, change.newType, colors.success)
        }
    }
    AxerHairline(Modifier.padding(start = AxerSpace.l + 64.dp + AxerSpace.m))
}

@Composable
private fun DiffLine(sign: String, value: String?, type: StorageValueType?, color: Color) {
    val colors = AxerDesign.colors
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(sign, style = AxerDesign.type.code, color = color)
        Text(
            text = value ?: "null",
            style = AxerDesign.type.code,
            color = if (sign == "+") colors.ink else colors.inkMuted,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (type != null) Text(type.label, style = AxerDesign.type.caption, color = colors.inkFaint)
    }
}
