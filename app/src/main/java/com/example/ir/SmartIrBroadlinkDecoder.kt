package com.example.ir

import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Decodes Home Assistant **SmartIR** JSON files containing Broadlink Base64 IR commands
 * (`0x26` IR header, ~32.84 µs tick multiplier, `0x00` 2-byte big-endian escape).
 */
object SmartIrBroadlinkDecoder {

    private const val BROADLINK_IR_HEADER = 0x26
    private const val TICK_US = 32.84
    private const val DEFAULT_FREQ_HZ = 38_000

    /**
     * Decodes a single Broadlink Base64 command string into alternating microsecond intervals.
     */
    fun decodeBase64(base64String: String, frequencyHz: Int = DEFAULT_FREQ_HZ): Result<RawIrPattern> = runCatching {
        val cleaned = base64String.trim().replace("\n", "").replace("\r", "")
        require(cleaned.isNotEmpty()) { "Empty Broadlink Base64 code." }
        val bytes = try {
            android.util.Base64.decode(cleaned, android.util.Base64.DEFAULT)
        } catch (_: RuntimeException) {
            decodeBase64PureKotlin(cleaned)
        }
        require(bytes.size >= 6) { "Broadlink packet too short (${bytes.size} bytes)." }
        val header = bytes[0].toInt() and 0xFF
        require(header == BROADLINK_IR_HEADER) {
            "Not a Broadlink IR packet (expected header 0x26, got 0x%02X).".format(header)
        }
        val length = (bytes[2].toInt() and 0xFF) or ((bytes[3].toInt() and 0xFF) shl 8)
        val end = (4 + length).coerceAtMost(bytes.size)
        val timings = mutableListOf<Int>()
        var i = 4
        while (i < end) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0x00) {
                if (i + 2 >= end) break
                val high = bytes[i + 1].toInt() and 0xFF
                val low = bytes[i + 2].toInt() and 0xFF
                val ticks = (high shl 8) or low
                val micros = (ticks * TICK_US).roundToInt().coerceIn(1, 150_000)
                timings.add(micros)
                i += 3
            } else {
                // Stop if we hit the standard trailing terminator 0x0D 0x05 at the very end
                if (b == 0x0D && i + 1 < end && (bytes[i + 1].toInt() and 0xFF) == 0x05 && i + 2 >= end) {
                    break
                }
                val micros = (b * TICK_US).roundToInt().coerceIn(1, 150_000)
                timings.add(micros)
                i++
            }
        }
        require(timings.size >= 2) { "Decoded Broadlink packet contains fewer than 2 timings." }
        RawIrPattern(frequencyHz = frequencyHz, pattern = timings.toIntArray(), protocolLabel = "Broadlink")
    }

    /**
     * Parses a SmartIR JSON file (`codes/climate`, `codes/media_player`, or `codes/fan`).
     * Extracts flat buttons for media players/fans, and representative mode/temp buttons for ACs.
     */
    fun parseSmartIrJson(jsonText: String, fallbackName: String): Result<FlipperParseResult> = runCatching {
        val root = JSONObject(jsonText)
        val controller = root.optString("supportedController", "Broadlink")
        require(controller.equals("Broadlink", ignoreCase = true)) {
            "Unsupported SmartIR controller '$controller' (only Broadlink Base64 supported)."
        }
        val manufacturer = root.optString("manufacturer", "SmartIR").ifBlank { "SmartIR" }
        val models = root.optJSONArray("supportedModels")
        val firstModel = models?.optString(0)?.takeIf { it.isNotBlank() }
        val deviceName = if (firstModel != null) "$manufacturer $firstModel" else fallbackName

        val commands = root.optJSONObject("commands")
            ?: error("SmartIR JSON has no 'commands' object.")

        val buttons = mutableListOf<ParsedFlipperButton>()
        var skipped = 0

        fun addIfValid(label: String, b64: String) {
            decodeBase64(b64).fold(
                onSuccess = { raw ->
                    val pretty = FlipperIrParser.humanizePublicLabel(label)
                    val section = FlipperIrParser.inferSectionPublic(pretty)
                    val icon = FlipperIrParser.inferIconKeyPublic(pretty, section)
                    buttons.add(
                        ParsedFlipperButton(
                            name = pretty,
                            section = section,
                            iconKey = icon,
                            format = IrFormat.RAW,
                            frequencyHz = raw.frequencyHz,
                            payload = raw.pattern.joinToString(" "),
                            protocolDetail = "SmartIR • ${raw.pattern.size} pulses"
                        )
                    )
                },
                onFailure = { skipped++ }
            )
        }

        val keys = commands.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = commands.opt(key)
            when (value) {
                is String -> addIfValid(key, value)
                is JSONObject -> {
                    // Climate nested structure: mode -> fan -> temp -> base64
                    val fanKeys = value.keys()
                    while (fanKeys.hasNext()) {
                        val fanKey = fanKeys.next()
                        val fanObj = value.opt(fanKey)
                        if (fanObj is JSONObject) {
                            // Limit per mode/fan so AC remotes stay clean & usable
                            val tempKeys = mutableListOf<String>()
                            fanObj.keys().forEachRemaining { tempKeys.add(it) }
                            val sampledTemps = if (tempKeys.size <= 6) {
                                tempKeys
                            } else {
                                listOfNotNull(
                                    tempKeys.firstOrNull(),
                                    tempKeys.find { it == "20" },
                                    tempKeys.find { it == "22" },
                                    tempKeys.find { it == "24" },
                                    tempKeys.find { it == "26" },
                                    tempKeys.lastOrNull()
                                ).distinct()
                            }
                            for (t in sampledTemps) {
                                val b64 = fanObj.optString(t)
                                if (b64.isNotBlank()) {
                                    addIfValid("${key.uppercase()} ${t}°C ($fanKey)", b64)
                                }
                            }
                        } else if (fanObj is String) {
                            addIfValid("$key $fanKey", fanObj)
                        }
                    }
                }
            }
        }

        require(buttons.isNotEmpty()) { "No valid Broadlink IR codes decoded from SmartIR JSON." }
        val inferredType = FlipperIrParser.inferDeviceTypePublic(
            fallbackName + " " + deviceName,
            buttons.map { it.name }
        )
        FlipperParseResult(
            suggestedName = deviceName,
            suggestedBrand = manufacturer,
            suggestedType = inferredType,
            buttons = buttons,
            skippedCount = skipped
        )
    }

    /**
     * Pure-Kotlin RFC-4648 Base64 decoder (compatible with API 24+ and local JVM unit tests).
     */
    private fun decodeBase64PureKotlin(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val clean = input.filter { !it.isWhitespace() }
        require(clean.isNotEmpty() && clean.length % 4 == 0) { "Invalid Base64 length." }
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var i = 0
        while (i < clean.length) {
            val c0 = clean[i]
            val c1 = clean[i + 1]
            val c2 = clean[i + 2]
            val c3 = clean[i + 3]
            val v0 = alphabet.indexOf(c0)
            val v1 = alphabet.indexOf(c1)
            require(v0 >= 0 && v1 >= 0) { "Invalid Base64 character." }
            val v2 = if (c2 == '=') -1 else alphabet.indexOf(c2).also { require(it >= 0) { "Invalid Base64 character." } }
            val v3 = if (c3 == '=') -1 else alphabet.indexOf(c3).also { require(it >= 0) { "Invalid Base64 character." } }
            val triple = (v0 shl 18) or (v1 shl 12) or ((if (v2 >= 0) v2 else 0) shl 6) or (if (v3 >= 0) v3 else 0)
            out.add(((triple shr 16) and 0xFF).toByte())
            if (v2 >= 0) out.add(((triple shr 8) and 0xFF).toByte())
            if (v3 >= 0) out.add((triple and 0xFF).toByte())
            i += 4
        }
        return out.toByteArray()
    }
}
