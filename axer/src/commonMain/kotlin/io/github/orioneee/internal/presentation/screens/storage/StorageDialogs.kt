package io.github.orioneee.internal.presentation.screens.storage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.cancel
import io.github.orioneee.axer.generated.resources.close
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.axer.generated.resources.save
import io.github.orioneee.axer.generated.resources.storage_delete
import io.github.orioneee.axer.generated.resources.storage_delete_body
import io.github.orioneee.axer.generated.resources.storage_delete_title
import io.github.orioneee.axer.generated.resources.storage_details
import io.github.orioneee.axer.generated.resources.storage_edit
import io.github.orioneee.axer.generated.resources.storage_edit_title
import io.github.orioneee.axer.generated.resources.storage_key
import io.github.orioneee.axer.generated.resources.storage_locked
import io.github.orioneee.axer.generated.resources.storage_new_title
import io.github.orioneee.axer.generated.resources.storage_reveal
import io.github.orioneee.axer.generated.resources.storage_set_hint
import io.github.orioneee.axer.generated.resources.storage_type
import io.github.orioneee.axer.generated.resources.storage_value
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.presentation.components.MultiplatformAlertDialog
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerFilterToken
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import org.jetbrains.compose.resources.stringResource
import io.github.orioneee.internal.utils.copyText

/** What the editor opens on: an existing entry, or a new key when [entry] is null. */
internal data class EditTarget(val entry: StorageEntry?, val kind: StorageKind)

/** An entry in full: value, details, and what can be done with it. */
@Composable
internal fun EntryDialog(
    entry: StorageEntry,
    store: KeyValueStoreInfo?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReveal: () -> Unit,
) {
    val colors = AxerDesign.colors
    var confirmDelete by remember(entry.key) { mutableStateOf(false) }
    val canEdit = store?.isEditable == true && !entry.isLocked && entry.type.isEditable &&
            store.kind.editableTypes().isNotEmpty()
    val canDelete = store?.isDeletable == true

    MultiplatformAlertDialog(
        isShowDialog = true,
        onDismiss = onDismiss,
        title = {
            Text(
                text = if (confirmDelete) stringResource(Res.string.storage_delete_title, entry.title ?: entry.key) else entry.title ?: entry.key,
                style = AxerDesign.type.heading,
                color = colors.ink,
            )
        },
        content = {
            if (confirmDelete) {
                Text(stringResource(Res.string.storage_delete_body), style = AxerDesign.type.body, color = colors.inkMuted)
                return@MultiplatformAlertDialog
            }
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AxerSpace.m),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                    AxerBadge(entry.type.label, colors.typeColor(entry.type))
                    if (entry.title != null) {
                        Text(entry.key, style = AxerDesign.type.meta, color = colors.inkFaint, maxLines = 1)
                    }
                }
                if (entry.isLocked) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
                        Text(stringResource(Res.string.storage_locked), style = AxerDesign.type.body, color = colors.ink, modifier = Modifier.weight(1f))
                        TextButton(onClick = onReveal) { Text(stringResource(Res.string.storage_reveal), color = colors.accent) }
                    }
                } else {
                    ValueBlock(entry.value ?: "null")
                }
                if (entry.details.isNotEmpty()) {
                    Text(stringResource(Res.string.storage_details), style = AxerDesign.type.label, color = colors.inkMuted)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        entry.details.forEach { detail ->
                            Row(horizontalArrangement = Arrangement.spacedBy(AxerSpace.m)) {
                                Text(detail.name, style = AxerDesign.type.meta, color = colors.inkFaint, modifier = Modifier.width(120.dp))
                                SelectionContainer(Modifier.weight(1f)) {
                                    Text(detail.value, style = AxerDesign.type.meta, color = colors.ink)
                                }
                            }
                        }
                    }
                }
            }
        },
        cancelButton = {
            Row {
                if (confirmDelete) {
                    TextButton(onClick = { confirmDelete = false }) {
                        Text(stringResource(Res.string.cancel), color = colors.inkMuted)
                    }
                } else {
                    if (canDelete) {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text(stringResource(Res.string.storage_delete), color = colors.danger)
                        }
                    }
                    entry.value?.let { value ->
                        TextButton(onClick = { copyText(value) }) {
                            Text(stringResource(Res.string.copy), color = colors.inkMuted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                confirmDelete -> TextButton(onClick = onDelete) {
                    Text(stringResource(Res.string.storage_delete), color = colors.danger)
                }
                canEdit -> TextButton(onClick = onEdit) {
                    Text(stringResource(Res.string.storage_edit), color = colors.accent)
                }
                else -> TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.close), color = colors.accent)
                }
            }
        },
    )
}

