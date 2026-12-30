package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RemoteWithButtons
import com.example.ir.DeviceType
import com.example.ui.PulseIrUiState
import com.example.ui.components.IrHardwareStatusBanner
import com.example.ui.components.IrLedPulseIndicator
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

@Composable
fun HomeScreen(
    uiState: PulseIrUiState,
    onFilterSelected: (DeviceType?) -> Unit,
    onRemoteClick: (Long) -> Unit,
    onDeleteRemote: (RemoteWithButtons) -> Unit,
    onOpenNewRemote: () -> Unit,
    onOpenImportIr: () -> Unit,
    onOpenTestGuide: () -> Unit,
    modifier: Modifier = Modifier,
    selectedDeviceId: Long? = null,
    showFab: Boolean = true
) {
    var fabExpanded by remember { mutableStateOf(false) }

    Box(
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
                .testTag("remotes_list"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HomeHeader(
                    hasEmitter = uiState.hasIrEmitter,
                    pulseSequenceId = uiState.pulseSequenceId,
                    onOpenTestGuide = onOpenTestGuide
                )
            }

            item {
                IrHardwareStatusBanner(
                    hasEmitter = uiState.hasIrEmitter,
                    carrierRangeLabel = uiState.carrierRangeLabel
                )
            }

            item {
                CategoryFilterRow(
                    activeFilter = uiState.activeFilter,
                    counts = DeviceType.entries.associateWith { type ->
                        uiState.remotes.count { it.device.type == type }
                    },
                    totalCount = uiState.remotes.size,
                    onFilterSelected = onFilterSelected
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SAVED REMOTES",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    Text(
                        text = "${uiState.filteredRemotes.size} profile${if (uiState.filteredRemotes.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkTertiary
                    )
                }
            }

            if (uiState.filteredRemotes.isEmpty() && !uiState.isLoading) {
                item {
                    EmptyRemotesCard(
                        onImportClick = onOpenImportIr,
                        onCreateClick = onOpenNewRemote
                    )
                }
            } else {
                items(
                    items = uiState.filteredRemotes,
                    key = { it.device.id }
                ) { remote ->
                    RemoteCard(
                        remote = remote,
                        isSelected = selectedDeviceId == remote.device.id,
                        onClick = { onRemoteClick(remote.device.id) },
                        onDeleteClick = { onDeleteRemote(remote) }
                    )
                }
            }
        }

        if (showFab) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                onOpenImportIr()
                            },
                            containerColor = DeckSurfaceHigh,
                            contentColor = AmberGlow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_import_ir"),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.FileUpload,
                                    contentDescription = "Import Flipper .ir file"
                                )
                            },
                            text = { Text("Import Flipper .ir") }
                        )
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                onOpenNewRemote()
                            },
                            containerColor = DeckSurfaceHigh,
                            contentColor = InkPrimary,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_new_remote"),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsRemote,
                                    contentDescription = "Create new remote"
                                )
                            },
                            text = { Text("New Remote") }
                        )
                    }
                }

                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    containerColor = AmberPrimary,
                    contentColor = AmberInk,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("fab_add_remote")
                ) {
                    Icon(
                        imageVector = if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = if (fabExpanded) "Close menu" else "Add or import remote"
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    hasEmitter: Boolean,
    pulseSequenceId: Long,
    onOpenTestGuide: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PulseIR",
                    style = MaterialTheme.typography.headlineLarge,
                    color = InkPrimary
                )
                IrLedPulseIndicator(
                    pulseSequenceId = pulseSequenceId,
                    hasEmitter = hasEmitter
                )
            }
            Text(
                text = "Universal offline infrared deck",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }

        IconButton(
            onClick = onOpenTestGuide,
            modifier = Modifier.testTag("test_guide_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.HelpOutline,
                contentDescription = "Hardware test guide",
                tint = InkSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun CategoryFilterRow(
    activeFilter: DeviceType?,
    counts: Map<DeviceType, Int>,
    totalCount: Int,
    onFilterSelected: (DeviceType?) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = activeFilter == null,
                onClick = { onFilterSelected(null) },
                label = { Text("All ($totalCount)") },
                modifier = Modifier.testTag("filter_chip_all"),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DeckSurface,
                    labelColor = InkSecondary,
                    selectedContainerColor = AmberMuted,
                    selectedLabelColor = AmberGlow
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = activeFilter == null,
                    borderColor = HardwareBorder,
                    selectedBorderColor = AmberPrimary
                )
            )
        }
        items(DeviceType.entries) { type ->
            val selected = activeFilter == type
            val count = counts[type] ?: 0
            FilterChip(
                selected = selected,
                onClick = { onFilterSelected(if (selected) null else type) },
                label = { Text("${type.displayName} ($count)") },
                leadingIcon = {
                    Icon(
                        imageVector = deviceTypeIcon(type),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("filter_chip_${type.name.lowercase()}"),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DeckSurface,
                    labelColor = InkSecondary,
                    iconColor = InkSecondary,
                    selectedContainerColor = AmberMuted,
                    selectedLabelColor = AmberGlow,
                    selectedLeadingIconColor = AmberGlow
                ),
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

@Composable
private fun RemoteCard(
    remote: RemoteWithButtons,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val formatsSummary = remember(remote.buttons) {
        remote.buttons
            .map { it.format }
            .distinct()
            .joinToString(" • ")
            .ifBlank { "No keys" }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("remote_card_${remote.device.id}"),
        shape = RoundedCornerShape(22.dp),
        color = if (isSelected) DeckSurfaceHigh else DeckSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AmberPrimary else HardwareBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isSelected) AmberMuted else DeckSurfaceHigh
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = deviceTypeIcon(remote.device.type),
                    contentDescription = remote.device.type.displayName,
                    tint = AmberGlow,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = remote.device.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${remote.device.brand} • ${remote.device.type.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ChassisBlack,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Text(
                            text = "${remote.buttons.size} KEYS",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGlow,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = formatsSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("delete_remote_${remote.device.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${remote.device.name}",
                    tint = InkTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyRemotesCard(
    onImportClick: () -> Unit,
    onCreateClick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_ir_empty_state_1798634456597)
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, HardwareBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_ir_empty_state_1798634456597,
                contentDescription = "IR remote illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No remotes here yet",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Create a custom profile or import a Flipper-IRDB .ir file to start blasting commands.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onImportClick),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberMuted,
                    border = BorderStroke(1.dp, AmberPrimary)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Import .ir",
                            style = MaterialTheme.typography.labelLarge,
                            color = AmberGlow
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onCreateClick),
                    shape = RoundedCornerShape(14.dp),
                    color = DeckSurfaceHigh,
                    border = BorderStroke(1.dp, HardwareBorder)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "New Remote",
                            style = MaterialTheme.typography.labelLarge,
                            color = InkPrimary
                        )
                    }
                }
            }
        }
    }
}
