package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.toColorInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BackupExporter
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteWithButtons
import com.example.ir.DeviceType
import com.example.transport.ConnectionType
import com.example.transport.TransportConnectionState
import com.example.transport.TransportSendResult
import com.example.ui.AcDisplayState
import com.example.ui.components.ConnectionBadge
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.FormatBadge
import com.example.ui.components.HardwareKeyButton
import com.example.ui.components.IrLedPulseIndicator
import com.example.ui.components.KeyboardInputSheet
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.ChassisGlow
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.StatusEmerald

private enum class DeckMode {
    MAIN,
    NUMPAD,
    MEDIA,
    APPS,
    TOUCHPAD
}

@Composable
fun RemoteScreen(
    remote: RemoteWithButtons,
    hasEmitter: Boolean,
    connectionState: TransportConnectionState?,
    pulseSequenceId: Long,
    lastSendResult: TransportSendResult?,
    acDisplayState: AcDisplayState,
    sleepTimerRemainingSec: Int?,
    keepScreenAwake: Boolean,
    oledDimMode: Boolean,
    hwVolumeEnabled: Boolean,
    compactGrid: Boolean,
    autoReconnect: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onPressButton: (RemoteButtonEntity) -> Unit,
    onLaunchApp: (String) -> Unit,
    onSendText: (String) -> Unit,
    onSendSpecialKey: (String) -> Unit,
    onMouseMove: (dx: Int, dy: Int, wheel: Int) -> Unit,
    onMouseClick: (rightClick: Boolean) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenAddButton: () -> Unit,
    onDeleteButton: (RemoteButtonEntity) -> Unit,
    onCustomizeButton: (RemoteButtonEntity, Boolean, String?) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSaveRoom: (String) -> Unit,
    onSaveMac: (String) -> Unit,
    onSendWol: (String) -> Unit,
    onToggleKeepAwake: (Boolean) -> Unit,
    onToggleOledDim: (Boolean) -> Unit,
    onToggleHwVolume: (Boolean) -> Unit,
    onToggleCompactGrid: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val transport = remote.device.transportType

    var editCustomMode by remember(remote.device.id) { mutableStateOf(false) }
    var deckMode by remember(remote.device.id) { mutableStateOf(DeckMode.MAIN) }
    var showKeyboardSheet by remember(remote.device.id) { mutableStateOf(false) }
    var showQrShare by remember(remote.device.id) { mutableStateOf(false) }
    var showSettingsSheet by remember(remote.device.id) { mutableStateOf(false) }
    var customizeTarget by remember { mutableStateOf<RemoteButtonEntity?>(null) }

    // Keep screen awake while remote deck is open
    DisposableEffect(keepScreenAwake, activity) {
        if (keepScreenAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Smart auto-reconnect when opening a Wi-Fi or Bluetooth remote
    LaunchedEffect(remote.device.id, autoReconnect) {
        if (autoReconnect && transport != ConnectionType.IR && connectionState !is TransportConnectionState.Connected) {
            onConnect()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            val irText = BackupExporter.exportRemoteToFlipperIr(remote)
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(irText.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            onShowMessage(if (ok) "Exported ${remote.device.name}.ir" else "Failed to export .ir file")
        }
    }

    val backgroundBrush = if (oledDimMode) {
        Brush.verticalGradient(listOf(Color.Black, Color.Black))
    } else {
        Brush.verticalGradient(listOf(ChassisGlow, ChassisBlack, ChassisBlack))
    }

    val pinnedButtons = remember(remote.buttons) {
        remote.sortedButtons.filter { it.isPinned }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .alpha(if (oledDimMode) 0.72f else 1f)
    ) {
        // Top hardware bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("remote_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to remotes",
                        tint = InkPrimary
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = remote.device.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ConnectionBadge(type = transport)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${remote.device.brand} • ${remote.device.roomTag}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (sleepTimerRemainingSec != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(12.dp))
                            Text(
                                text = "%02d:%02d".format(sleepTimerRemainingSec / 60, sleepTimerRemainingSec % 60),
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow
                            )
                        }
                    }
                }
            }

            if (transport == ConnectionType.IR) {
                IrLedPulseIndicator(
                    pulseSequenceId = pulseSequenceId,
                    hasEmitter = hasEmitter,
                    modifier = Modifier.padding(end = 2.dp)
                )
            }

            IconButton(
                onClick = { showQrShare = true },
                modifier = Modifier.testTag("share_qr_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = stringResource(R.string.qr_share_title),
                    tint = InkSecondary
                )
            }

            if (transport == ConnectionType.IR) {
                IconButton(
                    onClick = {
                        val safeName = remote.device.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                        exportLauncher.launch("${safeName}.ir")
                    },
                    modifier = Modifier.testTag("export_ir_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownload,
                        contentDescription = stringResource(R.string.action_export_ir),
                        tint = InkSecondary
                    )
                }
            }

            IconButton(
                onClick = { showSettingsSheet = true },
                modifier = Modifier.testTag("remote_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.remote_settings_title),
                    tint = AmberGlow
                )
            }
        }

        // Live Wi-Fi / BT status strip + Keyboard/Voice drawer launcher
        if (transport != ConnectionType.IR) {
            ConnectionStatusPill(
                type = transport,
                state = connectionState,
                subtitle = remote.device.hostAddress ?: remote.device.bluetoothAddress,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onOpenKeyboard = { showKeyboardSheet = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Deck mode switcher: Main | 0–9 | Media | Apps | Pad
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckModeChip(stringResource(R.string.deck_main), deckMode == DeckMode.MAIN, { deckMode = DeckMode.MAIN })
            DeckModeChip(stringResource(R.string.deck_numpad), deckMode == DeckMode.NUMPAD, { deckMode = DeckMode.NUMPAD })
            DeckModeChip(stringResource(R.string.deck_media), deckMode == DeckMode.MEDIA, { deckMode = DeckMode.MEDIA })
            DeckModeChip(stringResource(R.string.deck_apps), deckMode == DeckMode.APPS, { deckMode = DeckMode.APPS })
            DeckModeChip(stringResource(R.string.deck_touchpad), deckMode == DeckMode.TOUCHPAD, { deckMode = DeckMode.TOUCHPAD })
        }

        // Pinned favorite keys strip
        if (pinnedButtons.isNotEmpty() && deckMode == DeckMode.MAIN) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pinnedButtons, key = { "pin_${it.id}" }) { btn ->
                    val tint = parseColorOrNull(btn.customColorHex) ?: AmberPrimary
                    Surface(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPressButton(btn) },
                        shape = RoundedCornerShape(12.dp),
                        color = tint.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, tint)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                            Text(btn.label, style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                        }
                    }
                }
            }
        }

        // Scrollable remote deck
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .testTag("remote_deck_scroll"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    when (deckMode) {
                        DeckMode.MAIN -> {
                            val remaining = when (remote.device.type) {
                                DeviceType.TV -> tvRemoteDeck(remote.sortedButtons, onPressButton)
                                DeviceType.AC -> acRemoteDeck(remote.sortedButtons, acDisplayState, onPressButton)
                                DeviceType.RECEIVER -> receiverRemoteDeck(remote.sortedButtons, onPressButton)
                            }
                            if (remaining.isNotEmpty() || editCustomMode) {
                                Spacer(modifier = Modifier.height(18.dp))
                                CustomButtonsSection(
                                    buttons = if (editCustomMode) remote.sortedButtons else remaining,
                                    columns = if (compactGrid) 3 else 2,
                                    editMode = editCustomMode,
                                    onToggleEdit = { editCustomMode = !editCustomMode },
                                    onPress = onPressButton,
                                    onCustomize = { customizeTarget = it },
                                    onDelete = onDeleteButton
                                )
                            } else {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { editCustomMode = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeckSurface,
                                    border = BorderStroke(1.dp, HardwareBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                                        Text(stringResource(R.string.action_customize_keys), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                    }
                                }
                            }
                        }
                        DeckMode.NUMPAD -> NumpadDeck(remote.device.id, remote.sortedButtons, onPressButton)
                        DeckMode.MEDIA -> MediaPlaybackDeck(remote.device.id, remote.sortedButtons, onPressButton)
                        DeckMode.APPS -> QuickAppsDeck(transport, onLaunchApp)
                        DeckMode.TOUCHPAD -> TouchpadDeck(
                            isBluetoothHid = transport == ConnectionType.BLUETOOTH_HID,
                            onMove = onMouseMove,
                            onClick = onMouseClick
                        )
                    }
                }

                if (transport == ConnectionType.IR) {
                    item {
                        Button(
                            onClick = onOpenAddButton,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("add_custom_button_cta"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AmberMuted, contentColor = AmberGlow),
                            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_add_button))
                        }
                    }
                }
            }
        }

        // Bottom unified telemetry bar
        UnifiedTelemetryBar(
            transport = transport,
            hasEmitter = hasEmitter,
            lastSendResult = lastSendResult
        )
    }

    if (showKeyboardSheet) {
        KeyboardInputSheet(
            remoteName = remote.device.name,
            connectionType = transport,
            onSendText = onSendText,
            onSendEnter = { onSendSpecialKey("ENTER") },
            onSendBackspace = { onSendSpecialKey("BACKSPACE") },
            onDismiss = { showKeyboardSheet = false }
        )
    }

    if (showQrShare) {
        ShareQrDialog(remote = remote, onDismiss = { showQrShare = false })
    }

    customizeTarget?.let { target ->
        ButtonCustomizeDialog(
            button = target,
            onSave = { pinned, hex ->
                onCustomizeButton(target, pinned, hex)
                customizeTarget = null
            },
            onDismiss = { customizeTarget = null }
        )
    }

    if (showSettingsSheet) {
        RemoteSettingsSheet(
            remote = remote,
            sleepTimerRemainingSec = sleepTimerRemainingSec,
            keepScreenAwake = keepScreenAwake,
            oledDimMode = oledDimMode,
            hwVolumeEnabled = hwVolumeEnabled,
            compactGrid = compactGrid,
            onStartSleepTimer = onStartSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            onSaveRoom = onSaveRoom,
            onSaveMac = onSaveMac,
            onSendWol = onSendWol,
            onToggleKeepAwake = onToggleKeepAwake,
            onToggleOledDim = onToggleOledDim,
            onToggleHwVolume = onToggleHwVolume,
            onToggleCompactGrid = onToggleCompactGrid,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun DeckModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AmberMuted else DeckSurface,
        border = BorderStroke(1.dp, if (selected) AmberPrimary else HardwareBorder)
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) AmberGlow else InkSecondary)
        }
    }
}

