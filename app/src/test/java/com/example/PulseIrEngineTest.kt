package com.example

import com.example.ir.FlipperIrParser
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseIrEngineTest {

    @Test
    fun convertProntoHex_valid38kHz_returnsExpectedFrequencyAndPairs() {
        val pronto = "0000 006D 0006 0000 0156 00AB 0016 0016 0016 0041 0016 0016 0016 0041 0016 0689"
        val result = IrManagerHelper.convertProntoHex(pronto)
        assertTrue(result.isSuccess)
        val raw = result.getOrThrow()
        assertEquals(38029, raw.frequencyHz)
        assertEquals(12, raw.pattern.size)
        assertEquals("PRONTO", raw.protocolLabel)
        assertTrue(raw.pattern[0] in 8800..9200)
        assertTrue(raw.pattern[1] in 4300..4700)
    }

    @Test
    fun convertProntoHex_invalidHeader_failsGracefully() {
        val invalid = "0100 006D 0002 0000 0016 0016 0016 0041"
        assertTrue(IrManagerHelper.convertProntoHex(invalid).isFailure)
    }

    @Test
    fun encodeNecPattern_standard8Bit_builds68IntervalsAt38kHz() {
        val result = IrManagerHelper.encodeNecHex("04", "08", extended = false)
        assertTrue(result.isSuccess)
        val raw = result.getOrThrow()
        assertEquals(38_000, raw.frequencyHz)
        assertEquals(68, raw.pattern.size)
        assertEquals(9_000, raw.pattern[0])
        assertEquals(4_500, raw.pattern[1])
        assertEquals("NEC", raw.protocolLabel)
    }

    @Test
    fun parseNecPayload_supportsExtendedFormat() {
        val result = IrManagerHelper.parseNecPayload("NECext:0707:FD02")
        assertTrue(result.isSuccess)
        val raw = result.getOrThrow()
        assertEquals("NECext", raw.protocolLabel)
        assertEquals(68, raw.pattern.size)
    }

    @Test
    fun parseRawPayload_handlesCommasSpacesAndNegatives() {
        val result = IrManagerHelper.parseRawPayload(38_000, "freq:40000; 9000, -4500, 560, -560")
        assertTrue(result.isSuccess)
        val raw = result.getOrThrow()
        assertEquals(40_000, raw.frequencyHz)
        assertEquals(4, raw.pattern.size)
        assertEquals(4500, raw.pattern[1])
    }

    @Test
    fun flipperIrParser_parsesSampleNecExtAndRawButtons() {
        val result = FlipperIrParser.parse(FlipperIrParser.SAMPLE_FLIPPER_IR, "Samsung_TV.ir")
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()
        assertEquals(7, parsed.buttons.size)
        assertEquals(0, parsed.skippedCount)
        assertEquals(IrFormat.NEC, parsed.buttons.first().format)
        assertEquals("Power", parsed.buttons.first().name)
        assertEquals(IrFormat.RAW, parsed.buttons.last().format)
        // Ensure parsed buttons convert cleanly in IrManagerHelper
        for (btn in parsed.buttons) {
            val encoded = IrManagerHelper.convertPayloadToPattern(btn.format, btn.frequencyHz, btn.payload)
            assertTrue("Failed encoding ${btn.name}: ${encoded.exceptionOrNull()}", encoded.isSuccess)
        }
    }

    @Test
    fun flipperIrParser_supportsSamsung32AndSonySirc() {
        val sample = """
            Filetype: IR signals file
            Version: 1
            name: Power
            type: parsed
            protocol: Samsung32
            address: 07 00 00 00
            command: 02 00 00 00
            #
            name: Sony_Mute
            type: parsed
            protocol: SIRC
            address: 01 00 00 00
            command: 14 00 00 00
        """.trimIndent()
        val parsed = FlipperIrParser.parse(sample, "Mixed.ir").getOrThrow()
        assertEquals(2, parsed.buttons.size)
        assertEquals(38_000, parsed.buttons[0].frequencyHz)
        assertEquals(40_000, parsed.buttons[1].frequencyHz)
        for (btn in parsed.buttons) {
            assertTrue(IrManagerHelper.convertPayloadToPattern(btn.format, btn.frequencyHz, btn.payload).isSuccess)
        }
    }
}
