package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.IrdbEntryEntity
import com.example.ui.IrdbUiState
import com.example.ui.components.deviceTypeIcon
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.ChassisGlow
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.PowerCrimsonContainer
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldContainer

private const val MAX_RENDERED_ITEMS = 150

@Composable
fun DatabaseScreen(
    state: IrdbUiState,
    onAppear: () -> Unit,
    onSyncIndex: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectSource: (com.example.ir.IrdbSource?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectBrand: (String?) -> Unit,
    onDownloadEntry: (IrdbEntryEntity) -> Unit,
    onDownloadBatch: (List<IrdbEntryEntity>) -> Unit,
    onCancelBatch: () -> Unit,
    onOpenSavedRemote: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onAppear()
    }

    val pendingInFilter = state.filteredEntries.count { !it.isDownloaded }
    val visibleEntries = state.filteredEntries.take(MAX_RENDERED_ITEMS)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ChassisGlow, ChassisBlack, ChassisBlack)
                )
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("irdb_catalog_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DatabaseHeader(
                    totalCached = state.totalCachedCount,
                    downloadedCount = state.downloadedCount,
                    isSyncing = state.isSyncingIndex,
                    syncingLabel = state.syncingSourceLabel,
                    onSyncClick = onSyncIndex
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = state.selectedSource == null,
                            onClick = { onSelectSource(null) },
                            label = { Text("All Sources") },
                            colors = irdbChipColors(),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = state.selectedSource == null,
                                borderColor = HardwareBorder,
                                selectedBorderColor = AmberPrimary
                            )
                        )
                    }
                    items(com.example.ir.IrdbSource.entries) { src ->
                        val selected = state.selectedSource == src
                        val count = state.sourceCounts[src] ?: 0
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSource(if (selected) null else src) },
                            label = { Text("${src.badgeLabel} ($count)") },
                            colors = irdbChipColors(),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HardwareBorder,
                                selectedBorderColor = AmberPrimary
                            )
                        )
                    }
                }
            }

            if (state.syncError != null) {
                item {
                    SyncErrorBanner(
                        message = state.syncError,
                        onRetry = onSyncIndex
                    )
                }
            }

            val batch = state.batchProgress
            if (batch != null) {
                item {
                    BatchProgressCard(
                        current = batch.currentIndex,
                        total = batch.totalCount,
                        currentName = batch.currentName,
                        saved = batch.savedCount,
                        onCancel = onCancelBatch
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search brand or model (e.g. Samsung, LG, Daikin)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = InkSecondary
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = InkSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("irdb_search_input"),
                    colors = pulseTextFieldColors()
                )
            }

            if (state.categories.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = state.selectedCategory == null,
                                onClick = { onSelectCategory(null) },
                                label = { Text("All (${state.totalCachedCount})") },
                                colors = irdbChipColors(),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = state.selectedCategory == null,
                                    borderColor = HardwareBorder,
                                    selectedBorderColor = AmberPrimary
                                )
                            )
                        }
                        items(state.categories) { category ->
                            val selected = state.selectedCategory == category
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCategory(if (selected) null else category) },
                                label = { Text(category.replace('_', ' ')) },
                                colors = irdbChipColors(),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HardwareBorder,
                                    selectedBorderColor = AmberPrimary
                                )
                            )
                        }
                    }
                }
            }

            if (state.selectedCategory != null && state.brandsForCategory.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = state.selectedBrand == null,
                                onClick = { onSelectBrand(null) },
                                label = { Text("All Brands") },
                                colors = irdbChipColors(),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = state.selectedBrand == null,
                                    borderColor = HardwareBorder,
                                    selectedBorderColor = AmberPrimary
                                )
                            )
                        }
                        items(state.brandsForCategory.take(60)) { brand ->
                            val selected = state.selectedBrand == brand
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectBrand(if (selected) null else brand) },
                                label = { Text(brand) },
                                colors = irdbChipColors(),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HardwareBorder,
                                    selectedBorderColor = AmberPrimary
                                )
                            )
                        }
                    }
                }
            }

            if (state.filteredEntries.isNotEmpty() && batch == null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.filteredEntries.size > MAX_RENDERED_ITEMS) {
                                "Showing $MAX_RENDERED_ITEMS of ${state.filteredEntries.size} models"
                            } else {
                                "${state.filteredEntries.size} models"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        if (pendingInFilter > 0 && pendingInFilter <= 150) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDownloadBatch(state.filteredEntries) }
                                    .testTag("download_batch_button"),
                                shape = RoundedCornerShape(10.dp),
                                color = AmberMuted,
                                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadForOffline,
                                        contentDescription = null,
                                        tint = AmberGlow,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Save All ($pendingInFilter)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberGlow
                                    )
                                }
                            }
                        } else if (pendingInFilter > 150) {
                            Text(
                                text = "Filter brand to save all",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkTertiary
                            )
                        }
                    }
                }
            }

            if (state.isSyncingIndex && state.totalCachedCount == 0) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = DeckSurface,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = AmberPrimary)
                            Text(
                                text = "Pulling full Flipper-IRDB device catalog…",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = "Saving every TV, AC, Receiver, Projector, and Fan index inside your phone for instant offline search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                    }
                }
            } else if (state.totalCachedCount == 0) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = DeckSurface,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = AmberGlow,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Full Device Database",
                                style = MaterialTheme.typography.headlineSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = "Fetch thousands of real TV, AC, Audio Receiver, Soundbar, and Fan remotes directly from Flipper-IRDB into PulseIR.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                            Button(
                                onClick = onSyncIndex,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPrimary,
                                    contentColor = AmberInk
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sync_full_irdb_cta")
                            ) {
                                Text("Sync All Databases", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else {
                items(
                    items = visibleEntries,
                    key = { it.path }
                ) { entry ->
                    IrdbEntryRow(
                        entry = entry,
                        isDownloading = entry.path in state.downloadingPaths,
                        onDownload = { onDownloadEntry(entry) },
                        onOpen = {
                            entry.savedRemoteId?.let(onOpenSavedRemote)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DatabaseHeader(
    totalCached: Int,
    downloadedCount: Int,
    isSyncing: Boolean,
    syncingLabel: String?,
    onSyncClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "IR Database",
                style = MaterialTheme.typography.headlineLarge,
                color = InkPrimary
            )
            Text(
                text = if (isSyncing && syncingLabel != null) {
                    "Syncing $syncingLabel…"
                } else if (totalCached > 0) {
                    "$totalCached indexed • $downloadedCount saved offline"
                } else {
                    "Flipper • IRDB • SmartIR • LIRC"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !isSyncing, onClick = onSyncClick)
                .testTag("irdb_sync_button"),
            shape = RoundedCornerShape(14.dp),
            color = if (isSyncing) DeckSurfaceHigh else AmberMuted,
            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        color = AmberGlow,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CloudSync,
                        contentDescription = "Sync database",
                        tint = AmberGlow,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = if (isSyncing) "Syncing" else "Sync",
                    style = MaterialTheme.typography.labelLarge,
                    color = AmberGlow
                )
            }
        }
    }
}

@Composable
private fun IrdbEntryRow(
    entry: IrdbEntryEntity,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onOpen: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable {
                if (entry.isDownloaded && entry.savedRemoteId != null) onOpen() else onDownload()
            },
        shape = RoundedCornerShape(18.dp),
        color = DeckSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isDownloaded) StatusEmerald.copy(alpha = 0.45f) else HardwareBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (entry.isDownloaded) StatusEmeraldContainer else DeckSurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = deviceTypeIcon(entry.type),
                    contentDescription = entry.displayCategory,
                    tint = if (entry.isDownloaded) StatusEmerald else AmberGlow,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.modelName,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${entry.irdbSource.badgeLabel} • ${entry.brand} • ${entry.displayCategory}" +
                        if (entry.buttonCount > 0) " • ${entry.buttonCount} keys" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            when {
                isDownloading -> {
                    CircularProgressIndicator(
                        color = AmberGlow,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(22.dp)
                    )
                }
                entry.isDownloaded -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusEmeraldContainer,
                        border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Saved offline",
                                tint = StatusEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberMuted,
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGlow,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchProgressCard(
    current: Int,
    total: Int,
    currentName: String,
    saved: Int,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AmberMuted.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Saving $current / $total offline ($saved done)",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkPrimary
                )
                TextButton(onClick = onCancel) {
                    Text("Stop", color = AmberGlow)
                }
            }
            LinearProgressIndicator(
                progress = { (current.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                color = AmberPrimary,
                trackColor = ChassisBlack,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = currentName,
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SyncErrorBanner(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PowerCrimsonContainer,
        border = BorderStroke(1.dp, PowerCrimsonBright.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = PowerCrimsonBright
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = InkPrimary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text("Retry", color = AmberGlow)
            }
        }
    }
}

@Composable
private fun irdbChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = DeckSurface,
    labelColor = InkSecondary,
    selectedContainerColor = AmberMuted,
    selectedLabelColor = AmberGlow
)
