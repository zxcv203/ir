package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.QrShareHelper
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteWithButtons
import com.example.transport.ConnectionType
import com.example.transport.RemoteCommandKeys
import com.example.transport.WakeOnLanSender
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.BtIndigo
import com.example.ui.theme.BtIndigoMuted
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.WifiCyan
import com.example.ui.theme.WifiCyanMuted

/**
 * Quick streaming app & HDMI input launcher pad (Netflix, YouTube, Prime, Spotify, HDMI 1/2).
 */
@Composable
fun QuickAppsDeck(
    connectionType: ConnectionType,
    onLaunchApp: (String) -> Unit
) {
    data class AppTile(val key: String, val label: String, val accent: Color, val icon: ImageVector)
    val tiles = listOf(
        AppTile(RemoteCommandKeys.APP_NETFLIX, "Netflix", PowerCrimsonBright, Icons.Rounded.Movie),
        AppTile(RemoteCommandKeys.APP_YOUTUBE, "YouTube", PowerCrimsonBright, Icons.Rounded.PlayArrow),
        AppTile(RemoteCommandKeys.APP_PRIME, "Prime Video", WifiCyan, Icons.Rounded.Cast),
        AppTile(RemoteCommandKeys.APP_SPOTIFY, "Spotify", StatusEmerald, Icons.Rounded.MusicNote),
        AppTile(RemoteCommandKeys.APP_HDMI_1, "HDMI 1", AmberGlow, Icons.Rounded.Input),
        AppTile(RemoteCommandKeys.APP_HDMI_2, "HDMI 2", BtIndigo, Icons.Rounded.Input)
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (connectionType != ConnectionType.WIFI) {
            Text(
                text = stringResource(R.string.apps_wifi_hint),
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }
        tiles.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                row.forEach { tile ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onLaunchApp(tile.key) }
                            .testTag("app_tile_${tile.key.lowercase()}"),
                        shape = RoundedCornerShape(18.dp),
                        color = DeckSurface,
                        border = BorderStroke(1.dp, tile.accent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tile.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(20.dp))
                            }
                            Text(tile.label, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive **Touchpad / Mouse** surface for Bluetooth HID Mouse (Report ID 3) and smart TVs.
 */
@Composable
fun TouchpadDeck(
    isBluetoothHid: Boolean,
    onMove: (dx: Int, dy: Int, wheel: Int) -> Unit,
    onClick: (rightClick: Boolean) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(24.dp))
                .pointerInput(Unit) {
                    detectTapGestures {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick(false)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onMove((dragAmount.x * 1.3f).toInt(), (dragAmount.y * 1.3f).toInt(), 0)
                    }
                }
                .testTag("touchpad_surface"),
            shape = RoundedCornerShape(24.dp),
            color = ChassisBlack,
            border = BorderStroke(1.dp, if (isBluetoothHid) BtIndigo.copy(alpha = 0.6f) else HardwareBorder)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = if (isBluetoothHid) BtIndigo else AmberGlow,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.touchpad_hint_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isBluetoothHid) stringResource(R.string.touchpad_hint_bt)
                    else stringResource(R.string.touchpad_hint_fallback),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick(false)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Icon(Icons.Rounded.Mouse, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.touchpad_left_click), color = InkPrimary)
            }
            OutlinedButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick(true)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Text(stringResource(R.string.touchpad_right_click), color = InkPrimary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onMove(0, 0, 2) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberGlow)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Scroll Up", color = InkSecondary)
            }
            OutlinedButton(
                onClick = { onMove(0, 0, -2) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberGlow)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Scroll Down", color = InkSecondary)
            }
        }
    }
}

/**
 * Offline QR Code dialog for sharing a remote to another device.
 */
@Composable
fun ShareQrDialog(
    remote: RemoteWithButtons,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val shareJson = remember(remote) { QrShareHelper.encodeRemoteToShareJson(remote) }
    val qrBitmap = remember(shareJson) { QrShareHelper.generateQrBitmap(shareJson, 512) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckSurface,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = { Text(stringResource(R.string.qr_share_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = remote.device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberGlow
                )
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code for ${remote.device.name}",
                            modifier = Modifier
                                .size(220.dp)
                                .padding(10.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.qr_share_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareJson)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share ${remote.device.name}"))
                },
                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = AmberInk)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.qr_share_text))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

/**
 * Dialog allowing users to **Pin/Unpin** a key as favorite and pick a **custom hardware cap color**.
 */
