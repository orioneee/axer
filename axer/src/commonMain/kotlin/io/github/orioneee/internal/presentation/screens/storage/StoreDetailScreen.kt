package io.github.orioneee.internal.presentation.screens.storage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.requests_no_matches_body
import io.github.orioneee.axer.generated.resources.storage_add_key
import io.github.orioneee.axer.generated.resources.storage_all_changes
import io.github.orioneee.axer.generated.resources.storage_clear_history
import io.github.orioneee.axer.generated.resources.storage_hide
import io.github.orioneee.axer.generated.resources.storage_history
import io.github.orioneee.axer.generated.resources.storage_keys
import io.github.orioneee.axer.generated.resources.storage_locked
import io.github.orioneee.axer.generated.resources.storage_no_history
import io.github.orioneee.axer.generated.resources.storage_no_history_hint
import io.github.orioneee.axer.generated.resources.storage_no_keys
import io.github.orioneee.axer.generated.resources.storage_no_keys_hint
import io.github.orioneee.axer.generated.resources.storage_search_keys
import io.github.orioneee.axer.generated.resources.storage_show
import io.github.orioneee.axer.generated.resources.tables_no_matches_title
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StoreDetailScreen(storeId: String, onBack: (() -> Unit)?) {
    val provider = LocalAxerDataProvider.current
    val scope = rememberCoroutineScope()
    val stores by remember(provider) { provider.getStorages() }.collectAsStateWithLifecycle(DataState.Loading())
    val store = (stores as? DataState.Success)?.data?.firstOrNull { it.id == storeId }
    val entriesState by remember(provider, storeId) { provider.getStorageEntries(storeId) }
        .collectAsStateWithLifecycle(DataState.Loading())
    val historyState by remember(provider, storeId) { provider.getStorageHistory(storeId) }
        .collectAsStateWithLifecycle(DataState.Loading())
    val changes = (historyState as? DataState.Success<List<StorageChange>>)?.data.orEmpty()

    var tab by rememberSaveable(storeId) { mutableStateOf(0) }
    var query by rememberSaveable(storeId) { mutableStateOf("") }
    var showSecrets by rememberSaveable(storeId) { mutableStateOf(false) }
    var opened by remember(storeId) { mutableStateOf<StorageEntry?>(null) }
    var editing by remember(storeId) { mutableStateOf<EditTarget?>(null) }
    // Values read with "Reveal": locked entries stay locked in the list.
    var revealed by remember(storeId) { mutableStateOf<Map<String, StorageEntry>>(emptyMap()) }

    val hasHistory = store?.hasHistory != false
    val isHistory = hasHistory && tab == 1
    val isSecure = store?.isSecure == true
    val entries = (entriesState as? DataState.Success<List<StorageEntry>>)?.data
    val canAdd = store != null && store.isEditable && store.kind.editableTypes().size > 1

    fun save(edit: StorageEdit) {
        scope.launch {
            provider.setStorageValue(edit)
                .onSuccess { revealed = revealed - edit.key } // it holds the old value
                .onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) }
        }
    }

    ScreenLayout(
        isLoading = if (isHistory) historyState is DataState.Loading else entriesState is DataState.Loading,
        isEmpty = if (isHistory) changes.isEmpty() else entries?.isEmpty() == true,
        errorMessage = (entriesState as? DataState.Error)?.message,
        topAppBarTitle = store?.name.orEmpty(),
        navigationIcon = { onBack?.let { AxerBackButton(it) } },
        titleDetail = {
            store?.let { AxerBadge(it.group, AxerDesign.colors.inkMuted) }
        },
        actions = {
            if (isSecure && !isHistory) {
                AxerIconButton(
                    icon = if (showSecrets) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    label = stringResource(if (showSecrets) Res.string.storage_hide else Res.string.storage_show),
                    onClick = { showSecrets = !showSecrets },
                )
            }
            if (canAdd && !isHistory) {
                AxerIconButton(
                    icon = Icons.Outlined.Add,
                    label = stringResource(Res.string.storage_add_key),
                    onClick = { editing = EditTarget(null, store.kind) },
                )
            }
            if (isHistory && changes.isNotEmpty()) {
                AxerIconButton(
                    icon = Icons.Outlined.DeleteSweep,
                    label = stringResource(Res.string.storage_clear_history),
                    onClick = { scope.launch { provider.clearStorageHistory() } },
                )
            }
        },
        subheader = {
            store?.note?.let { NoteBanner(it) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.m)
                    .padding(bottom = AxerSpace.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
            ) {
                if (hasHistory) {
                    AxerSegmented(
                        options = listOf(
                            stringResource(Res.string.storage_keys) + (entries?.let { " ${it.size}" } ?: ""),
                            stringResource(Res.string.storage_history) + if (changes.isNotEmpty()) " ${changes.size}" else "",
                        ),
                        selectedIndex = tab,
                        onSelect = { tab = it },
                    )
                }
                AxerSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.storage_search_keys),
                    modifier = Modifier.weight(1f),
                )
            }
        },
        emptyContent = {
            if (isHistory) {
                AxerEmptyState(
                    icon = Icons.Outlined.History,
                    title = stringResource(Res.string.storage_no_history),
                    message = stringResource(Res.string.storage_no_history_hint),
                )
            } else {
                AxerEmptyState(
                    icon = Icons.Outlined.Inventory2,
                    title = stringResource(Res.string.storage_no_keys),
                    message = stringResource(Res.string.storage_no_keys_hint),
                )
            }
        },
    ) {
        if (isHistory) {
            HistoryList(changes.filter { it.matches(query) }, showStore = false)
        } else {
            val visible = entries.orEmpty().filter { it.matches(query, searchValues = !isSecure || showSecrets) }
            if (visible.isEmpty()) {
                NoMatches()
                return@ScreenLayout
            }
            val listState = rememberLazyListState()
            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(visible, key = { it.key }) { entry ->
                        EntryRow(
                            entry = revealed[entry.key] ?: entry,
                            masked = isSecure && !showSecrets,
                            canToggle = store?.isEditable == true,
                            onToggle = { value -> save(StorageEdit(storeId, entry.key, StorageValueType.BOOLEAN, value.toString())) },
                            onClick = { opened = entry },
                        )
                    }
                }
                PlatformVerticalScrollBar(listState)
            }
        }
    }

    opened?.let { entry ->
        // Follow the live value while the sheet is open.
        val live = entries?.firstOrNull { it.key == entry.key } ?: entry
        EntryDialog(
            entry = revealed[live.key] ?: live,
            store = store,
            onDismiss = { opened = null },
            onEdit = {
                opened = null
                editing = EditTarget(revealed[live.key] ?: live, store?.kind ?: return@EntryDialog)
            },
            onDelete = {
                opened = null
                scope.launch {
                    provider.deleteStorageKey(storeId, live.key)
                        .onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) }
                }
            },
            onReveal = {
                scope.launch {
                    provider.revealStorageValue(storeId, live.key)
                        .onSuccess { revealed = revealed + (live.key to it) }
                        .onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) }
                }
            },
        )
    }
    editing?.let { target ->
        EditDialog(
            target = target,
            onDismiss = { editing = null },
            onSave = { key, type, value ->
                editing = null
                save(StorageEdit(storeId, key, type, value))
            },
        )
    }
}

