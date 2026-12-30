package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.ir.IrTransmissionResult
import com.example.ui.AcDisplayState
import com.example.ui.components.FormatBadge
import com.example.ui.components.HardwareKeyButton
import com.example.ui.components.IrLedPulseIndicator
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
    MEDIA
}

@Composable
fun RemoteScreen(
    remote: RemoteWithButtons,
    hasEmitter: Boolean,
    pulseSequenceId: Long,
    lastTransmission: IrTransmissionResult?,
    acDisplayState: AcDisplayState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onPressButton: (RemoteButtonEntity) -> Unit,
    onOpenAddButton: () -> Unit,
    onDeleteButton: (RemoteButtonEntity) -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editCustomMode by remember(remote.device.id) { mutableStateOf(false) }
    var deckMode by remember(remote.device.id) { mutableStateOf(DeckMode.MAIN) }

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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ChassisGlow, ChassisBlack, ChassisBlack)
                )
            )
    ) {
        // Top hardware bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                Text(
                    text = remote.device.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${remote.device.brand} • ${remote.device.type.displayName} • ${remote.buttons.size} keys",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IrLedPulseIndicator(
                pulseSequenceId = pulseSequenceId,
                hasEmitter = hasEmitter,
                modifier = Modifier.padding(end = 2.dp)
            )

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

            IconButton(
                onClick = onOpenAddButton,
                modifier = Modifier.testTag("add_custom_button_icon")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.action_add_button),
                    tint = AmberGlow
                )
            }
        }

        // Deck mode switcher: Main | 0-9 | Media
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckModeChip(
                label = stringResource(R.string.deck_main),
                selected = deckMode == DeckMode.MAIN,
                onClick = { deckMode = DeckMode.MAIN },
                modifier = Modifier.weight(1f)
            )
            DeckModeChip(
                label = stringResource(R.string.deck_numpad),
                selected = deckMode == DeckMode.NUMPAD,
                onClick = { deckMode = DeckMode.NUMPAD },
                modifier = Modifier.weight(1f)
            )
            DeckModeChip(
                label = stringResource(R.string.deck_media),
                selected = deckMode == DeckMode.MEDIA,
                onClick = { deckMode = DeckMode.MEDIA },
                modifier = Modifier.weight(1f)
            )
        }

        // Scrollable remote deck constrained cleanly for tablets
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
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 10.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    when (deckMode) {
                        DeckMode.MAIN -> {
                            val remaining = when (remote.device.type) {
                                DeviceType.TV -> TvRemoteDeck(
                                    buttons = remote.sortedButtons,
                                    onPress = onPressButton
                                )
                                DeviceType.AC -> AcRemoteDeck(
                                    buttons = remote.sortedButtons,
                                    displayState = acDisplayState,
                                    onPress = onPressButton
                                )
                                DeviceType.RECEIVER -> ReceiverRemoteDeck(
                                    buttons = remote.sortedButtons,
                                    onPress = onPressButton
                                )
                            }
                            if (remaining.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(22.dp))
                                CustomButtonsSection(
                                    buttons = remaining,
                                    editMode = editCustomMode,
                                    onToggleEdit = { editCustomMode = !editCustomMode },
                                    onPress = onPressButton,
                                    onDelete = onDeleteButton
                                )
                            }
                        }
                        DeckMode.NUMPAD -> {
                            NumpadDeck(
                                deviceId = remote.device.id,
                                buttons = remote.sortedButtons,
                                onPress = onPressButton
                            )
                        }
                        DeckMode.MEDIA -> {
                            MediaPlaybackDeck(
                                deviceId = remote.device.id,
                                buttons = remote.sortedButtons,
                                onPress = onPressButton
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = onOpenAddButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("add_custom_button_cta"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberMuted,
                            contentColor = AmberGlow
                        ),
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_add_button),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Bottom monospace signal telemetry bar
        SignalTelemetryBar(
            lastTransmission = lastTransmission,
            hasEmitter = hasEmitter
        )
    }
}

@Composable
private fun DeckModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AmberMuted else DeckSurface,
        border = BorderStroke(1.dp, if (selected) AmberPrimary else HardwareBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) AmberGlow else InkSecondary
            )
        }
    }
}

@Composable
private fun CustomButtonsSection(
    buttons: List<RemoteButtonEntity>,
    editMode: Boolean,
    onToggleEdit: () -> Unit,
    onPress: (RemoteButtonEntity) -> Unit,
    onDelete: (RemoteButtonEntity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CUSTOM & IMPORTED KEYS",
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

        val rows = buttons.chunked(2)
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (btn in row) {
                    Box(modifier = Modifier.weight(1f)) {
                        HardwareKeyButton(
                            label = btn.label,
                            subLabel = "${btn.irFormat.name} • ${btn.frequencyHz / 1000} kHz",
                            height = 68.dp,
                            shape = RoundedCornerShape(16.dp),
                            onClick = { onPress(btn) },
                            modifier = Modifier.fillMaxWidth()
                        )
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
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove ${btn.label}",
                                        tint = AmberInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        } else {
                            FormatBadge(
                                format = btn.irFormat,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                            )
                        }
                    }
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SignalTelemetryBar(
    lastTransmission: IrTransmissionResult?,
    hasEmitter: Boolean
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
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Sensors,
                contentDescription = null,
                tint = when (lastTransmission) {
                    is IrTransmissionResult.Error -> PowerCrimsonBright
                    is IrTransmissionResult.Sent -> if (lastTransmission.simulated) AmberGlow else StatusEmerald
                    null -> InkTertiary
                },
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                val primaryText = when (lastTransmission) {
                    null -> stringResource(R.string.last_signal_idle)
                    is IrTransmissionResult.Sent -> {
                        val mode = if (lastTransmission.simulated) "SIM" else "TX"
                        "$mode • ${lastTransmission.buttonLabel.uppercase()} (${lastTransmission.protocolLabel})"
                    }
                    is IrTransmissionResult.Error -> "ERR • ${lastTransmission.buttonLabel}"
                }
                val secondaryText = when (lastTransmission) {
                    null -> if (hasEmitter) "Hold Vol/Ch to repeat" else "Preview mode active • Hold Vol/Ch to repeat"
                    is IrTransmissionResult.Sent -> {
                        val kHz = "%.1f kHz".format(lastTransmission.frequencyHz / 1000.0)
                        "$kHz • ${lastTransmission.pulseCount} pulses"
                    }
                    is IrTransmissionResult.Error -> lastTransmission.message
                }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.labelMedium,
                    color = when (lastTransmission) {
                        is IrTransmissionResult.Error -> PowerCrimsonBright
                        is IrTransmissionResult.Sent -> InkPrimary
                        null -> InkSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!hasEmitter) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = AmberMuted
                ) {
                    Text(
                        text = "NO IR",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGlow,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
