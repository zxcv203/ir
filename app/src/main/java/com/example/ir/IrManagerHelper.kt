package com.example.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Wraps Android's [ConsumerIrManager] and provides pure conversion/validation utilities
 * for Raw microsecond patterns, Pronto Hex strings, and NEC/NECext hex codes.
 *
 * Devices without an IR emitter safely report [hasIrEmitter] = false and transmit calls
 * return [IrTransmissionResult.Sent] with `simulated = true` so the UI remains fully testable.
 */
class IrManagerHelper(context: Context) {

    private val consumerIrManager: ConsumerIrManager? =
        context.applicationContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    /**
     * Returns true when the device reports a physical consumer IR emitter.
     */
    fun hasIrEmitter(): Boolean {
        return runCatching { consumerIrManager?.hasIrEmitter() == true }.getOrDefault(false)
    }

    /**
     * Returns supported carrier frequency ranges as a compact human-readable label,
     * e.g. "30–56 kHz", or null when unavailable.
     */
    fun carrierFrequencySummary(): String? {
        if (!hasIrEmitter()) return null
        val ranges = runCatching { consumerIrManager?.carrierFrequencies }.getOrNull()
        if (ranges.isNullOrEmpty()) return null
        val minKHz = ranges.minOf { it.minFrequency } / 1000
        val maxKHz = ranges.maxOf { it.maxFrequency } / 1000
        return "${minKHz}–${maxKHz} kHz"
    }

    /**
     * Transmits a raw IR burst/space pattern in microseconds at [frequencyHz].
     */
    fun transmitRaw(
        frequencyHz: Int,
        pattern: IntArray,
        label: String = "Raw Signal"
    ): IrTransmissionResult {
        if (frequencyHz !in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ) {
            return IrTransmissionResult.Error(
                buttonLabel = label,
                message = "Frequency must be between ${MIN_FREQUENCY_HZ / 1000} and ${MAX_FREQUENCY_HZ / 1000} kHz."
            )
        }
        if (pattern.size < 2) {
            return IrTransmissionResult.Error(
                buttonLabel = label,
                message = "Raw pattern requires at least 2 microsecond intervals."
            )
        }
        return sendPattern(
            label = label,
            format = IrFormat.RAW,
            raw = RawIrPattern(frequencyHz, pattern, "RAW")
        )
    }

    /**
     * Converts and transmits a Pronto Hex string (0000 modulated raw format).
     */
    fun transmitProntoHex(
        prontoHex: String,
        label: String = "Pronto Signal"
    ): IrTransmissionResult {
        val converted = convertProntoHex(prontoHex)
            .getOrElse { return IrTransmissionResult.Error(label, it.message ?: "Invalid Pronto Hex") }
        return sendPattern(label = label, format = IrFormat.PRONTO, raw = converted)
    }

    /**
     * Encodes and transmits an NEC or NECext hex command at 38 kHz.
     */
    fun transmitNec(
        addressHex: String,
        commandHex: String,
        extended: Boolean = false,
        label: String = "NEC Signal"
    ): IrTransmissionResult {
        val encoded = encodeNecHex(addressHex, commandHex, extended)
            .getOrElse { return IrTransmissionResult.Error(label, it.message ?: "Invalid NEC code") }
        return sendPattern(label = label, format = IrFormat.NEC, raw = encoded)
    }

    /**
     * High-level entry point invoked by the UI when any remote button is tapped.
     */
    fun transmitButton(
        label: String,
        format: IrFormat,
        frequencyHz: Int,
        payload: String
    ): IrTransmissionResult {
        val converted = convertPayloadToPattern(format, frequencyHz, payload)
            .getOrElse { return IrTransmissionResult.Error(label, it.message ?: "Invalid IR payload") }
        return sendPattern(label = label, format = format, raw = converted)
    }

    private fun sendPattern(
        label: String,
        format: IrFormat,
        raw: RawIrPattern
    ): IrTransmissionResult {
        val manager = consumerIrManager
        val emitterAvailable = hasIrEmitter()
        if (!emitterAvailable || manager == null) {
            return IrTransmissionResult.Sent(
                buttonLabel = label,
                format = format,
                protocolLabel = raw.protocolLabel,
                frequencyHz = raw.frequencyHz,
                pulseCount = raw.pattern.size,
                simulated = true
            )
        }
        return try {
            manager.transmit(raw.frequencyHz, raw.pattern)
            IrTransmissionResult.Sent(
                buttonLabel = label,
                format = format,
                protocolLabel = raw.protocolLabel,
                frequencyHz = raw.frequencyHz,
                pulseCount = raw.pattern.size,
                simulated = false
            )
        } catch (t: Throwable) {
            IrTransmissionResult.Error(
                buttonLabel = label,
                message = t.message ?: "IR transmission failed on hardware emitter."
            )
        }
    }

