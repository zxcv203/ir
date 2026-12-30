package com.example.ir

/**
 * Parses classic LIRC `.lircd.conf` files supporting both `raw_codes` sections and
 * space-encoded `codes` blocks (`header`, `one`, `zero`, `ptrail`, `pre_data`, `bits`).
 */
object LircConfParser {

    fun parse(content: String, modelHint: String): Result<FlipperParseResult> = runCatching {
        require(content.isNotBlank()) { "LIRC config is empty." }

        var remoteName = modelHint.ifBlank { "LIRC Remote" }
        var freqHz = 38_000
        var bits = 0
        var preDataBits = 0
        var preData = 0L
        var headerMark = 0
        var headerSpace = 0
        var oneMark = 0
        var oneSpace = 0
        var zeroMark = 0
        var zeroSpace = 0
        var ptrail = 0
        var gap = 40_000

        var inCodes = false
        var inRawCodes = false
        var currentRawName: String? = null
        val currentRawValues = mutableListOf<Int>()
        val buttons = mutableListOf<ParsedFlipperButton>()
        var skipped = 0

        fun flushRawButton() {
            val rName = currentRawName
            if (rName != null && currentRawValues.size >= 2) {
                val label = FlipperIrParser.humanizePublicLabel(rName)
                val section = FlipperIrParser.inferSectionPublic(label)
                val icon = FlipperIrParser.inferIconKeyPublic(label, section)
                buttons.add(
                    ParsedFlipperButton(
                        name = label,
                        section = section,
                        iconKey = icon,
                        format = IrFormat.RAW,
                        frequencyHz = freqHz,
                        payload = currentRawValues.joinToString(" "),
                        protocolDetail = "LIRC RAW • ${freqHz / 1000} kHz"
                    )
                )
            }
            currentRawName = null
            currentRawValues.clear()
        }

        for (rawLine in content.lineSequence()) {
            val line = rawLine.substringBefore("#").trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            val head = parts[0].lowercase()

            when {
                head == "begin" && parts.getOrNull(1)?.equals("codes", true) == true -> {
                    inCodes = true
                    inRawCodes = false
                }
                head == "end" && parts.getOrNull(1)?.equals("codes", true) == true -> {
                    inCodes = false
                }
                head == "begin" && parts.getOrNull(1)?.equals("raw_codes", true) == true -> {
                    inRawCodes = true
                    inCodes = false
                }
                head == "end" && parts.getOrNull(1)?.equals("raw_codes", true) == true -> {
                    flushRawButton()
                    inRawCodes = false
                }
                inRawCodes -> {
                    if (head == "name" && parts.size >= 2) {
                        flushRawButton()
                        currentRawName = parts.drop(1).joinToString(" ")
                    } else {
                        parts.mapNotNull { it.toIntOrNull() }.forEach {
                            if (it > 0) currentRawValues.add(it)
                        }
                    }
                }
                inCodes -> {
                    if (parts.size >= 2) {
                        val codeName = parts[0]
                        val codeHex = parts[1].removePrefix("0x").removePrefix("0X").toLongOrNull(16)
                        if (codeHex != null && bits > 0 && oneMark > 0 && zeroMark > 0) {
                            val pattern = buildSpaceEncodedPattern(
                                headerMark, headerSpace,
                                preData, preDataBits,
                                codeHex, bits,
                                oneMark, oneSpace,
                                zeroMark, zeroSpace,
                                ptrail, gap
                            )
                            val label = FlipperIrParser.humanizePublicLabel(codeName)
                            val section = FlipperIrParser.inferSectionPublic(label)
                            val icon = FlipperIrParser.inferIconKeyPublic(label, section)
                            buttons.add(
                                ParsedFlipperButton(
                                    name = label,
                                    section = section,
                                    iconKey = icon,
                                    format = IrFormat.RAW,
                                    frequencyHz = freqHz,
                                    payload = pattern.joinToString(" "),
                                    protocolDetail = "LIRC • ${freqHz / 1000} kHz"
                                )
                            )
                        } else {
                            skipped++
                        }
                    }
                }
                else -> {
                    when (head) {
                        "name" -> if (parts.size >= 2) remoteName = parts[1]
                        "frequency" -> parts.getOrNull(1)?.toIntOrNull()?.let { freqHz = it }
                        "bits" -> parts.getOrNull(1)?.toIntOrNull()?.let { bits = it }
                        "pre_data_bits" -> parts.getOrNull(1)?.toIntOrNull()?.let { preDataBits = it }
                        "pre_data" -> parts.getOrNull(1)?.removePrefix("0x")?.removePrefix("0X")
                            ?.toLongOrNull(16)?.let { preData = it }
                        "header" -> if (parts.size >= 3) {
                            headerMark = parts[1].toIntOrNull() ?: 0
                            headerSpace = parts[2].toIntOrNull() ?: 0
                        }
                        "one" -> if (parts.size >= 3) {
                            oneMark = parts[1].toIntOrNull() ?: 0
                            oneSpace = parts[2].toIntOrNull() ?: 0
                        }
                        "zero" -> if (parts.size >= 3) {
                            zeroMark = parts[1].toIntOrNull() ?: 0
                            zeroSpace = parts[2].toIntOrNull() ?: 0
                        }
                        "ptrail" -> parts.getOrNull(1)?.toIntOrNull()?.let { ptrail = it }
                        "gap" -> parts.getOrNull(1)?.toIntOrNull()?.let { gap = it.coerceIn(5_000, 100_000) }
                    }
                }
            }
        }
        flushRawButton()

        require(buttons.isNotEmpty()) { "No decodable LIRC commands found in config." }
        val inferredType = FlipperIrParser.inferDeviceTypePublic(remoteName, buttons.map { it.name })
        FlipperParseResult(
            suggestedName = modelHint.ifBlank { remoteName.replace('_', ' ') },
            suggestedBrand = modelHint.substringBefore(" ").ifBlank { "LIRC" },
            suggestedType = inferredType,
            buttons = buttons,
            skippedCount = skipped
        )
    }

    private fun buildSpaceEncodedPattern(
        headerMark: Int,
        headerSpace: Int,
        preData: Long,
        preDataBits: Int,
        code: Long,
        bits: Int,
        oneMark: Int,
        oneSpace: Int,
        zeroMark: Int,
        zeroSpace: Int,
        ptrail: Int,
        gap: Int
    ): IntArray {
        val out = mutableListOf<Int>()
        if (headerMark > 0 && headerSpace > 0) {
            out.add(headerMark)
            out.add(headerSpace)
        }
        if (preDataBits > 0) {
            for (i in preDataBits - 1 downTo 0) {
                val isOne = ((preData ushr i) and 1L) == 1L
                out.add(if (isOne) oneMark else zeroMark)
                out.add(if (isOne) oneSpace else zeroSpace)
            }
        }
        for (i in bits - 1 downTo 0) {
            val isOne = ((code ushr i) and 1L) == 1L
            out.add(if (isOne) oneMark else zeroMark)
            out.add(if (isOne) oneSpace else zeroSpace)
        }
        if (ptrail > 0) {
            out.add(ptrail)
            out.add(gap)
        }
        return out.toIntArray()
    }
}
