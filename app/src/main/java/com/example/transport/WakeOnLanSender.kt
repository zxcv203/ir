package com.example.transport

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Sends genuine **Wake-on-LAN (WoL)** UDP magic packets (`6×0xFF` + `16×MAC`)
 * on ports `9` and `7` to wake Samsung/LG Smart TVs or PCs from deep sleep.
 */
object WakeOnLanSender {

    private const val WOL_PORT_PRIMARY = 9
    private const val WOL_PORT_SECONDARY = 7

    fun isValidMac(mac: String): Boolean = parseMacBytes(mac) != null

    internal fun parseMacBytes(mac: String): ByteArray? {
        val cleaned = mac.trim().replace("-", ":").replace(".", ":")
        val hexParts = cleaned.split(":").filter { it.isNotEmpty() }
        val rawHex = if (hexParts.size == 6) {
            hexParts
        } else {
            val compact = mac.trim().replace(":", "").replace("-", "").replace(".", "")
            if (compact.length != 12) return null
            compact.chunked(2)
        }
        if (rawHex.size != 6) return null
        val bytes = ByteArray(6)
        for (i in 0 until 6) {
            val v = rawHex[i].toIntOrNull(16) ?: return null
            if (v !in 0..255) return null
            bytes[i] = v.toByte()
        }
        return bytes
    }

    internal fun buildMagicPacket(mac: String): ByteArray? {
        val macBytes = parseMacBytes(mac) ?: return null
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (repeat in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + repeat * 6, 6)
        }
        return packet
    }

    suspend fun sendMagicPacket(macAddress: String, hostHintIp: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val packetBytes = buildMagicPacket(macAddress)
                    ?: error("Invalid MAC address (use AA:BB:CC:DD:EE:FF).")
                val targets = buildSet {
                    add("255.255.255.255")
                    if (!hostHintIp.isNullOrBlank()) {
                        val octets = hostHintIp.trim().split(".")
                        if (octets.size == 4) add("${octets[0]}.${octets[1]}.${octets[2]}.255")
                    }
                }
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    for (target in targets) {
                        val addr = InetAddress.getByName(target)
                        for (port in listOf(WOL_PORT_PRIMARY, WOL_PORT_SECONDARY)) {
                            socket.send(DatagramPacket(packetBytes, packetBytes.size, addr, port))
                        }
                    }
                }
                "Magic packet sent to ${macAddress.uppercase()}"
            }
        }
}