    companion object {
        const val DEFAULT_NEC_FREQUENCY_HZ = 38_000
        const val MIN_FREQUENCY_HZ = 15_000
        const val MAX_FREQUENCY_HZ = 60_000

        // Pronto carrier clock reference: 4,145,146 Hz (1 / 0.241246 µs)
        private const val PRONTO_CLOCK_HZ = 4_145_146.0

        // Standard NEC pulse timing constants in microseconds
        private const val NEC_HEADER_MARK_US = 9_000
        private const val NEC_HEADER_SPACE_US = 4_500
        private const val NEC_BIT_MARK_US = 562
        private const val NEC_ZERO_SPACE_US = 562
        private const val NEC_ONE_SPACE_US = 1_687
        private const val NEC_STOP_MARK_US = 562
        private const val NEC_TRAILING_SPACE_US = 40_000

        /**
         * Validates and previews a serialized button payload without touching hardware.
         */
        fun validateAndPreview(
            format: IrFormat,
            frequencyHz: Int,
            payload: String
        ): IrValidationState {
            if (payload.isBlank()) return IrValidationState.Empty
            return convertPayloadToPattern(format, frequencyHz, payload).fold(
                onSuccess = { raw ->
                    val durationMs = raw.pattern.sumOf { it.toLong() } / 1000.0
                    IrValidationState.Valid(
                        frequencyHz = raw.frequencyHz,
                        pulseCount = raw.pattern.size,
                        protocolLabel = raw.protocolLabel,
                        totalDurationMs = durationMs
                    )
                },
                onFailure = { error ->
                    IrValidationState.Invalid(error.message ?: "Unable to parse IR payload.")
                }
            )
        }

        /**
         * Converts any stored button payload string into a transmittable [RawIrPattern].
         */
        fun convertPayloadToPattern(
            format: IrFormat,
            frequencyHz: Int,
            payload: String
        ): Result<RawIrPattern> {
            return when (format) {
                IrFormat.RAW -> parseRawPayload(frequencyHz, payload)
                IrFormat.PRONTO -> convertProntoHex(payload)
                IrFormat.NEC -> parseNecPayload(payload)
            }
        }

        /**
         * Parses a Raw pattern string containing space- or comma-separated microsecond durations.
         * Supports an optional leading `freq:38000;` prefix when embedded.
         */
        fun parseRawPayload(defaultFrequencyHz: Int, payload: String): Result<RawIrPattern> = runCatching {
            var freq = defaultFrequencyHz.takeIf { it > 0 } ?: DEFAULT_NEC_FREQUENCY_HZ
            var body = payload.trim()
            if (body.startsWith("freq:", ignoreCase = true)) {
                val parts = body.split(";", limit = 2)
                if (parts.size == 2) {
                    freq = parts[0].substringAfter(":").trim().toIntOrNull()
                        ?: error("Invalid frequency header.")
                    body = parts[1].trim()
                }
            }
            require(freq in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ) {
                "Carrier frequency $freq Hz is outside supported range (${MIN_FREQUENCY_HZ / 1000}–${MAX_FREQUENCY_HZ / 1000} kHz)."
            }
            val tokens = body
                .split(Regex("[\\s,;]+"))
                .filter { it.isNotBlank() }
            require(tokens.size >= 2) {
                "Enter at least 2 microsecond timing values (e.g. 9000 4500 560 560)."
            }
            val timings = tokens.map { token ->
                val value = token.toIntOrNull()
                    ?: error("Invalid raw timing value '$token'. Use integer microseconds.")
                val positive = abs(value)
                require(positive in 1..200_000) {
                    "Timing value $positive µs is out of realistic IR range."
                }
                positive
            }.toIntArray()
            RawIrPattern(frequencyHz = freq, pattern = timings, protocolLabel = "RAW")
        }

        /**
         * Converts a standard Pronto Hex string (format code `0000`) to carrier Hz and
         * microsecond pulse/space [IntArray] suitable for [ConsumerIrManager.transmit].
         */
        fun convertProntoHex(prontoHex: String): Result<RawIrPattern> = runCatching {
            val tokens = prontoHex
                .trim()
                .split(Regex("[\\s,]+"))
                .filter { it.isNotBlank() }
            require(tokens.size >= 6) {
                "Pronto Hex must contain at least 6 4-digit hex words."
            }
            val words = tokens.map { token ->
                val cleaned = token.removePrefix("0x").removePrefix("0X")
                require(cleaned.length in 1..4) {
                    "Invalid Pronto word '$token'. Expected 4-digit hex values."
                }
                cleaned.toIntOrNull(16)
                    ?: error("Invalid hex word '$token' in Pronto string.")
            }
            require(words[0] == 0x0000) {
                "Only learned/raw Pronto Hex starting with 0000 is supported (got %04X).".format(words[0])
            }
            val divider = words[1]
            require(divider > 0) { "Pronto frequency divider cannot be 0000." }

            val frequencyHz = (PRONTO_CLOCK_HZ / divider).roundToInt()
            require(frequencyHz in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ) {
                "Decoded Pronto frequency ($frequencyHz Hz) is outside supported range."
            }

            val introPairs = words[2]
            val repeatPairs = words[3]
            val totalPairs = introPairs + repeatPairs
            require(totalPairs > 0) { "Pronto Hex contains no burst pairs." }

            val expectedWords = 4 + (totalPairs * 2)
            require(words.size >= expectedWords) {
                "Pronto Hex is truncated: expected $expectedWords words, found ${words.size}."
            }

            val cycleMicros = 1_000_000.0 / frequencyHz
            // Prefer intro burst sequence; fall back to repeat sequence if intro is empty.
            val startIndex = if (introPairs > 0) 4 else 4 + introPairs * 2
            val pairCount = if (introPairs > 0) introPairs else repeatPairs
            val pattern = IntArray(pairCount * 2) { index ->
                val cycles = words[startIndex + index]
                (cycles * cycleMicros).roundToInt().coerceAtLeast(1)
            }

            RawIrPattern(
                frequencyHz = frequencyHz,
                pattern = pattern,
                protocolLabel = "PRONTO"
            )
        }

        /**
         * Parses a stored NEC payload string formatted as:
         * - `04:08` or `0x04 0x08` or `04,08` (standard 8-bit address & command)
         * - `addr:04,cmd:08` or `NECext:0707:02FD`
         * - Flipper 4-byte format: `04 00 00 00 | 08 00 00 00`
         */
        fun parseNecPayload(payload: String): Result<RawIrPattern> = runCatching {
            val cleaned = payload.trim()
            val extended = cleaned.startsWith("NECext", ignoreCase = true)
            val body = cleaned
                .removePrefix("NECext:")
                .removePrefix("necext:")
                .removePrefix("NEC:")
                .removePrefix("nec:")
                .trim()

            // Support Flipper-style "04 00 00 00 | 08 00 00 00"
            if (body.contains("|")) {
                val sides = body.split("|", limit = 2).map { it.trim() }
                val addrBytes = parseHexBytes(sides[0])
                val cmdBytes = parseHexBytes(sides[1])
                require(addrBytes.isNotEmpty() && cmdBytes.isNotEmpty()) {
                    "Provide valid hex bytes for both address and command."
                }
                return@runCatching if (extended || addrBytes.size >= 2 && (addrBytes.getOrNull(1) ?: 0) != 0 &&
                    ((addrBytes[0] xor (addrBytes.getOrNull(1) ?: 0)) and 0xFF) != 0xFF
                ) {
                    val addr16 = (addrBytes[0] and 0xFF) or ((addrBytes.getOrElse(1) { 0 } and 0xFF) shl 8)
                    val cmd16 = (cmdBytes[0] and 0xFF) or ((cmdBytes.getOrElse(1) { 0 } and 0xFF) shl 8)
                    encodeNecPattern(addr16, cmd16, extended = true)
                } else {
                    encodeNecPattern(addrBytes[0] and 0xFF, cmdBytes[0] and 0xFF, extended = false)
                }
            }

            // Support "addr:04,cmd:08" key/value form
            val kvMatch = Regex(
                "addr(?:ess)?\\s*[:=]\\s*(?:0x)?([0-9a-fA-F]+)\\s*[,;\\s]+cmd(?:command)?\\s*[:=]\\s*(?:0x)?([0-9a-fA-F]+)",
                RegexOption.IGNORE_CASE
            ).find(body)
            if (kvMatch != null) {
                val addrHex = kvMatch.groupValues[1]
                val cmdHex = kvMatch.groupValues[2]
                return@runCatching encodeNecHex(
                    addrHex,
                    cmdHex,
                    extended || addrHex.length > 2 || cmdHex.length > 2
                ).getOrThrow()
            }

            // Standard pair: "04:08", "0x04 0x08", "04, 08"
            val parts = body.split(Regex("[:;,\\s]+")).filter { it.isNotBlank() }
            require(parts.size == 2) {
                "Enter NEC address and command as hex pair (e.g. 04:08 or 0x07 0x02)."
            }
            val addrClean = parts[0].removePrefix("0x").removePrefix("0X")
            val cmdClean = parts[1].removePrefix("0x").removePrefix("0X")
            encodeNecHex(
                addressHex = addrClean,
                commandHex = cmdClean,
                extended = extended || addrClean.length > 2 || cmdClean.length > 2
            ).getOrThrow()
        }

        /**
         * Encodes hex string address & command values into a 38 kHz NEC or NECext pattern.
         */
        fun encodeNecHex(
            addressHex: String,
            commandHex: String,
            extended: Boolean = false
        ): Result<RawIrPattern> = runCatching {
            val cleanAddr = addressHex.trim().removePrefix("0x").removePrefix("0X").replace(" ", "")
            val cleanCmd = commandHex.trim().removePrefix("0x").removePrefix("0X").replace(" ", "")
            require(cleanAddr.isNotEmpty() && cleanCmd.isNotEmpty()) {
                "Both NEC address and command hex values are required."
            }
            val addr = cleanAddr.toIntOrNull(16)
                ?: error("Invalid NEC address hex '$addressHex'.")
            val cmd = cleanCmd.toIntOrNull(16)
                ?: error("Invalid NEC command hex '$commandHex'.")
            if (!extended) {
                require(addr in 0..0xFF && cmd in 0..0xFF) {
                    "Standard NEC uses 8-bit hex values (00–FF). Use 4-digit hex for NECext."
                }
            } else {
                require(addr in 0..0xFFFF && cmd in 0..0xFFFF) {
                    "NECext uses 16-bit hex values (0000–FFFF)."
                }
            }
            encodeNecPattern(addr, cmd, extended)
        }

        /**
         * Builds the 38 kHz NEC mark/space microsecond [IntArray] (LSB-first per NEC spec).
         * Standard NEC sends: [addr, ~addr, cmd, ~cmd].
         * NECext sends: [addrLow, addrHigh, cmdLow, cmdHigh].
         */
        fun encodeNecPattern(
            address: Int,
            command: Int,
            extended: Boolean = false
        ): RawIrPattern {
            val bytes = if (extended) {
                intArrayOf(
                    address and 0xFF,
                    (address ushr 8) and 0xFF,
                    command and 0xFF,
                    (command ushr 8) and 0xFF
                )
            } else {
                val a = address and 0xFF
                val c = command and 0xFF
                intArrayOf(a, a.inv() and 0xFF, c, c.inv() and 0xFF)
            }

            val pattern = IntArray(2 + 32 * 2 + 2)
            var idx = 0
            pattern[idx++] = NEC_HEADER_MARK_US
            pattern[idx++] = NEC_HEADER_SPACE_US

            for (byte in bytes) {
                for (bit in 0 until 8) {
                    val isOne = ((byte ushr bit) and 1) == 1
                    pattern[idx++] = NEC_BIT_MARK_US
                    pattern[idx++] = if (isOne) NEC_ONE_SPACE_US else NEC_ZERO_SPACE_US
                }
            }

            pattern[idx++] = NEC_STOP_MARK_US
            pattern[idx] = NEC_TRAILING_SPACE_US

            return RawIrPattern(
                frequencyHz = DEFAULT_NEC_FREQUENCY_HZ,
                pattern = pattern,
                protocolLabel = if (extended) "NECext" else "NEC"
            )
        }

        private fun parseHexBytes(spaceSeparatedHex: String): List<Int> {
            return spaceSeparatedHex
                .trim()
                .split(Regex("[\\s,]+"))
                .filter { it.isNotBlank() }
                .map { token ->
                    token.removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                        ?: error("Invalid hex byte '$token'.")
                }
        }
    }
}
