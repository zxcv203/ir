package com.example.ir

import kotlin.math.abs

/**
 * Parses Flipper-IRDB `.ir` signal files (Flipper Zero IR format v1).
 *
 * Supports:
 * - `type: parsed` with `protocol: NEC` or `protocol: NECext` (`address` & `command` 4-byte hex)
 * - `type: raw` with `frequency` (Hz) and `data` (space-separated microsecond intervals)
 */
object FlipperIrParser {

    /**
     * Built-in example `.ir` snippet so users can immediately test the importer without needing
     * a file on disk first.
     */
    const val SAMPLE_FLIPPER_IR = """Filetype: IR signals file
Version: 1
# Samsung TV Sample (Flipper-IRDB format)
name: Power
type: parsed
protocol: NECext
address: 07 07 00 00
command: 02 FD 00 00
#
name: Vol_up
type: parsed
protocol: NECext
address: 07 07 00 00
command: 07 F8 00 00
#
name: Vol_dn
type: parsed
protocol: NECext
address: 07 07 00 00
command: 0B F4 00 00
#
name: Mute
type: parsed
protocol: NECext
address: 07 07 00 00
command: 0F F0 00 00
#
name: Ch_next
type: parsed
protocol: NECext
address: 07 07 00 00
command: 12 ED 00 00
#
name: Ch_prev
type: parsed
protocol: NECext
address: 07 07 00 00
command: 10 EF 00 00
#
name: Source_Raw
type: raw
frequency: 38000
duty_cycle: 0.330000
data: 4500 4500 560 1690 560 1690 560 1690 560 560 560 560 560 560 560 560 560 560 560 1690 560 1690 560 1690 560 560 560 560 560 560 560 560 560 560 560 560 560 1690 560 560 560 560 560 560 560 560 560 560 560 560 560 1690 560 560 560 1690 560 1690 560 1690 560 1690 560 1690 560 1690 560 40000
"""