@Composable
private fun ValueBlock(value: String) {
    val colors = AxerDesign.colors
    val shape = RoundedCornerShape(AxerRadius.m)
    SelectionContainer {
        Text(
            text = value,
            style = AxerDesign.type.code,
            color = colors.ink,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceRaised, shape)
                .border(1.dp, colors.line, shape)
                .padding(horizontal = AxerSpace.m, vertical = 10.dp),
        )
    }
}

@Composable
internal fun EditDialog(
    target: EditTarget,
    onDismiss: () -> Unit,
    onSave: (key: String, type: StorageValueType, value: String) -> Unit,
) {
    val colors = AxerDesign.colors
    val types = target.kind.editableTypes()
    val existing = target.entry
    var key by remember { mutableStateOf(existing?.key.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type?.takeIf { it in types } ?: types.first()) }
    var value by remember { mutableStateOf(existing?.value?.let { if (existing.type == StorageValueType.STRING_SET) setAsLines(it) else it }.orEmpty()) }
    val error = remember(type, value) {
        runCatching { parseStorageValue(type, value) }.exceptionOrNull()?.message
    }
    val canSave = (existing != null || key.isNotBlank()) && error == null

    MultiplatformAlertDialog(
        isShowDialog = true,
        onDismiss = onDismiss,
        title = {
            Text(
                text = if (existing == null) stringResource(Res.string.storage_new_title)
                else stringResource(Res.string.storage_edit_title, existing.title ?: existing.key),
                style = AxerDesign.type.heading,
                color = colors.ink,
            )
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(AxerSpace.m)) {
                if (existing == null) {
                    Label(stringResource(Res.string.storage_key))
                    AxerCodeField(value = key, onValueChange = { key = it }, singleLine = true, placeholder = "key")
                }
                if (types.size > 1) {
                    Label(stringResource(Res.string.storage_type))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { option ->
                            AxerFilterToken(
                                text = option.label,
                                selected = option == type,
                                onToggle = {
                                    if (option == StorageValueType.BOOLEAN && value.lowercase() !in setOf("true", "false")) value = "false"
                                    type = option
                                },
                            )
                        }
                    }
                }
                Label(stringResource(Res.string.storage_value))
                if (type == StorageValueType.BOOLEAN) {
                    AxerSegmented(
                        options = listOf("false", "true"),
                        selectedIndex = if (value.trim().lowercase() == "true") 1 else 0,
                        onSelect = { value = if (it == 1) "true" else "false" },
                    )
                } else {
                    AxerCodeField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = type != StorageValueType.STRING && type != StorageValueType.STRING_SET,
                        placeholder = if (type == StorageValueType.STRING_SET) stringResource(Res.string.storage_set_hint) else "",
                        modifier = Modifier.heightIn(max = 240.dp),
                    )
                }
                if (error != null && value.isNotEmpty()) {
                    Text(error, style = AxerDesign.type.meta, color = colors.danger)
                }
            }
        },
        cancelButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel), color = colors.inkMuted) }
        },
        confirmButton = {
            TextButton(onClick = { onSave(existing?.key ?: key.trim(), type, value) }, enabled = canSave) {
                Text(stringResource(Res.string.save), color = if (canSave) colors.accent else colors.inkFaint)
            }
        },
    )
}

@Composable
private fun Label(text: String) {
    Text(text, style = AxerDesign.type.label, color = AxerDesign.colors.inkMuted)
}

/** A set shown as a JSON array, edited one item per line when that keeps the items as they are. */
private fun setAsLines(json: String): String = runCatching {
    val items = kotlinx.serialization.json.Json.decodeFromString<List<String>>(json)
    items.joinToString("\n").takeIf { parseStorageValue(StorageValueType.STRING_SET, it) == items.toSet() } ?: json
}.getOrDefault(json)
