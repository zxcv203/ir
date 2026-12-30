package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.SettingsInputHdmi
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ir.DeviceType

fun deviceTypeIcon(type: DeviceType): ImageVector {
    return when (type) {
        DeviceType.TV -> Icons.Rounded.Tv
        DeviceType.AC -> Icons.Rounded.AcUnit
        DeviceType.RECEIVER -> Icons.Rounded.SpeakerGroup
    }
}

fun buttonIcon(iconKey: String): ImageVector {
    return when (iconKey.lowercase()) {
        "power" -> Icons.Rounded.PowerSettingsNew
        "volume_off" -> Icons.AutoMirrored.Rounded.VolumeOff
        "volume_up" -> Icons.AutoMirrored.Rounded.VolumeUp
        "volume_down" -> Icons.AutoMirrored.Rounded.VolumeDown
        "arrow_up", "chevron_up" -> Icons.Rounded.KeyboardArrowUp
        "arrow_down", "chevron_down" -> Icons.Rounded.KeyboardArrowDown
        "chevron_left" -> Icons.Rounded.KeyboardArrowLeft
        "chevron_right" -> Icons.Rounded.KeyboardArrowRight
        "home" -> Icons.Rounded.Home
        "back" -> Icons.AutoMirrored.Rounded.ArrowBack
        "menu" -> Icons.Rounded.Menu
        "input" -> Icons.Rounded.Input
        "fan" -> Icons.Rounded.Air
        "swing" -> Icons.Rounded.SwapVert
        "mode" -> Icons.Rounded.Tune
        "sleep" -> Icons.Rounded.Bedtime
        "bolt" -> Icons.Rounded.Bolt
        "thermostat_up", "thermostat_down" -> Icons.Rounded.Thermostat
        "hdmi" -> Icons.Rounded.SettingsInputHdmi
        "bluetooth" -> Icons.Rounded.Bluetooth
        "graphic_eq" -> Icons.Rounded.GraphicEq
        "surround" -> Icons.Rounded.SurroundSound
        "cable" -> Icons.Rounded.Cable
        else -> Icons.Rounded.RadioButtonChecked
    }
}