@Composable
fun ButtonCustomizeDialog(
    button: RemoteButtonEntity,
    onSave: (isPinned: Boolean, colorHex: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var pinned by remember(button.id) { mutableStateOf(button.isPinned) }
    var selectedHex by remember(button.id) { mutableStateOf(button.customColorHex) }

    val colorOptions = listOf(
        null to Color(0xFF25252B),
        "#F59E0B" to AmberPrimary,
        "#38BDF8" to WifiCyan,
        "#818CF8" to BtIndigo,
        "#34D399" to StatusEmerald,
        "#DC4C3E" to PowerCrimsonBright
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckSurface,
        titleContentColor = InkPrimary,
        title = { Text("Customize \"${button.label}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.pin_favorite_key), color = InkPrimary)
                    }
                    Switch(
                        checked = pinned,
                        onCheckedChange = { pinned = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = AmberInk, checkedTrackColor = AmberPrimary)
                    )
                }
                Text(stringResource(R.string.custom_key_color), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorOptions.forEach { (hex, color) ->
                        val selected = selectedHex == hex
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedHex = hex }
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(pinned, selectedHex) },
                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = AmberInk)
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

/**
 * Per-remote settings sheet: **Sleep Timer (15/30/60m)**, **Wake-on-LAN (MAC)**,
 * **Room Assignment**, **OLED Night Dim**, **Keep Screen Awake**, **Hardware Volume Keys**,
 * and **Compact 3-column grid**.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteSettingsSheet(
    remote: RemoteWithButtons,
    sleepTimerRemainingSec: Int?,
    keepScreenAwake: Boolean,
    oledDimMode: Boolean,
    hwVolumeEnabled: Boolean,
    compactGrid: Boolean,
    onStartSleepTimer: (minutes: Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSaveRoom: (String) -> Unit,
    onSaveMac: (String) -> Unit,
    onSendWol: (String) -> Unit,
    onToggleKeepAwake: (Boolean) -> Unit,
    onToggleOledDim: (Boolean) -> Unit,
    onToggleHwVolume: (Boolean) -> Unit,
    onToggleCompactGrid: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var macInput by remember(remote.device.id) { mutableStateOf(remote.device.macAddress.orEmpty()) }
    var macError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.remote_settings_title), style = MaterialTheme.typography.headlineSmall, color = InkPrimary)

            // Sleep timer
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ChassisBlack,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.sleep_timer_title), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        }
                        if (sleepTimerRemainingSec != null) {
                            val mins = sleepTimerRemainingSec / 60
                            val secs = sleepTimerRemainingSec % 60
                            Text("%02d:%02d".format(mins, secs), style = MaterialTheme.typography.labelLarge, color = AmberGlow)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { m ->
                            OutlinedButton(
                                onClick = { onStartSleepTimer(m) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f))
                            ) {
                                Text("${m}m", color = AmberGlow)
                            }
                        }
                        if (sleepTimerRemainingSec != null) {
                            TextButton(onClick = onCancelSleepTimer) {
                                Text(stringResource(R.string.action_cancel), color = PowerCrimsonBright)
                            }
                        }
                    }
                }
            }

            // Room assignment
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.room_assign_title), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteCommandKeys.ROOM_PRESETS.forEach { room ->
                        val selected = remote.device.roomTag.equals(room, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { onSaveRoom(room) },
                            label = { Text(room, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChassisBlack,
                                labelColor = InkSecondary,
                                selectedContainerColor = AmberMuted,
                                selectedLabelColor = AmberGlow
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

            // Wake-on-LAN MAC address
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ChassisBlack,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.wol_title), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                    OutlinedTextField(
                        value = macInput,
                        onValueChange = {
                            macInput = it
                            macError = null
                        },
                        label = { Text("MAC (AA:BB:CC:DD:EE:FF)") },
                        singleLine = true,
                        isError = macError != null,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = WifiCyan,
                            unfocusedBorderColor = HardwareBorder,
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary
                        )
                    )
                    if (macError != null) {
                        Text(macError!!, style = MaterialTheme.typography.labelSmall, color = PowerCrimsonBright)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (macInput.isNotBlank() && !WakeOnLanSender.isValidMac(macInput)) {
                                    macError = "Invalid MAC format"
                                } else {
                                    onSaveMac(macInput)
                                }
                            },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HardwareBorder)
                        ) {
                            Text(stringResource(R.string.action_save), color = InkPrimary)
                        }
                        Button(
                            onClick = {
                                if (!WakeOnLanSender.isValidMac(macInput)) {
                                    macError = "Enter valid MAC first"
                                } else {
                                    onSaveMac(macInput)
                                    onSendWol(macInput)
                                }
                            },
                            modifier = Modifier.weight(1.3f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WifiCyan, contentColor = ChassisBlack)
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.wol_send_btn))
                        }
                    }
                }
            }

            // Toggles
            ToggleRow(stringResource(R.string.pref_oled_dim), oledDimMode, onToggleOledDim)
            ToggleRow(stringResource(R.string.pref_keep_awake), keepScreenAwake, onToggleKeepAwake)
            ToggleRow(stringResource(R.string.pref_hw_volume), hwVolumeEnabled, onToggleHwVolume)
            ToggleRow(stringResource(R.string.pref_compact_grid), compactGrid, onToggleCompactGrid)
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DeckSurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = AmberInk, checkedTrackColor = AmberPrimary)
        )
    }
}
