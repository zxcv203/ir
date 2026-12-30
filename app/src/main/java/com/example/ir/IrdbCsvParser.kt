package com.example.ir

/**
 * Parses CSV remote files from `probonopd/irdb` (`functionname,protocol,device,subdevice,function`).
 */
object IrdbCsvParser {

    fun parse(csvContent: String, modelHint: String): Result<FlipperParseResult> = runCatching {
        require(csvContent.isNotBlank()) { "CSV content is empty." }

        val lines = csvContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        require(lines.size >= 2) { "CSV file contains no command rows." }

        val buttons = mutableListOf<ParsedFlipperButton>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for (line in lines.drop(1)) {
            val cols = line.split(",").map { it.trim().trim('"') }
            if (cols.size < 5) {
                skipped++
                continue
            }
            val rawName = cols[0]
            val protocol = cols[1]
            val device = cols[2].toIntOrNull()
            val subdevice = cols[3].toIntOrNull() ?: -1
            val function = cols[4].toIntOrNull()

            if (rawName.isBlank() || device == null || function == null) {
                skipped++
                continue
            }

            val encoded = ProtocolEncoders.encodeByProtocolName(protocol, device, subdevice, function)
            if (encoded == null) {
                skipped++
                warnings.add("Skipped '$rawName': unsupported protocol '$protocol'.")
                continue
            }

            val label = FlipperIrParser.humanizePublicLabel(rawName)
            val section = FlipperIrParser.inferSectionPublic(label)
            val iconKey = FlipperIrParser.inferIconKeyPublic(label, section)
            buttons.add(
                ParsedFlipperButton(
                    name = label,
                    section = section,
                    iconKey = iconKey,
                    format = IrFormat.RAW,
                    frequencyHz = encoded.frequencyHz,
                    payload = encoded.pattern.joinToString(" "),
                    protocolDetail = "${encoded.protocolLabel} • D:$device F:$function"
                )
            )
        }

        require(buttons.isNotEmpty()) {
            warnings.firstOrNull() ?: "No supported commands found in IRDB CSV."
        }

        val type = FlipperIrParser.inferDeviceTypePublic(modelHint, buttons.map { it.name })
        FlipperParseResult(
            suggestedName = modelHint.ifBlank { "IRDB Remote" },
            suggestedBrand = modelHint.substringBefore(" ").ifBlank { "IRDB" },
            suggestedType = type,
            buttons = buttons,
            skippedCount = skipped,
            warnings = warnings
        )
    }
}
