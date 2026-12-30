package com.example.transport

import com.example.data.RemoteButtonEntity
import com.example.data.RemoteDeviceEntity
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import kotlinx.coroutines.flow.StateFlow

/**
 * Physical or network transport used by a saved remote profile and its buttons.
 */
enum class ConnectionType(val badgeLabel: String, val displayName: String) {
    IR("IR", "IR Blaster"),
    WIFI("Wi-Fi", "Wi-Fi Smart TV"),
    BLUETOOTH_HID("BT", "Bluetooth Remote");

    companion object {
        fun fromString(value: String?): ConnectionType {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IR
        }
    }
}

/**
 * Supported LAN Smart TV protocols.
 */
enum class WifiTvBrand(val displayName: String, val defaultPort: Int) {
    SAMSUNG("Samsung", 8002),
    LG_WEBOS("LG webOS", 3000),
    ROKU("Roku", 8060);

    companion object {
        fun fromString(value: String?): WifiTvBrand {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SAMSUNG
        }
    }
}

/**
 * Live connection lifecycle state emitted by each transport engine.
 */
sealed class TransportConnectionState {
    data object Idle : TransportConnectionState()
    data class Connecting(val label: String) : TransportConnectionState()
    data class PairingRequired(val prompt: String) : TransportConnectionState()
    data class Connected(val label: String) : TransportConnectionState()
    data class Disconnected(val reason: String? = null) : TransportConnectionState()
    data class Unavailable(val reason: String) : TransportConnectionState()
}

/**
 * Smart TV discovered on the local Wi-Fi network via SSDP or mDNS (`NsdManager`).
 */
data class DiscoveredWifiDevice(
    val ip: String,
    val port: Int,
    val name: String,
    val brand: WifiTvBrand,
    val source: String // "SSDP" or "mDNS"
)

/**
 * Paired Bluetooth host device eligible for HID remote control.
 */
data class BluetoothBondedDevice(
    val name: String,
    val address: String,
    val isConnected: Boolean = false
)

/**
 * Outcome emitted after attempting to send a button or text command over any transport.
 */
sealed class TransportSendResult {
    data class Sent(
        val buttonLabel: String,
        val connectionType: ConnectionType,
        val detail: String,
        val simulated: Boolean = false,
        val frequencyHz: Int = 0,
        val pulseCount: Int = 0
    ) : TransportSendResult()

    data class Error(
        val buttonLabel: String,
        val connectionType: ConnectionType,
        val message: String
    ) : TransportSendResult()
}

/**
 * Unified interface implemented by the IR, Wi-Fi (LAN), and Bluetooth HID engines.
 */
interface RemoteTransport {
    val connectionType: ConnectionType
    val connectionStates: StateFlow<Map<Long, TransportConnectionState>>

    suspend fun connect(device: RemoteDeviceEntity): Result<Unit>
    suspend fun disconnect(device: RemoteDeviceEntity)
    suspend fun sendButton(device: RemoteDeviceEntity, button: RemoteButtonEntity): TransportSendResult
    suspend fun sendText(device: RemoteDeviceEntity, text: String): TransportSendResult
}

/**
 * Canonical cross-transport command keys mapped by Wi-Fi TVs and Bluetooth HID.
 */
object RemoteCommandKeys {
    const val POWER = "POWER"
    const val MUTE = "MUTE"
    const val VOL_UP = "VOL_UP"
    const val VOL_DOWN = "VOL_DOWN"
    const val CH_UP = "CH_UP"
    const val CH_DOWN = "CH_DOWN"
    const val DPAD_UP = "DPAD_UP"
    const val DPAD_DOWN = "DPAD_DOWN"
    const val DPAD_LEFT = "DPAD_LEFT"
    const val DPAD_RIGHT = "DPAD_RIGHT"
    const val DPAD_OK = "DPAD_OK"
    const val HOME = "HOME"
    const val BACK = "BACK"
    const val MENU = "MENU"
    const val SOURCE = "SOURCE"
    const val PLAY_PAUSE = "PLAY_PAUSE"
    const val STOP = "STOP"
    const val NEXT = "NEXT"
    const val PREV = "PREV"
    const val REWIND = "REWIND"
    const val FAST_FWD = "FAST_FWD"
    const val ENTER = "ENTER"
    const val BACKSPACE = "BACKSPACE"
    const val DASH = "DASH"
    const val DIGIT_0 = "DIGIT_0"
    const val DIGIT_1 = "DIGIT_1"
    const val DIGIT_2 = "DIGIT_2"
    const val DIGIT_3 = "DIGIT_3"
    const val DIGIT_4 = "DIGIT_4"
    const val DIGIT_5 = "DIGIT_5"
    const val DIGIT_6 = "DIGIT_6"
    const val DIGIT_7 = "DIGIT_7"
    const val DIGIT_8 = "DIGIT_8"
    const val DIGIT_9 = "DIGIT_9"
    const val APP_NETFLIX = "APP_NETFLIX"
    const val APP_YOUTUBE = "APP_YOUTUBE"
    const val APP_PRIME = "APP_PRIME"
    const val APP_SPOTIFY = "APP_SPOTIFY"
    const val APP_HDMI_1 = "APP_HDMI_1"
    const val APP_HDMI_2 = "APP_HDMI_2"

