package com.example.ir

/**
 * Supported IR signal database sources synced into the local Room catalog.
 */
enum class IrdbSource(val displayName: String, val badgeLabel: String) {
    FLIPPER("Flipper-IRDB", "FLIPPER"),
    IRDB("probonopd/irdb", "IRDB"),
    SMARTIR("SmartIR (HA)", "SMARTIR"),
    LIRC("lirc-remotes", "LIRC");

    companion object {
        fun fromString(value: String?): IrdbSource {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: FLIPPER
        }
    }
}

/**
 * Pure Kotlin protocol waveform encoders converting protocol parameters into
 * microsecond mark/space [IntArray] patterns ready for `ConsumerIrManager.transmit`.
 */
object ProtocolEncoders {

    /**
     * Standard NEC (38 kHz): [addr, ~addr, cmd, ~cmd] LSB-first.
     */
    fun encodeNec(address: Int, command: Int, extended: Boolean = false): RawIrPattern {
        return IrManagerHelper.encodeNecPattern(address, command, extended)
    }

    /**
     * Samsung32 (38 kHz): 4500/4500 header, [addr, addr, cmd, ~cmd] LSB-first.
     */
    fun encodeSamsung32(address: Int, command: Int): RawIrPattern {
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
        return RawIrPattern(38_000, pattern, "Samsung32")
    }

    /**
     * Sony SIRC 12/15/20-bit (40 kHz): 2400/600 header, 7-bit command + address LSB-first.
     */
    fun encodeSonySirc(command: Int, address: Int, totalBits: Int = 12): RawIrPattern {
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
        pattern[pattern.lastIndex] = 25_000
        return RawIrPattern(40_000, pattern, "SIRC$totalBits")
    }

    /**
     * Philips RC5 (36 kHz, Manchester/biphase encoded, 14 bits: S1, S2/C6, Toggle, 5-bit addr, 6-bit cmd).
     * Merges consecutive identical half-bit levels into alternating mark/space intervals.
     */
    fun encodeRc5(address: Int, command: Int, toggle: Int = 0): RawIrPattern {
        val halfBitUs = 889
        val s1 = 1
        val fieldBit = if ((command and 0x40) != 0) 0 else 1 // inverted bit 6 for RC5 extended
        val t = toggle and 1
        val addr = address and 0x1F
        val cmd = command and 0x3F

        val bits = IntArray(14)
        bits[0] = s1
        bits[1] = fieldBit
        bits[2] = t
        for (i in 0 until 5) bits[3 + i] = (addr ushr (4 - i)) and 1
        for (i in 0 until 6) bits[8 + i] = (cmd ushr (5 - i)) and 1

        // Manchester: bit '1' = space -> mark; bit '0' = mark -> space
        val halfLevels = BooleanArray(bits.size * 2)
        bits.forEachIndexed { idx, bit ->
            val firstMark = (bit == 0)
            halfLevels[idx * 2] = firstMark
            halfLevels[idx * 2 + 1] = !firstMark
        }
        val pattern = mergeLevelsToPattern(halfLevels, halfBitUs, trailingSpaceUs = 25_000)
        return RawIrPattern(36_000, pattern, "RC5")
    }

    /**
     * Philips RC6 Mode 0 (36 kHz, 20 data bits with double-width trailer bit).
     */
    fun encodeRc6(address: Int, command: Int, toggle: Int = 0): RawIrPattern {
        val unitUs = 444
        val segments = mutableListOf<Pair<Boolean, Int>>() // (isMark, durationUs)
        fun addLevel(isMark: Boolean, durationUs: Int) {
            if (segments.isNotEmpty() && segments.last().first == isMark) {
                val last = segments.removeAt(segments.lastIndex)
                segments.add(last.first to (last.second + durationUs))
            } else {
                segments.add(isMark to durationUs)
            }
        }
        fun addManchester(bit: Int, widthMultiplier: Int = 1) {
            val dur = unitUs * widthMultiplier
            if (bit == 1) {
                addLevel(true, dur)
                addLevel(false, dur)
            } else {
                addLevel(false, dur)
                addLevel(true, dur)
            }
        }

        // Leader: 6T mark, 2T space
        addLevel(true, unitUs * 6)
        addLevel(false, unitUs * 2)
        // Start bit (1) + 3 mode bits (000 for Mode 0)
        addManchester(1)
        addManchester(0)
        addManchester(0)
        addManchester(0)
        // Double-width trailer bit
        addManchester(toggle and 1, widthMultiplier = 2)
        // 8-bit address + 8-bit command MSB-first
        val a = address and 0xFF
        val c = command and 0xFF
        for (i in 7 downTo 0) addManchester((a ushr i) and 1)
        for (i in 7 downTo 0) addManchester((c ushr i) and 1)
        // Guarantee leading mark and trailing space for ConsumerIrManager
        if (segments.firstOrNull()?.first == false) segments.removeAt(0)
        if (segments.lastOrNull()?.first == true) {
            addLevel(false, 25_000)
        } else {
            val last = segments.removeAt(segments.lastIndex)
            segments.add(false to (last.second + 25_000))
        }
        return RawIrPattern(36_000, segments.map { it.second }.toIntArray(), "RC6")
    }