@Composable
private fun CustomButtonsSection(
    buttons: List<RemoteButtonEntity>,
    columns: Int,
    editMode: Boolean,
    onToggleEdit: () -> Unit,
    onPress: (RemoteButtonEntity) -> Unit,
    onCustomize: (RemoteButtonEntity) -> Unit,
    onDelete: (RemoteButtonEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (editMode) "TAP KEY TO PIN / COLOR" else "CUSTOM & IMPORTED KEYS",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleEdit),
                shape = RoundedCornerShape(10.dp),
                color = if (editMode) AmberMuted else DeckSurface,
                border = BorderStroke(1.dp, if (editMode) AmberPrimary else HardwareBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (editMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (editMode) AmberGlow else InkSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (editMode) "Done" else "Edit",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (editMode) AmberGlow else InkSecondary
                    )
                }
            }
        }

        buttons.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { btn ->
                    val customTint = parseColorOrNull(btn.customColorHex)
                    Box(modifier = Modifier.weight(1f)) {
                        HardwareKeyButton(
                            label = btn.label,
                            subLabel = if (btn.transportType == ConnectionType.IR) "${btn.irFormat.name} • ${btn.frequencyHz / 1000}k" else btn.transportType.badgeLabel,
                            height = if (columns == 3) 62.dp else 68.dp,
                            shape = RoundedCornerShape(16.dp),
                            onClick = { if (editMode) onCustomize(btn) else onPress(btn) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (customTint != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(customTint)
                            )
                        }
                        if (editMode) {
                            IconButton(
                                onClick = { onDelete(btn) },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PowerCrimsonBright),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${btn.label}", tint = AmberInk, modifier = Modifier.size(14.dp))
                                }
                            }
                        } else if (btn.transportType == ConnectionType.IR) {
                            FormatBadge(
                                format = btn.irFormat,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun UnifiedTelemetryBar(
    transport: ConnectionType,
    hasEmitter: Boolean,
    lastSendResult: TransportSendResult?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("signal_telemetry_bar"),
        shape = RoundedCornerShape(16.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, HardwareBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Sensors,
                contentDescription = null,
                tint = when (lastSendResult) {
                    is TransportSendResult.Error -> PowerCrimsonBright
                    is TransportSendResult.Sent -> if (lastSendResult.simulated) AmberGlow else StatusEmerald
                    null -> InkTertiary
                },
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                val primary = when (lastSendResult) {
                    null -> stringResource(R.string.last_signal_idle)
                    is TransportSendResult.Sent -> {
                        val mode = if (lastSendResult.simulated) "SIM" else lastSendResult.connectionType.badgeLabel
                        "$mode • ${lastSendResult.buttonLabel.uppercase()}"
                    }
                    is TransportSendResult.Error -> "ERR • ${lastSendResult.buttonLabel}"
                }
                val secondary = when (lastSendResult) {
                    null -> if (transport == ConnectionType.IR && !hasEmitter) "IR Preview Mode" else "Ready • ${transport.displayName}"
                    is TransportSendResult.Sent -> lastSendResult.detail
                    is TransportSendResult.Error -> lastSendResult.message
                }
                Text(primary, style = MaterialTheme.typography.labelMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(secondary, style = MaterialTheme.typography.labelSmall, color = InkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun parseColorOrNull(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return runCatching { Color(hex.toColorInt()) }.getOrNull()
}