    val ROOM_PRESETS = listOf("Living Room", "Bedroom", "Office", "Kitchen")

    /**
     * Resolves a canonical command key from either `button.commandKey` or fuzzy label/section fallback.
     */
    fun resolve(button: RemoteButtonEntity): String {
        val explicit = button.commandKey?.trim()?.uppercase()
        if (!explicit.isNullOrBlank()) return explicit
        val lower = button.label.lowercase().trim()
        return when {
            button.buttonSection == ButtonSection.POWER || lower.contains("power") -> POWER
            button.buttonSection == ButtonSection.MUTE || lower.contains("mute") -> MUTE
            button.buttonSection == ButtonSection.VOLUME_UP || lower == "vol +" || lower.contains("vol+") -> VOL_UP
            button.buttonSection == ButtonSection.VOLUME_DOWN || lower == "vol -" || lower == "vol –" || lower.contains("vol-") -> VOL_DOWN
            button.buttonSection == ButtonSection.CHANNEL_UP || lower == "ch +" || lower.contains("ch+") -> CH_UP
            button.buttonSection == ButtonSection.CHANNEL_DOWN || lower == "ch -" || lower == "ch –" || lower.contains("ch-") -> CH_DOWN
            button.buttonSection == ButtonSection.DPAD_UP || lower == "up" -> DPAD_UP
            button.buttonSection == ButtonSection.DPAD_DOWN || lower == "down" -> DPAD_DOWN
            button.buttonSection == ButtonSection.DPAD_LEFT || lower == "left" -> DPAD_LEFT
            button.buttonSection == ButtonSection.DPAD_RIGHT || lower == "right" -> DPAD_RIGHT
            button.buttonSection == ButtonSection.DPAD_OK || lower == "ok" || lower == "select" -> DPAD_OK
            lower.contains("home") -> HOME
            lower.contains("back") || lower.contains("return") -> BACK
            lower.contains("menu") || lower.contains("info") -> MENU
            lower.contains("source") || lower.contains("input") -> SOURCE
            lower.contains("play") || lower.contains("pause") -> PLAY_PAUSE
            lower.contains("stop") -> STOP
            lower.contains("next") -> NEXT
            lower.contains("prev") -> PREV
            lower.contains("rew") -> REWIND
            lower.contains("fast") || lower.contains("fwd") -> FAST_FWD
            lower == "enter" -> ENTER
            lower == "backspace" -> BACKSPACE
            lower == "dash" -> DASH
            lower.length == 1 && lower[0] in '0'..'9' -> "DIGIT_${lower[0]}"
            else -> button.label.uppercase().replace(" ", "_")
        }
    }

    /**
     * Generates a complete ready-to-use set of buttons for newly added Wi-Fi or Bluetooth remotes.
     */
    fun starterButtonsFor(
        connectionType: ConnectionType,
        deviceType: DeviceType = DeviceType.TV
    ): List<RemoteButtonEntity> {
        val entries = listOf(
            Triple("Power", ButtonSection.POWER, "power") to POWER,
            Triple("Mute", ButtonSection.MUTE, "volume_off") to MUTE,
            Triple("Vol +", ButtonSection.VOLUME_UP, "volume_up") to VOL_UP,
            Triple("Vol -", ButtonSection.VOLUME_DOWN, "volume_down") to VOL_DOWN,
            Triple("Ch +", ButtonSection.CHANNEL_UP, "arrow_up") to CH_UP,
            Triple("Ch -", ButtonSection.CHANNEL_DOWN, "arrow_down") to CH_DOWN,
            Triple("Up", ButtonSection.DPAD_UP, "arrow_up") to DPAD_UP,
            Triple("Down", ButtonSection.DPAD_DOWN, "arrow_down") to DPAD_DOWN,
            Triple("Left", ButtonSection.DPAD_LEFT, "arrow_left") to DPAD_LEFT,
            Triple("Right", ButtonSection.DPAD_RIGHT, "arrow_right") to DPAD_RIGHT,
            Triple("OK", ButtonSection.DPAD_OK, "ok") to DPAD_OK,
            Triple("Home", ButtonSection.UTILITY, "home") to HOME,
            Triple("Back", ButtonSection.UTILITY, "back") to BACK,
            Triple("Menu", ButtonSection.UTILITY, "menu") to MENU,
            Triple("Source", ButtonSection.UTILITY, "input") to SOURCE
        )
        return entries.mapIndexed { idx, (meta, cmdKey) ->
            RemoteButtonEntity(
                deviceId = 0L,
                label = meta.first,
                section = meta.second.name,
                iconKey = meta.third,
                format = IrFormat.NEC.name,
                frequencyHz = 0,
                payload = cmdKey,
                sortOrder = idx,
                connectionType = connectionType.name,
                commandKey = cmdKey
            )
        }
    }
}
