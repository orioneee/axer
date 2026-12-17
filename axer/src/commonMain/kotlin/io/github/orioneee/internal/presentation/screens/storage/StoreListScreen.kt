package io.github.orioneee.internal.presentation.screens.storage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.orioneee.axer.generated.resources.storage
import io.github.orioneee.axer.generated.resources.storage_all_changes
import io.github.orioneee.axer.generated.resources.storage_all_changes_detail
import io.github.orioneee.axer.generated.resources.storage_delete_only
import io.github.orioneee.axer.generated.resources.storage_empty_body
import io.github.orioneee.axer.generated.resources.storage_empty_title
import io.github.orioneee.axer.generated.resources.storage_read_only
import io.github.orioneee.axer.generated.resources.storage_search
import io.github.orioneee.axer.generated.resources.storage_secure
import io.github.orioneee.axer.generated.resources.tables_no_matches_title
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.presentation.components.AxerLogoDialog
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.ServerRunStatus
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.design.AxerSpace
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StoreListScreen(
    selectedId: String?,
    onOpen: (String) -> Unit,
) {
    val provider = LocalAxerDataProvider.current
    val state by remember(provider) { provider.getStorages() }
        .collectAsStateWithLifecycle(DataState.Loading())
    val history by remember(provider) { provider.getStorageHistory(null) }
        .collectAsStateWithLifecycle(DataState.Loading())
    val changes = (history as? DataState.Success<List<StorageChange>>)?.data.orEmpty()
    var filter by rememberSaveable { mutableStateOf("") }

    ScreenLayout(
        state = state,
        isEmpty = { it.isEmpty() },
        topAppBarTitle = stringResource(Res.string.storage),
        navigationIcon = { AxerLogoDialog() },
        actions = { ServerRunStatus(provider) },
        titleDetail = {
            (state as? DataState.Success)?.data?.let {
                Text(it.size.toString(), style = AxerDesign.type.numeric, color = AxerDesign.colors.inkFaint)
            }
        },
        subheader = {
            if ((state as? DataState.Success)?.data?.isNotEmpty() == true) {
                AxerSearchField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = stringResource(Res.string.storage_search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AxerSpace.m)
                        .padding(bottom = AxerSpace.s),
                )
            }
        },
        emptyContent = {
            AxerEmptyState(
                icon = Icons.Outlined.Inventory2,
                title = stringResource(Res.string.storage_empty_title),
                message = stringResource(Res.string.storage_empty_body),
            )
        },
    ) { stores ->
        val visible = remember(stores, filter) {
            if (filter.isBlank()) stores else stores.filter {
                it.name.contains(filter, ignoreCase = true) || it.group.contains(filter, ignoreCase = true)
            }
        }
        if (visible.isEmpty()) {
            AxerEmptyState(
                icon = Icons.Outlined.FilterAltOff,
                title = stringResource(Res.string.tables_no_matches_title),
                message = stringResource(Res.string.requests_no_matches_body),
            )
            return@ScreenLayout
        }
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = "all-changes") {
                    AllChangesRow(
                        count = changes.size,
                        selected = selectedId == ALL_CHANGES_ID,
                        onClick = { onOpen(ALL_CHANGES_ID) },
                    )
                }
                visible.groupBy { it.group }.forEach { (group, inGroup) ->
                    item(key = "group:$group") {
                        GroupHeader(title = group, count = inGroup.size, icon = inGroup.first().kind.icon())
                    }
                    items(inGroup, key = { "store:${it.id}" }) { store ->
                        StoreRow(store = store, selected = store.id == selectedId, onClick = { onOpen(store.id) })
                    }
                }
            }
            PlatformVerticalScrollBar(listState)
        }
    }
}

@Composable
private fun AllChangesRow(count: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) colors.accentSoft else colors.surface)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        Icon(Icons.Outlined.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.storage_all_changes), style = AxerDesign.type.bodyStrong, color = colors.ink)
            Text(stringResource(Res.string.storage_all_changes_detail), style = AxerDesign.type.meta, color = colors.inkFaint)
        }
        Text(count.toString(), style = AxerDesign.type.numeric, color = if (count > 0) colors.accent else colors.inkFaint)
    }
    AxerHairline()
}

@Composable
private fun GroupHeader(title: String, count: Int, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val colors = AxerDesign.colors
    Spacer(Modifier.height(AxerSpace.s))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceRaised)
            .height(36.dp)
            .padding(horizontal = AxerSpace.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Icon(icon, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(16.dp))
        Text(title, style = AxerDesign.type.label, color = colors.inkMuted, modifier = Modifier.weight(1f))
        Text(count.toString(), style = AxerDesign.type.numeric, color = colors.inkFaint)
    }
    AxerHairline()
}

@Composable
private fun StoreRow(store: KeyValueStoreInfo, selected: Boolean, onClick: () -> Unit) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) colors.accentSoft else colors.surface)
            .clickable(onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(start = AxerSpace.l + 24.dp, end = AxerSpace.l, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = store.name,
                style = AxerDesign.type.body,
                color = if (selected) colors.accent else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            store.note?.let {
                Text(it, style = AxerDesign.type.meta, color = colors.warning, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            store.isSecure -> AxerBadge(stringResource(Res.string.storage_secure), colors.warning)
            !store.isEditable && store.isDeletable -> AxerBadge(stringResource(Res.string.storage_delete_only), colors.inkMuted)
            !store.isEditable -> AxerBadge(stringResource(Res.string.storage_read_only), colors.inkMuted)
        }
        store.entryCount?.let {
            Text(it.toString(), style = AxerDesign.type.numeric, color = colors.inkMuted)
        }
    }
    AxerHairline(Modifier.padding(start = AxerSpace.l + 24.dp))
}
