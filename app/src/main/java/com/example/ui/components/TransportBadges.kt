package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.transport.ConnectionType
import com.example.transport.TransportConnectionState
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
 * Compact transport pill displayed on Home Screen remote cards (`IR`, `Wi-Fi`, `BT`).
 */
@Composable
fun ConnectionBadge(
    type: ConnectionType,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (type) {
        ConnectionType.IR -> Triple(AmberMuted, AmberGlow, Icons.Rounded.SettingsRemote)
        ConnectionType.WIFI -> Triple(WifiCyanMuted, WifiCyan, Icons.Rounded.Wifi)
        ConnectionType.BLUETOOTH_HID -> Triple(BtIndigoMuted, BtIndigo, Icons.Rounded.Bluetooth)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = type.displayName,
                tint = fg,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = type.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

/**
 * Inline dot + short label describing live Wi-Fi / Bluetooth connection state.
 */
@Composable
fun ConnectionStatusDotLabel(
    state: TransportConnectionState?,
    modifier: Modifier = Modifier
) {
    val (dotColor, label) = when (state) {
        is TransportConnectionState.Connected -> StatusEmerald to stringResource(R.string.status_connected)
        is TransportConnectionState.Connecting -> AmberGlow to stringResource(R.string.status_connecting)
        is TransportConnectionState.PairingRequired -> AmberGlow to stringResource(R.string.status_pairing)
        is TransportConnectionState.Unavailable -> PowerCrimsonBright to stringResource(R.string.status_unavailable)
        is TransportConnectionState.Disconnected, TransportConnectionState.Idle, null ->
            InkTertiary to stringResource(R.string.status_offline)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (state is TransportConnectionState.Connected) StatusEmerald else InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Interactive top-bar strip shown on Wi-Fi / Bluetooth remote decks with one-tap reconnect/disconnect.
 */
@Composable
fun ConnectionStatusPill(
    type: ConnectionType,
    state: TransportConnectionState?,
    subtitle: String?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = state is TransportConnectionState.Connected
    val accentColor: Color = when (state) {
        is TransportConnectionState.Connected -> StatusEmerald
        is TransportConnectionState.Connecting, is TransportConnectionState.PairingRequired -> AmberGlow
        is TransportConnectionState.Unavailable -> PowerCrimsonBright
        else -> if (type == ConnectionType.WIFI) WifiCyan else BtIndigo
    }
    val statusText = when (state) {
        is TransportConnectionState.Connected -> state.label
        is TransportConnectionState.Connecting -> state.label
        is TransportConnectionState.PairingRequired -> state.prompt
        is TransportConnectionState.Disconnected -> state.reason ?: stringResource(R.string.status_offline)
        is TransportConnectionState.Unavailable -> state.reason
        else -> subtitle ?: stringResource(R.string.status_offline)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("connection_status_pill"),
        shape = RoundedCornerShape(14.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = type.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onOpenKeyboard,
                modifier = Modifier.testTag("open_keyboard_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = stringResource(R.string.action_keyboard_input),
                    tint = AmberGlow
                )
            }
            IconButton(
                onClick = if (isConnected) onDisconnect else onConnect,
                modifier = Modifier.testTag("toggle_connection_button")
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.LinkOff else Icons.Rounded.Refresh,
                    contentDescription = stringResource(
                        if (isConnected) R.string.action_disconnect else R.string.action_reconnect
                    ),
                    tint = if (isConnected) InkSecondary else accentColor
                )
            }
        }
    }
}

/**
 * Compact hardware-styled text input drawer for sending typed text via Bluetooth HID or Smart TV Wi-Fi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardInputSheet(
    remoteName: String,
    connectionType: ConnectionType,
    onSendText: (String) -> Unit,
    onSendEnter: () -> Unit,
    onSendBackspace: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                text = spoken
                onSendText(spoken)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = null,
                    tint = AmberGlow
                )
                Column {
                    Text(
                        text = stringResource(R.string.keyboard_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary
                    )
                    Text(
                        text = "$remoteName • ${connectionType.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.keyboard_input_hint)) },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                            }
                            runCatching { voiceLauncher.launch(intent) }
                        },
                        modifier = Modifier.testTag("keyboard_voice_mic_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.action_voice_input),
                            tint = AmberGlow
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("remote_keyboard_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberPrimary,
                    unfocusedBorderColor = HardwareBorder,
                    focusedContainerColor = ChassisBlack,
                    unfocusedContainerColor = ChassisBlack,
                    focusedTextColor = InkPrimary,
                    unfocusedTextColor = InkPrimary,
                    cursorColor = AmberGlow
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSendBackspace,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("keyboard_backspace_btn"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HardwareBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = stringResource(R.string.keyboard_backspace),
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = onSendEnter,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1f)
                        .testTag("keyboard_enter_btn"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HardwareBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.keyboard_enter))
                }
                Button(
                    onClick = {
                        if (text.isNotEmpty()) {
                            onSendText(text)
                            text = ""
                        }
                    },
                    enabled = text.isNotEmpty(),
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1.3f)
                        .testTag("keyboard_send_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = AmberInk
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.keyboard_send))
                }
            }
        }
    }
}