    fun parse(content: String, fileNameHint: String? = null): Result<FlipperParseResult> = runCatching {
        require(content.isNotBlank()) { "The .ir content is empty." }

        val blocks = mutableListOf<Map<String, String>>()
        val current = linkedMapOf<String, String>()

        fun flushBlock() {
            if (current.containsKey("name") && current.containsKey("type")) {
                blocks.add(current.toMap())
            }
            current.clear()
        }

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                flushBlock()
                continue
            }
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val key = line.substring(0, colonIdx).trim().lowercase()
            val value = line.substring(colonIdx + 1).trim()
            if (key == "name" && current.containsKey("name")) {
                flushBlock()
            }
            if (key != "filetype" && key != "version") {
                current[key] = value
            }
        }
        flushBlock()

        val buttons = mutableListOf<ParsedFlipperButton>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (block in blocks) {
            val name = block["name"].orEmpty().trim()
            val type = block["type"].orEmpty().trim().lowercase()
            if (name.isEmpty()) {
                skipped++
                continue
            }

            val cleanLabel = humanizeLabel(name)
            val inferredSection = inferSection(cleanLabel)
            val inferredIcon = inferIconKey(cleanLabel, inferredSection)

            when (type) {
                "raw" -> {
                    val freq = block["frequency"]?.toIntOrNull() ?: IrManagerHelper.DEFAULT_NEC_FREQUENCY_HZ
                    val dataRaw = block["data"].orEmpty()
                    val tokens = dataRaw.split(Regex("\\s+")).filter { it.isNotBlank() }
                    val validTimings = tokens.mapNotNull { it.toIntOrNull()?.let(::abs) }
                    if (validTimings.size < 2) {
                        skipped++
                        warnings.add("Skipped '$cleanLabel': invalid raw data timings.")
                        continue
                    }
                    buttons.add(
                        ParsedFlipperButton(
                            name = cleanLabel,
                            section = inferredSection,
                            iconKey = inferredIcon,
                            format = IrFormat.RAW,
                            frequencyHz = freq,
                            payload = validTimings.joinToString(" "),
                            protocolDetail = "${freq / 1000} kHz • ${validTimings.size} pulses"
                        )
                    )
                }

                "parsed" -> {
                    val protocol = block["protocol"].orEmpty().trim()
                    val addressStr = block["address"].orEmpty().trim()
                    val commandStr = block["command"].orEmpty().trim()

                    when {
                        protocol.equals("NEC", ignoreCase = true) -> {
                            val addrBytes = extractHexBytes(addressStr)
                            val cmdBytes = extractHexBytes(commandStr)
                            if (addrBytes.isEmpty() || cmdBytes.isEmpty()) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': missing NEC hex bytes.")
                                continue
                            }
                            val addr = addrBytes[0]
                            val cmd = cmdBytes[0]
                            buttons.add(
                                ParsedFlipperButton(
                                    name = cleanLabel,
                                    section = inferredSection,
                                    iconKey = inferredIcon,
                                    format = IrFormat.NEC,
                                    frequencyHz = IrManagerHelper.DEFAULT_NEC_FREQUENCY_HZ,
                                    payload = "%02X:%02X".format(addr, cmd),
                                    protocolDetail = "NEC • 0x%02X / 0x%02X".format(addr, cmd)
                                )
                            )
                        }

                        protocol.equals("NECext", ignoreCase = true) -> {
                            val addrBytes = extractHexBytes(addressStr)
                            val cmdBytes = extractHexBytes(commandStr)
                            if (addrBytes.size < 2 || cmdBytes.size < 2) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': incomplete NECext bytes.")
                                continue
                            }
                            val addr16 = addrBytes[0] or (addrBytes[1] shl 8)
                            val cmd16 = cmdBytes[0] or (cmdBytes[1] shl 8)
                            buttons.add(
                                ParsedFlipperButton(
                                    name = cleanLabel,
                                    section = inferredSection,
                                    iconKey = inferredIcon,
                                    format = IrFormat.NEC,
                                    frequencyHz = IrManagerHelper.DEFAULT_NEC_FREQUENCY_HZ,
                                    payload = "NECext:%04X:%04X".format(addr16, cmd16),
                                    protocolDetail = "NECext • 0x%04X / 0x%04X".format(addr16, cmd16)
                                )
                            )
                        }

                        protocol.equals("Samsung32", ignoreCase = true) -> {
                            val addrBytes = extractHexBytes(addressStr)
                            val cmdBytes = extractHexBytes(commandStr)
                            if (addrBytes.isEmpty() || cmdBytes.isEmpty()) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': missing Samsung32 hex bytes.")
                                continue
                            }
                            val timings = encodeSamsung32(addrBytes[0], cmdBytes[0])
                            buttons.add(
                                ParsedFlipperButton(
                                    name = cleanLabel,
                                    section = inferredSection,
                                    iconKey = inferredIcon,
                                    format = IrFormat.RAW,
                                    frequencyHz = 38_000,
                                    payload = timings.joinToString(" "),
                                    protocolDetail = "Samsung32 • 0x%02X / 0x%02X".format(addrBytes[0], cmdBytes[0])
                                )
                            )
                        }

                        protocol.equals("SIRC", ignoreCase = true) ||
                            protocol.equals("SIRC15", ignoreCase = true) ||
                            protocol.equals("SIRC20", ignoreCase = true) -> {
                            val addrBytes = extractHexBytes(addressStr)
                            val cmdBytes = extractHexBytes(commandStr)
                            if (addrBytes.isEmpty() || cmdBytes.isEmpty()) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': missing SIRC hex bytes.")
                                continue
                            }
                            val totalBits = when {
                                protocol.equals("SIRC20", ignoreCase = true) -> 20
                                protocol.equals("SIRC15", ignoreCase = true) -> 15
                                else -> 12
                            }
                            val addrVal = addrBytes.foldIndexed(0) { idx, acc, b -> acc or (b shl (idx * 8)) }
                            val cmdVal = cmdBytes[0] and 0x7F
                            val timings = encodeSonySirc(cmdVal, addrVal, totalBits)
                            buttons.add(
                                ParsedFlipperButton(
                                    name = cleanLabel,
                                    section = inferredSection,
                                    iconKey = inferredIcon,
                                    format = IrFormat.RAW,
                                    frequencyHz = 40_000,
                                    payload = timings.joinToString(" "),
                                    protocolDetail = "${protocol.uppercase()} • 40 kHz"
                                )
                            )
                        }

                        protocol.equals("RC5", ignoreCase = true) ||
                            protocol.equals("RC5X", ignoreCase = true) ||
                            protocol.equals("RC6", ignoreCase = true) ||
                            protocol.startsWith("Kaseikyo", ignoreCase = true) ||
                            protocol.startsWith("Panasonic", ignoreCase = true) ||
                            protocol.equals("Pioneer", ignoreCase = true) -> {
                            val addrBytes = extractHexBytes(addressStr)
                            val cmdBytes = extractHexBytes(commandStr)
                            if (addrBytes.isEmpty() || cmdBytes.isEmpty()) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': missing $protocol hex bytes.")
                                continue
                            }
                            val addrVal = addrBytes[0]
                            val subVal = addrBytes.getOrElse(1) { -1 }
                            val cmdVal = cmdBytes[0]
                            val encoded = ProtocolEncoders.encodeByProtocolName(
                                protocol = protocol,
                                device = addrVal,
                                subdevice = subVal,
                                command = cmdVal
                            )
                            if (encoded == null) {
                                skipped++
                                warnings.add("Skipped '$cleanLabel': unable to encode '$protocol'.")
                                continue
                            }
                            buttons.add(
                                ParsedFlipperButton(
                                    name = cleanLabel,
                                    section = inferredSection,
                                    iconKey = inferredIcon,
                                    format = IrFormat.RAW,
                                    frequencyHz = encoded.frequencyHz,
                                    payload = encoded.pattern.joinToString(" "),
                                    protocolDetail = "${encoded.protocolLabel} • ${encoded.frequencyHz / 1000} kHz"
                                )
                            )
                        }

                        else -> {
                            skipped++
                            warnings.add("Skipped '$cleanLabel': unsupported protocol '$protocol'.")
                        }
                    }
                }

                else -> {
                    skipped++
                    warnings.add("Skipped '$cleanLabel': unknown signal type '$type'.")
                }
            }
        }

        require(buttons.isNotEmpty()) {
            if (warnings.isNotEmpty()) warnings.first()
            else "No valid NEC, NECext, or RAW buttons found in this .ir payload."
        }

        val baseName = fileNameHint
            ?.substringBeforeLast(".")
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Imported Remote"

        val inferredType = inferDeviceType(baseName, buttons.map { it.name })

        FlipperParseResult(
            suggestedName = baseName,
            suggestedBrand = baseName.split(" ").firstOrNull().orEmpty().ifBlank { "Custom" },
            suggestedType = inferredType,
            buttons = buttons,
            skippedCount = skipped,
            warnings = warnings
        )
    }

    private fun extractHexBytes(raw: String): List<Int> {
        return raw.split(Regex("[\\s,]+"))
            .filter { it.isNotBlank() }
            .mapNotNull { token -> token.removePrefix("0x").removePrefix("0X").toIntOrNull(16) }
            .map { it and 0xFF }
    }

    fun humanizePublicLabel(raw: String): String = humanizeLabel(raw)
    fun inferDeviceTypePublic(name: String, buttonLabels: List<String>): DeviceType = inferDeviceType(name, buttonLabels)
    fun inferSectionPublic(label: String): ButtonSection = inferSection(label)
    fun inferIconKeyPublic(label: String, section: ButtonSection): String = inferIconKey(label, section)

    private fun humanizeLabel(raw: String): String {
        return raw
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private fun inferDeviceType(name: String, buttonLabels: List<String>): DeviceType {
        val haystack = (name + " " + buttonLabels.joinToString(" ")).lowercase()
        return when {
            haystack.contains("temp") || haystack.contains("cool") || haystack.contains("fan") ||
                haystack.contains("swing") || haystack.contains(" ac ") -> DeviceType.AC
            haystack.contains("hdmi") || haystack.contains("optical") || haystack.contains("surround") ||
                haystack.contains("receiver") || haystack.contains("audio") || haystack.contains("amp") -> DeviceType.RECEIVER
            else -> DeviceType.TV
        }
    }

    private fun inferSection(label: String): ButtonSection {
        val l = label.lowercase()
        return when {
            l == "power" || l == "pwr" || l.contains("power") -> ButtonSection.POWER
            l.contains("mute") -> ButtonSection.MUTE
            l.contains("vol up") || l == "vol+" || l == "volume up" -> ButtonSection.VOLUME_UP
            l.contains("vol dn") || l.contains("vol down") || l == "vol-" || l == "volume down" -> ButtonSection.VOLUME_DOWN
            l.contains("ch next") || l.contains("ch up") || l == "ch+" -> ButtonSection.CHANNEL_UP
            l.contains("ch prev") || l.contains("ch down") || l == "ch-" -> ButtonSection.CHANNEL_DOWN
            l == "up" -> ButtonSection.DPAD_UP
            l == "down" -> ButtonSection.DPAD_DOWN
            l == "left" -> ButtonSection.DPAD_LEFT
            l == "right" -> ButtonSection.DPAD_RIGHT
            l == "ok" || l == "enter" || l == "select" -> ButtonSection.DPAD_OK
            l.contains("temp+") || l.contains("temp up") -> ButtonSection.TEMP_UP
            l.contains("temp-") || l.contains("temp down") -> ButtonSection.TEMP_DOWN
            l.contains("hdmi") || l.contains("optical") || l.contains("bluetooth") || l == "bt" -> ButtonSection.INPUT
            l.contains("fan") || l.contains("mode") || l.contains("swing") || l.contains("sleep") || l.contains("turbo") -> ButtonSection.AC_CONTROL
            l.contains("home") || l.contains("back") || l.contains("menu") || l.contains("source") -> ButtonSection.UTILITY
            else -> ButtonSection.CUSTOM
        }
    }

    private fun inferIconKey(label: String, section: ButtonSection): String {
        val l = label.lowercase()
        return when (section) {
            ButtonSection.POWER -> "power"
            ButtonSection.MUTE -> "volume_off"
            ButtonSection.VOLUME_UP -> "volume_up"
            ButtonSection.VOLUME_DOWN -> "volume_down"
            ButtonSection.CHANNEL_UP -> "arrow_up"
            ButtonSection.CHANNEL_DOWN -> "arrow_down"
            ButtonSection.DPAD_UP -> "chevron_up"
            ButtonSection.DPAD_DOWN -> "chevron_down"
            ButtonSection.DPAD_LEFT -> "chevron_left"
            ButtonSection.DPAD_RIGHT -> "chevron_right"
            ButtonSection.DPAD_OK -> "ok"
            ButtonSection.TEMP_UP -> "thermostat_up"
            ButtonSection.TEMP_DOWN -> "thermostat_down"
            else -> when {
                l.contains("home") -> "home"
                l.contains("back") -> "back"
                l.contains("menu") -> "menu"
                l.contains("source") || l.contains("input") -> "input"
                l.contains("fan") -> "fan"
                l.contains("swing") -> "swing"
                l.contains("mode") -> "mode"
                l.contains("sleep") -> "sleep"
                l.contains("turbo") -> "bolt"
                l.contains("bass") -> "graphic_eq"
                l.contains("surround") -> "surround"
                l.contains("hdmi") -> "hdmi"
                l.contains("bt") || l.contains("bluetooth") -> "bluetooth"
                else -> "radio"
            }
        }
    }

    /**
     * Encodes a 32-bit Samsung32 frame (38 kHz): 4500/4500 header, [addr, addr, cmd, ~cmd] LSB-first.
     */
    fun encodeSamsung32(address: Int, command: Int): IntArray {
        val a = address and 0xFF
        val c = command and 0xFF
        val bytes = intArrayOf(a, a, c, c.inv() and 0xFF)
        val pattern = IntArray(2 + 32 * 2 + 2)
        var idx = 0
        pattern[idx++] = 4_500
        pattern[idx++] = 4_500
        for (byte in bytes) {
            for (bit in 0 until 8) {
                val isOne = ((byte ushr bit) and 1) == 1
                pattern[idx++] = 560
                pattern[idx++] = if (isOne) 1_690 else 560
            }
        }
        pattern[idx++] = 560
        pattern[idx] = 40_000
        return pattern
    }

    /**
     * Encodes a Sony SIRC 12/15/20-bit frame (40 kHz): 2400/600 header, 7-bit command + address LSB-first.
     */
    fun encodeSonySirc(command: Int, address: Int, totalBits: Int = 12): IntArray {
        val addrBits = (totalBits - 7).coerceAtLeast(5)
        val pattern = IntArray(2 + totalBits * 2)
        var idx = 0
        pattern[idx++] = 2_400
        pattern[idx++] = 600
        for (bit in 0 until 7) {
            val isOne = ((command ushr bit) and 1) == 1
            pattern[idx++] = if (isOne) 1_200 else 600
            pattern[idx++] = 600
        }
        for (bit in 0 until addrBits) {
            val isOne = ((address ushr bit) and 1) == 1
            pattern[idx++] = if (isOne) 1_200 else 600
            pattern[idx++] = 600
        }
        // Replace trailing space with inter-frame gap (~25 ms)
        pattern[pattern.lastIndex] = 25_000
        return pattern
    }
}
