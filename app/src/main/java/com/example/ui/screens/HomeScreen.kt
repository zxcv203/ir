package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SwapVert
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.QrShareHelper
import com.example.data.RemoteWithButtons
import com.example.ir.DeviceType
import com.example.transport.ConnectionType
import com.example.transport.TransportConnectionState
import com.example.ui.PulseIrUiState
import com.example.ui.components.ConnectionBadge
import com.example.ui.components.ConnectionStatusDotLabel
import com.example.ui.components.IrHardwareStatusBanner
import com.example.ui.components.IrLedPulseIndicator
import com.example.ui.components.deviceTypeIcon
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.BtIndigo
import com.example.ui.theme.BtIndigoMuted
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.ChassisGlow
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.WifiCyan
import com.example.ui.theme.WifiCyanMuted

@Composable
fun HomeScreen(
    uiState: PulseIrUiState,
    onFilterSelected: (DeviceType?) -> Unit,
    onRoomSelected: (String?) -> Unit,
    onMoveRemote: (index: Int, delta: Int) -> Unit,
    onRemoteClick: (Long) -> Unit,
    onDeleteRemote: (RemoteWithButtons) -> Unit,
    onOpenAddRemote: () -> Unit,
    onImportQrPayload: (String) -> Unit,
    onOpenTestGuide: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedDeviceId: Long? = null,
    showFab: Boolean = true
) {
    val context = LocalContext.current
    var reorderMode by remember { mutableStateOf(false) }

    val qrPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            QrShareHelper.decodeQrFromUri(context, uri).fold(
                onSuccess = { payload -> onImportQrPayload(payload) },
                onFailure = { err -> onShowMessage(err.message ?: "No QR code found in image") }
            )
        }
    }

    val rooms = remember(uiState.remotes) {
        uiState.remotes.map { it.device.roomTag }.distinct().sorted()
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HomeHeader(
                    hasEmitter = uiState.hasIrEmitter,
                    pulseSequenceId = uiState.pulseSequenceId,
                    reorderMode = reorderMode,
                    onToggleReorder = { reorderMode = !reorderMode },
                    onImportQr = {
                        qrPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenTestGuide = onOpenTestGuide
                )
            }

            item {
                IrHardwareStatusBanner(
                    hasEmitter = uiState.hasIrEmitter,
                    carrierRangeLabel = uiState.carrierRangeLabel
                )
            }

            // Room chips
            if (rooms.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = uiState.activeRoomFilter == null,
                                onClick = { onRoomSelected(null) },
                                label = { Text(stringResource(R.string.room_all)) },
                                colors = chipColors()
                            )
                        }
                        items(rooms) { room ->
                            val selected = uiState.activeRoomFilter == room
                            FilterChip(
                                selected = selected,
                                onClick = { onRoomSelected(if (selected) null else room) },
                                label = { Text(room) },
                                colors = chipColors()
                            )
                        }
                    }
                }
            }

            // Device type filters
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
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_saved_section),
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
                    EmptyRemotesCard(onCreateClick = onOpenAddRemote)
                }
            } else {
                itemsIndexed(
                    items = uiState.filteredRemotes,
                    key = { _, r -> r.device.id }
                ) { index, remote ->
                    RemoteCard(
                        remote = remote,
                        connectionState = uiState.connectionStates[remote.device.id],
                        isSelected = selectedDeviceId == remote.device.id,
                        reorderMode = reorderMode && uiState.activeFilter == null && uiState.activeRoomFilter == null,
                        canMoveUp = index > 0,
                        canMoveDown = index < uiState.filteredRemotes.lastIndex,
                        onMoveUp = { onMoveRemote(index, -1) },
                        onMoveDown = { onMoveRemote(index, 1) },
                        onClick = { onRemoteClick(remote.device.id) },
                        onDeleteClick = { onDeleteRemote(remote) }
                    )
                }
            }
        }

        if (showFab) {
            FloatingActionButton(
                onClick = onOpenAddRemote,
                containerColor = AmberPrimary,
                contentColor = AmberInk,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp)
                    .testTag("fab_add_remote")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.fab_add_remote)
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(
    hasEmitter: Boolean,
    pulseSequenceId: Long,
    reorderMode: Boolean,
    onToggleReorder: () -> Unit,
    onImportQr: () -> Unit,
    onOpenTestGuide: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = InkPrimary
                )
                IrLedPulseIndicator(
                    pulseSequenceId = pulseSequenceId,
                    hasEmitter = hasEmitter
                )
            }
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onImportQr,
                modifier = Modifier.testTag("import_qr_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = stringResource(R.string.qr_import_title),
                    tint = InkSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onToggleReorder,
                modifier = Modifier.testTag("reorder_remotes_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = stringResource(R.string.action_reorder),
                    tint = if (reorderMode) AmberGlow else InkSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onOpenTestGuide,
                modifier = Modifier.testTag("test_guide_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = stringResource(R.string.action_test_guide),
                    tint = InkSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = activeFilter == null,
                onClick = { onFilterSelected(null) },
                label = { Text("${stringResource(R.string.filter_all)} ($totalCount)") },
                modifier = Modifier.testTag("filter_chip_all"),
                colors = chipColors(),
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
                colors = chipColors(),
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
    connectionState: TransportConnectionState?,
    isSelected: Boolean,
    reorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val transport = remote.device.transportType
    val (iconBg, iconTint) = when (transport) {
        ConnectionType.IR -> (if (isSelected) AmberMuted else DeckSurfaceHigh) to AmberGlow
        ConnectionType.WIFI -> WifiCyanMuted to WifiCyan
        ConnectionType.BLUETOOTH_HID -> BtIndigoMuted to BtIndigo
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
                .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = deviceTypeIcon(remote.device.type),
                    contentDescription = remote.device.type.displayName,
                    tint = iconTint,
                    modifier = Modifier.size(25.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = remote.device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${remote.device.brand} • ${remote.device.roomTag}",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    ConnectionBadge(type = transport)
                    if (transport != ConnectionType.IR) {
                        ConnectionStatusDotLabel(state = connectionState)
                    } else {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ChassisBlack,
                            border = BorderStroke(1.dp, HardwareBorder)
                        ) {
                            Text(
                                text = "${remote.buttons.size} KEYS",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkTertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (reorderMode) {
                Column {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (canMoveUp) AmberGlow else InkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (canMoveDown) AmberGlow else InkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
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
                        .size(26.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRemotesCard(onCreateClick: () -> Unit) {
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
                contentDescription = "Remote illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(144.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_remotes_title),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_remotes_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onCreateClick),
                shape = RoundedCornerShape(14.dp),
                color = AmberMuted,
                border = BorderStroke(1.dp, AmberPrimary)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.fab_add_remote),
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberGlow
                    )
                }
            }
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    containerColor = DeckSurface,
    labelColor = InkSecondary,
    iconColor = InkSecondary,
    selectedContainerColor = AmberMuted,
    selectedLabelColor = AmberGlow,
    selectedLeadingIconColor = AmberGlow
)