/** Changes of every store, newest first. */
@Composable
internal fun AllChangesScreen(onBack: (() -> Unit)?) {
    val provider = LocalAxerDataProvider.current
    val scope = rememberCoroutineScope()
    val state by remember(provider) { provider.getStorageHistory(null) }.collectAsStateWithLifecycle(DataState.Loading())
    var query by rememberSaveable { mutableStateOf("") }
    ScreenLayout(
        state = state,
        isEmpty = { it.isEmpty() },
        topAppBarTitle = stringResource(Res.string.storage_all_changes),
        navigationIcon = { onBack?.let { AxerBackButton(it) } },
        titleDetail = {
            (state as? DataState.Success)?.data?.size?.let {
                Text(it.toString(), style = AxerDesign.type.numeric, color = AxerDesign.colors.inkFaint)
            }
        },
        actions = {
            if ((state as? DataState.Success)?.data?.isNotEmpty() == true) {
                AxerIconButton(
                    icon = Icons.Outlined.DeleteSweep,
                    label = stringResource(Res.string.storage_clear_history),
                    onClick = { scope.launch { provider.clearStorageHistory() } },
                )
            }
        },
        subheader = {
            AxerSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(Res.string.storage_search_keys),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.m)
                    .padding(bottom = AxerSpace.s),
            )
        },
        emptyContent = {
            AxerEmptyState(
                icon = Icons.Outlined.History,
                title = stringResource(Res.string.storage_no_history),
                message = stringResource(Res.string.storage_no_history_hint),
            )
        },
    ) { changes ->
        HistoryList(
            changes.filter { it.matches(query) || it.storeName.contains(query, ignoreCase = true) },
            showStore = true,
        )
    }
}