    /**
     * Kaseikyo / Panasonic 48-bit (37 kHz): 3456/1728 header, vendor + genre/device + cmd + parity.
     */
    fun encodeKaseikyo(
        vendorId: Int = 0x2002, // Panasonic default
        device: Int,
        subdevice: Int,
        command: Int
    ): RawIrPattern {
        val v0 = vendorId and 0xFF
        val v1 = (vendorId ushr 8) and 0xFF
        val b2 = (subdevice and 0x0F) or (((device and 0x0F) shl 4) and 0xF0)
        val b3 = ((device ushr 4) and 0xFF)
        val b4 = command and 0xFF
        val b5 = (b2 xor b3 xor b4) and 0xFF
        val bytes = intArrayOf(v0, v1, b2, b3, b4, b5)

        val pattern = IntArray(2 + 48 * 2 + 2)
        var idx = 0
        pattern[idx++] = 3_456
        pattern[idx++] = 1_728
        for (byte in bytes) {
            for (bit in 0 until 8) {
                val isOne = ((byte ushr bit) and 1) == 1
                pattern[idx++] = 432
                pattern[idx++] = if (isOne) 1_296 else 432
            }
        }
        pattern[idx++] = 432
        pattern[idx] = 40_000
        return RawIrPattern(37_000, pattern, "Kaseikyo")
    }

    /**
     * Pioneer (40 kHz): NEC-style 64-bit or 32-bit frame at 40 kHz (8500/4250 header).
     */
    fun encodePioneer(address: Int, command: Int): RawIrPattern {
        val a = address and 0xFF
        val c = command and 0xFF
        val bytes = intArrayOf(a, a.inv() and 0xFF, c, c.inv() and 0xFF)
        val pattern = IntArray(2 + 32 * 2 + 2)
        var idx = 0
        pattern[idx++] = 8_500
        pattern[idx++] = 4_250
        for (byte in bytes) {
            for (bit in 0 until 8) {
                val isOne = ((byte ushr bit) and 1) == 1
                pattern[idx++] = 530
                pattern[idx++] = if (isOne) 1_600 else 530
            }
        }
        pattern[idx++] = 530
        pattern[idx] = 26_000
        return RawIrPattern(40_000, pattern, "Pioneer")
    }

    /**
     * Dispatches a named protocol string (used across Flipper-IRDB and probonopd/irdb CSVs).
     */
    fun encodeByProtocolName(
        protocol: String,
        device: Int,
        subdevice: Int,
        command: Int
    ): RawIrPattern? {
        val p = protocol.trim().lowercase()
        return when {
            p == "nec" || p == "nec1" || p == "nec2" -> {
                if (subdevice >= 0) {
                    val addr16 = (device and 0xFF) or ((subdevice and 0xFF) shl 8)
                    val cmd16 = (command and 0xFF) or (((command.inv()) and 0xFF) shl 8)
                    encodeNec(addr16, cmd16, extended = true)
                } else {
                    encodeNec(device, command, extended = false)
                }
            }
            p == "necext" || p == "necx1" || p == "necx2" -> {
                val addr16 = if (subdevice >= 0) {
                    (device and 0xFF) or ((subdevice and 0xFF) shl 8)
                } else {
                    device and 0xFFFF
                }
                val cmd16 = (command and 0xFF) or (((command.inv()) and 0xFF) shl 8)
                encodeNec(addr16, cmd16, extended = true)
            }
            p == "samsung32" || p == "samsung" || p == "samsung36" -> encodeSamsung32(device, command)
            p == "sony12" || p == "sirc" -> encodeSonySirc(command, device, 12)
            p == "sony15" || p == "sirc15" -> encodeSonySirc(command, device, 15)
            p == "sony20" || p == "sirc20" -> {
                val addr13 = if (subdevice >= 0) (device and 0x1F) or ((subdevice and 0xFF) shl 5) else device
                encodeSonySirc(command, addr13, 20)
            }
            p == "rc5" || p == "rc5x" -> encodeRc5(device, command)
            p == "rc6" || p == "rc6-6-20" -> encodeRc6(device, command)
            p.startsWith("kaseikyo") || p.startsWith("panasonic") -> encodeKaseikyo(
                device = device,
                subdevice = if (subdevice >= 0) subdevice else 0,
                command = command
            )
            p == "pioneer" || p == "pioneer-mix" -> encodePioneer(device, command)
            else -> null
        }
    }

    private fun mergeLevelsToPattern(
        halfLevels: BooleanArray,
        unitUs: Int,
        trailingSpaceUs: Int
    ): IntArray {
        val list = mutableListOf<Int>()
        var startIdx = 0
        // ConsumerIrManager expects first duration to be a mark (IR ON)
        while (startIdx < halfLevels.size && !halfLevels[startIdx]) startIdx++
        if (startIdx >= halfLevels.size) return intArrayOf(unitUs, trailingSpaceUs)

        var currentMark = halfLevels[startIdx]
        var count = 0
        for (i in startIdx until halfLevels.size) {
            if (halfLevels[i] == currentMark) {
                count++
            } else {
                list.add(count * unitUs)
                currentMark = halfLevels[i]
                count = 1
            }
        }
        if (count > 0) {
            list.add(if (!currentMark) count * unitUs + trailingSpaceUs else count * unitUs)
        }
        if (currentMark) {
            list.add(trailingSpaceUs)
        }
        return list.toIntArray()
    }
}
