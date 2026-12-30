package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.RemoteButtonEntity
import com.example.ir.ButtonSection
import com.example.ui.AcDisplayState
import com.example.ui.components.HardwareKeyButton
import com.example.ui.components.HardwareKeyVariant
import com.example.ui.components.buttonIcon
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.KeyCapHighlight
import com.example.ui.theme.KeyCapSurface
import com.example.ui.theme.StatusEmerald

/**
 * TV remote hardware layout: Power/Mute, Vol/Ch rockers, circular D-Pad, utility bar.
 * Returns the list of buttons not already placed in fixed deck slots so they render below.
 */
@Composable
fun tvRemoteDeck(
    buttons: List<RemoteButtonEntity>,
    onPress: (RemoteButtonEntity) -> Unit
): List<RemoteButtonEntity> {
    val usedIds = mutableSetOf<Long>()
    fun pick(section: ButtonSection): RemoteButtonEntity? =
        buttons.firstOrNull { it.buttonSection == section && it.id !in usedIds }
            ?.also { usedIds.add(it.id) }

    val power = pick(ButtonSection.POWER)
    val mute = pick(ButtonSection.MUTE)
    val volUp = pick(ButtonSection.VOLUME_UP)
    val volDown = pick(ButtonSection.VOLUME_DOWN)
    val chUp = pick(ButtonSection.CHANNEL_UP)
    val chDown = pick(ButtonSection.CHANNEL_DOWN)
    val dpadUp = pick(ButtonSection.DPAD_UP)
    val dpadDown = pick(ButtonSection.DPAD_DOWN)
    val dpadLeft = pick(ButtonSection.DPAD_LEFT)
    val dpadRight = pick(ButtonSection.DPAD_RIGHT)
    val dpadOk = pick(ButtonSection.DPAD_OK)
    val utilities = buttons.filter { it.buttonSection == ButtonSection.UTILITY && it.id !in usedIds }
        .onEach { usedIds.add(it.id) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Power + Mute row
        if (power != null || mute != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (power != null) {
                    HardwareKeyButton(
                        label = power.label,
                        icon = buttonIcon(power.iconKey),
                        variant = HardwareKeyVariant.POWER,
                        shape = RoundedCornerShape(22.dp),
                        height = 68.dp,
                        onClick = { onPress(power) },
                        tag = "btn_power",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (mute != null) {
                    HardwareKeyButton(
                        label = mute.label,
                        icon = buttonIcon(mute.iconKey),
                        shape = RoundedCornerShape(22.dp),
                        height = 68.dp,
                        onClick = { onPress(mute) },
                        tag = "btn_mute",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Vol + Ch Rocker Pillars
        if (volUp != null || volDown != null || chUp != null || chDown != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RockerPillar(
                    title = "VOL",
                    topButton = volUp,
                    bottomButton = volDown,
                    usePlusMinus = true,
                    onPress = onPress,
                    modifier = Modifier.weight(1f)
                )
                RockerPillar(
                    title = "CH",
                    topButton = chUp,
                    bottomButton = chDown,
                    usePlusMinus = false,
                    onPress = onPress,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Circular D-Pad cluster
        if (dpadUp != null || dpadDown != null || dpadLeft != null || dpadRight != null || dpadOk != null) {
            DPadCluster(
                up = dpadUp,
                down = dpadDown,
                left = dpadLeft,
                right = dpadRight,
                ok = dpadOk,
                onPress = onPress
            )
        }

        // Utility buttons (Home, Back, Menu, Source)
        if (utilities.isNotEmpty()) {
            ButtonGridSection(
                buttons = utilities,
                columns = 2,
                onPress = onPress
            )
        }
    }

    return buttons.filter { it.id !in usedIds }
}

/**
 * Air Conditioner remote hardware layout with digital amber readout strip.
 */
@Composable
fun acRemoteDeck(
    buttons: List<RemoteButtonEntity>,
    displayState: AcDisplayState,
    onPress: (RemoteButtonEntity) -> Unit
): List<RemoteButtonEntity> {
    val usedIds = mutableSetOf<Long>()
    fun pick(section: ButtonSection): RemoteButtonEntity? =
        buttons.firstOrNull { it.buttonSection == section && it.id !in usedIds }
            ?.also { usedIds.add(it.id) }

    val power = pick(ButtonSection.POWER)
    val tempUp = pick(ButtonSection.TEMP_UP)
    val tempDown = pick(ButtonSection.TEMP_DOWN)
    val controls = buttons.filter { it.buttonSection == ButtonSection.AC_CONTROL && it.id !in usedIds }
        .onEach { usedIds.add(it.id) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Digital OLED-style thermostat readout
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = ChassisBlack,
            border = BorderStroke(1.dp, if (displayState.powerOn) AmberPrimary.copy(alpha = 0.45f) else HardwareBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(ChassisBlack, AmberMuted.copy(alpha = if (displayState.powerOn) 0.25f else 0.05f), ChassisBlack)
                        )
                    )
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (displayState.powerOn) StatusEmerald else InkTertiary)
                        )
                        Text(
                            text = if (displayState.powerOn) "ACTIVE • ${displayState.modeLabel}" else "STANDBY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (displayState.powerOn) AmberGlow else InkTertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (displayState.powerOn) "${displayState.targetTempC}°C" else "--°C",
                        style = MaterialTheme.typography.displayLarge,
                        color = if (displayState.powerOn) InkPrimary else InkTertiary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "FAN SPEED",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkTertiary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DeckSurface,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Text(
                            text = displayState.fanLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberGlow,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Power + Temp controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (power != null) {
                HardwareKeyButton(
                    label = power.label,
                    icon = buttonIcon(power.iconKey),
                    variant = HardwareKeyVariant.POWER,
                    shape = RoundedCornerShape(22.dp),
                    height = 84.dp,
                    onClick = { onPress(power) },
                    tag = "btn_power",
                    modifier = Modifier.weight(1f)
                )
            }
            if (tempDown != null) {
                HardwareKeyButton(
                    label = "Temp –",
                    icon = Icons.Rounded.Remove,
                    shape = RoundedCornerShape(22.dp),
                    height = 84.dp,
                    onClick = { onPress(tempDown) },
                    tag = "btn_temp_down",
                    modifier = Modifier.weight(1f)
                )
            }
            if (tempUp != null) {
                HardwareKeyButton(
                    label = "Temp +",
                    icon = Icons.Rounded.Add,
                    variant = HardwareKeyVariant.AMBER,
                    shape = RoundedCornerShape(22.dp),
                    height = 84.dp,
                    onClick = { onPress(tempUp) },
                    tag = "btn_temp_up",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // AC Mode / Fan / Swing / Turbo / Sleep grid
        if (controls.isNotEmpty()) {
            ButtonGridSection(
                buttons = controls,
                columns = 2,
                onPress = onPress
            )
        }
    }

    return buttons.filter { it.id !in usedIds }
}

/**
 * AV Receiver remote hardware layout with master volume bar, input selector grid, and EQ strip.
 */
@Composable
fun receiverRemoteDeck(
    buttons: List<RemoteButtonEntity>,
    onPress: (RemoteButtonEntity) -> Unit
): List<RemoteButtonEntity> {
    val usedIds = mutableSetOf<Long>()
    fun pick(section: ButtonSection): RemoteButtonEntity? =
        buttons.firstOrNull { it.buttonSection == section && it.id !in usedIds }
            ?.also { usedIds.add(it.id) }

    val power = pick(ButtonSection.POWER)
    val mute = pick(ButtonSection.MUTE)
    val volUp = pick(ButtonSection.VOLUME_UP)
    val volDown = pick(ButtonSection.VOLUME_DOWN)
    val inputs = buttons.filter { it.buttonSection == ButtonSection.INPUT && it.id !in usedIds }
        .onEach { usedIds.add(it.id) }
    val utilities = buttons.filter { it.buttonSection == ButtonSection.UTILITY && it.id !in usedIds }
        .onEach { usedIds.add(it.id) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (power != null || mute != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (power != null) {
                    HardwareKeyButton(
                        label = power.label,
                        icon = buttonIcon(power.iconKey),
                        variant = HardwareKeyVariant.POWER,
                        shape = RoundedCornerShape(22.dp),
                        height = 68.dp,
                        onClick = { onPress(power) },
                        tag = "btn_power",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (mute != null) {
                    HardwareKeyButton(
                        label = mute.label,
                        icon = buttonIcon(mute.iconKey),
                        shape = RoundedCornerShape(22.dp),
                        height = 68.dp,
                        onClick = { onPress(mute) },
                        tag = "btn_mute",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (volDown != null || volUp != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "MASTER VOLUME",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkTertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        textAlign = TextAlign.Center
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (volDown != null) {
                            HardwareKeyButton(
                                label = "VOL –",
                                icon = Icons.Rounded.Remove,
                                shape = RoundedCornerShape(18.dp),
                                height = 72.dp,
                                onClick = { onPress(volDown) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (volUp != null) {
                            HardwareKeyButton(
                                label = "VOL +",
                                icon = Icons.Rounded.Add,
                                variant = HardwareKeyVariant.AMBER,
                                shape = RoundedCornerShape(18.dp),
                                height = 72.dp,
                                onClick = { onPress(volUp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (inputs.isNotEmpty()) {
            Text(
                text = "INPUT SELECT",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
            ButtonGridSection(
                buttons = inputs,
                columns = 2,
                onPress = onPress
            )
        }

        if (utilities.isNotEmpty()) {
            Text(
                text = "SOUND & TONE",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
            ButtonGridSection(
                buttons = utilities,
                columns = 3,
                onPress = onPress
            )
        }
    }

    return buttons.filter { it.id !in usedIds }
}

@Composable
private fun RockerPillar(
    title: String,
    topButton: RemoteButtonEntity?,
    bottomButton: RemoteButtonEntity?,
    usePlusMinus: Boolean,
    onPress: (RemoteButtonEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, HardwareBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (topButton != null) {
                HardwareKeyButton(
                    label = "",
                    subLabel = topButton.label,
                    icon = if (usePlusMinus) Icons.Rounded.Add else Icons.Rounded.KeyboardArrowUp,
                    shape = RoundedCornerShape(18.dp),
                    height = 58.dp,
                    onClick = { onPress(topButton) },
                    repeatOnHold = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary,
                modifier = Modifier.padding(vertical = 2.dp)
            )
            if (bottomButton != null) {
                HardwareKeyButton(
                    label = "",
                    subLabel = bottomButton.label,
                    icon = if (usePlusMinus) Icons.Rounded.Remove else Icons.Rounded.KeyboardArrowDown,
                    shape = RoundedCornerShape(18.dp),
                    height = 58.dp,
                    onClick = { onPress(bottomButton) },
                    repeatOnHold = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DPadCluster(
    up: RemoteButtonEntity?,
    down: RemoteButtonEntity?,
    left: RemoteButtonEntity?,
    right: RemoteButtonEntity?,
    ok: RemoteButtonEntity?,
    onPress: (RemoteButtonEntity) -> Unit
) {
    Surface(
        modifier = Modifier.size(216.dp),
        shape = CircleShape,
        color = DeckSurface,
        border = BorderStroke(1.dp, HardwareBorder)
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.radialGradient(
                        listOf(DeckSurfaceHigh, DeckSurface, ChassisBlack.copy(alpha = 0.7f))
                    )
                )
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (up != null) {
                DPadArrowCap(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = up.label,
                    onClick = { onPress(up) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(56.dp)
                )
            }
            if (down != null) {
                DPadArrowCap(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = down.label,
                    onClick = { onPress(down) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(56.dp)
                )
            }
            if (left != null) {
                DPadArrowCap(
                    icon = Icons.Rounded.KeyboardArrowLeft,
                    contentDescription = left.label,
                    onClick = { onPress(left) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(56.dp)
                )
            }
            if (right != null) {
                DPadArrowCap(
                    icon = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = right.label,
                    onClick = { onPress(right) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(56.dp)
                )
            }
            if (ok != null) {
                HardwareKeyButton(
                    label = "OK",
                    variant = HardwareKeyVariant.AMBER,
                    shape = CircleShape,
                    height = 74.dp,
                    onClick = { onPress(ok) },
                    tag = "btn_dpad_ok",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(74.dp)
                )
            }
        }
    }
}

@Composable
private fun DPadArrowCap(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(KeyCapSurface.copy(alpha = 0.7f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = InkPrimary,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun ButtonGridSection(
    buttons: List<RemoteButtonEntity>,
    columns: Int,
    onPress: (RemoteButtonEntity) -> Unit
) {
    val rows = buttons.chunked(columns)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (btn in row) {
                    HardwareKeyButton(
                        label = btn.label,
                        icon = buttonIcon(btn.iconKey),
                        height = 66.dp,
                        shape = RoundedCornerShape(16.dp),
                        onClick = { onPress(btn) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Tactile 0–9 numeric keypad matching imported digit keys or sending NEC digit fallback.
 */
@Composable
fun NumpadDeck(
    deviceId: Long,
    buttons: List<RemoteButtonEntity>,
    onPress: (RemoteButtonEntity) -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("Dash", "0", "Enter")
    )
    val baseAddress = buttons.firstOrNull { it.irFormat == com.example.ir.IrFormat.NEC }
        ?.payload?.substringBefore(":")?.takeIf { it.length == 2 } ?: "04"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                row.forEach { key ->
                    val matched = buttons.firstOrNull {
                        it.label.equals(key, ignoreCase = true) ||
                            it.label.equals("Num $key", ignoreCase = true) ||
                            it.label.equals("KEY_$key", ignoreCase = true)
                    }
                    val effective = matched ?: RemoteButtonEntity(
                        id = -key.hashCode().toLong(),
                        deviceId = deviceId,
                        label = key,
                        section = ButtonSection.CUSTOM.name,
                        iconKey = "radio",
                        format = com.example.ir.IrFormat.NEC.name,
                        frequencyHz = 38_000,
                        payload = "$baseAddress:${defaultDigitNecCmd(key)}",
                        commandKey = if (key.length == 1 && key[0] in '0'..'9') "DIGIT_$key" else key.uppercase()
                    )
                    HardwareKeyButton(
                        label = if (key == "Dash") "– / ." else key,
                        variant = if (key == "Enter") HardwareKeyVariant.AMBER else HardwareKeyVariant.DEFAULT,
                        shape = RoundedCornerShape(20.dp),
                        height = 68.dp,
                        onClick = { onPress(effective) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Dedicated media playback control pad (`Prev`, `Play/Pause`, `Next`, `Rew`, `Stop`, `FF`).
 */
@Composable
fun MediaPlaybackDeck(
    deviceId: Long,
    buttons: List<RemoteButtonEntity>,
    onPress: (RemoteButtonEntity) -> Unit
) {
    data class MediaSlot(val label: String, val aliases: List<String>, val necCmd: String, val amber: Boolean = false)
    val baseAddress = buttons.firstOrNull { it.irFormat == com.example.ir.IrFormat.NEC }
        ?.payload?.substringBefore(":")?.takeIf { it.length == 2 } ?: "04"

    val slots = listOf(
        MediaSlot("Prev", listOf("prev", "previous", "skip back"), "B8"),
        MediaSlot("Play / Pause", listOf("play", "pause", "play/pause"), "BA", amber = true),
        MediaSlot("Next", listOf("next", "skip forward"), "B9"),
        MediaSlot("Rewind", listOf("rew", "rewind"), "BB"),
        MediaSlot("Stop", listOf("stop"), "BC"),
        MediaSlot("Fast Fwd", listOf("ff", "fast forward", "fwd"), "BD")
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        slots.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { slot ->
                    val matched = buttons.firstOrNull { btn ->
                        val lower = btn.label.lowercase()
                        slot.aliases.any { lower.contains(it) }
                    }
                    val effective = matched ?: RemoteButtonEntity(
                        id = -slot.label.hashCode().toLong(),
                        deviceId = deviceId,
                        label = slot.label,
                        section = ButtonSection.CUSTOM.name,
                        iconKey = "radio",
                        format = com.example.ir.IrFormat.NEC.name,
                        frequencyHz = 38_000,
                        payload = "$baseAddress:${slot.necCmd}",
                        commandKey = when (slot.label) {
                            "Prev" -> "PREV"
                            "Play / Pause" -> "PLAY_PAUSE"
                            "Next" -> "NEXT"
                            "Rewind" -> "REWIND"
                            "Stop" -> "STOP"
                            "Fast Fwd" -> "FAST_FWD"
                            else -> null
                        }
                    )
                    HardwareKeyButton(
                        label = slot.label,
                        variant = if (slot.amber) HardwareKeyVariant.AMBER else HardwareKeyVariant.DEFAULT,
                        shape = RoundedCornerShape(18.dp),
                        height = 76.dp,
                        onClick = { onPress(effective) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun defaultDigitNecCmd(key: String): String = when (key) {
    "0" -> "10"
    "1" -> "11"
    "2" -> "12"
    "3" -> "13"
    "4" -> "14"
    "5" -> "15"
    "6" -> "16"
    "7" -> "17"
    "8" -> "18"
    "9" -> "19"
    "Dash" -> "1A"
    "Enter" -> "44"
    else -> "00"
}