@Composable
private fun HistoryList(changes: List<StorageChange>, showStore: Boolean) {
    if (changes.isEmpty()) {
        NoMatches()
        return
    }
    val newestFirst = remember(changes) { changes.asReversed() }
    val listState = rememberLazyListState()
    val newestId = newestFirst.first().id
    var shownNewestId by remember { mutableStateOf(newestId) }
    LaunchedEffect(newestId) {
        // The list keeps its first visible item in place when changes are added above it.
        // Follow the new ones only if that item was the newest one, fully shown: the list was
        // at the top, not scrolled down by the reader.
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
        val wasAtTop = first == null ||
                (first.key == shownNewestId && listState.firstVisibleItemScrollOffset == 0)
        shownNewestId = newestId
        if (wasAtTop) listState.scrollToItem(0)
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(newestFirst, key = { it.id }) {
                Column(Modifier.animateItem()) { ChangeRow(it, showStore) }
            }
        }
        PlatformVerticalScrollBar(listState)
    }
}

@Composable
private fun NoMatches() {
    AxerEmptyState(
        icon = Icons.Outlined.FilterAltOff,
        title = stringResource(Res.string.tables_no_matches_title),
        message = stringResource(Res.string.requests_no_matches_body),
    )
}

@Composable
private fun NoteBanner(text: String) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.m)
            .padding(bottom = AxerSpace.s)
            .background(colors.warning.copy(alpha = if (colors.isDark) 0.14f else 0.08f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .padding(horizontal = AxerSpace.m, vertical = AxerSpace.s),
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
        Text(text, style = AxerDesign.type.meta, color = colors.ink)
    }
}

@Composable
private fun EntryRow(
    entry: StorageEntry,
    masked: Boolean,
    canToggle: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)) {
                Text(
                    text = entry.title ?: entry.key,
                    style = type.bodyStrong,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                AxerBadge(entry.type.label, colors.typeColor(entry.type))
            }
            when {
                entry.isLocked -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.warning, modifier = Modifier.size(13.dp))
                    Text(stringResource(Res.string.storage_locked), style = type.meta, color = colors.warning)
                }
                entry.type == StorageValueType.BOOLEAN && canToggle -> Unit
                else -> Text(
                    text = when {
                        entry.value == null -> "null"
                        masked && entry.type != StorageValueType.KEY -> MASK
                        else -> entry.value
                    },
                    style = type.code,
                    color = if (entry.value == null) colors.inkFaint else colors.inkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (entry.type == StorageValueType.BOOLEAN && canToggle) {
            Switch(
                checked = entry.value == "true",
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.accent,
                    checkedThumbColor = colors.onAccent,
                    uncheckedTrackColor = colors.surfaceRaised,
                    uncheckedThumbColor = colors.inkFaint,
                    uncheckedBorderColor = colors.lineStrong,
                ),
            )
        }
    }
    AxerHairline(Modifier.padding(start = AxerSpace.l))
}

private fun StorageEntry.matches(query: String, searchValues: Boolean = true): Boolean =
    query.isBlank() || (title ?: key).contains(query, ignoreCase = true) ||
            (searchValues && value?.contains(query, ignoreCase = true) == true)

private fun StorageChange.matches(query: String): Boolean =
    query.isBlank() || key.contains(query, ignoreCase = true) ||
            oldValue?.contains(query, ignoreCase = true) == true || newValue?.contains(query, ignoreCase = true) == true
