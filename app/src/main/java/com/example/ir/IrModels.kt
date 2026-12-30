package com.example.ir

/**
 * Supported IR remote device categories.
 */
enum class DeviceType(val displayName: String) {
    TV("TV"),
    AC("AC"),
    RECEIVER("Receiver");

    companion object {
        fun fromString(value: String?): DeviceType {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: TV
        }
    }
}

/**
 * Supported IR signal payload encodings.
 */
enum class IrFormat(val displayName: String) {
    NEC("NEC"),
    PRONTO("Pronto Hex"),
    RAW("Raw");

    companion object {
        fun fromString(value: String?): IrFormat {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: NEC
        }
    }
}

/**
 * Layout slot/role used by the Remote Control deck to arrange buttons cleanly.
 */
enum class ButtonSection {
    POWER,
    MUTE,
    VOLUME_UP,
    VOLUME_DOWN,
    CHANNEL_UP,
    CHANNEL_DOWN,
    DPAD_UP,
    DPAD_DOWN,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_OK,
    UTILITY,
    TEMP_UP,
    TEMP_DOWN,
    AC_CONTROL,
    INPUT,
    CUSTOM;

    companion object {
        fun fromString(value: String?): ButtonSection {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: CUSTOM
        }
    }
}

/**
 * Raw carrier frequency and alternating mark/space timings in microseconds.
 */
data class RawIrPattern(
    val frequencyHz: Int,
    val pattern: IntArray,
    val protocolLabel: String = "RAW"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawIrPattern) return false
        return frequencyHz == other.frequencyHz &&
            protocolLabel == other.protocolLabel &&
            pattern.contentEquals(other.pattern)
    }

    override fun hashCode(): Int {
        var result = frequencyHz
        result = 31 * result + pattern.contentHashCode()
        result = 31 * result + protocolLabel.hashCode()
        return result
    }
}

/**
 * Result returned after attempting to transmit (or simulate) a button press.
 */
sealed class IrTransmissionResult {
    data class Sent(
        val buttonLabel: String,
        val format: IrFormat,
        val protocolLabel: String,
        val frequencyHz: Int,
        val pulseCount: Int,
        val simulated: Boolean,
        val timestampMs: Long = System.currentTimeMillis()
    ) : IrTransmissionResult()

    data class Error(
        val buttonLabel: String,
        val message: String,
        val timestampMs: Long = System.currentTimeMillis()
    ) : IrTransmissionResult()
}

/**
 * Validated summary shown live while entering a custom button code.
 */
sealed class IrValidationState {
    data object Empty : IrValidationState()
    data class Valid(
        val frequencyHz: Int,
        val pulseCount: Int,
        val protocolLabel: String,
        val totalDurationMs: Double
    ) : IrValidationState()

    data class Invalid(val error: String) : IrValidationState()
}

/**
 * Parsed button entry extracted from a Flipper-IRDB `.ir` file.
 */
data class ParsedFlipperButton(
    val name: String,
    val section: ButtonSection,
    val iconKey: String,
    val format: IrFormat,
    val frequencyHz: Int,
    val payload: String,
    val protocolDetail: String,
    val selected: Boolean = true
)

/**
 * Result of parsing an entire Flipper-IRDB `.ir` text payload.
 */
data class FlipperParseResult(
    val suggestedName: String,
    val suggestedBrand: String,
    val suggestedType: DeviceType,
    val buttons: List<ParsedFlipperButton>,
    val skippedCount: Int,
    val warnings: List<String> = emptyList()
)
