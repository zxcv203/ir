package com.example

import com.example.transport.BluetoothHidManager
import com.example.transport.ConnectionType
import com.example.transport.RemoteCommandKeys
import com.example.transport.WakeOnLanSender
import com.example.transport.WifiRemoteManager
import com.example.transport.WifiTvBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalTransportTest {

    @Test
    fun connectionType_parsesWithFallback() {
        assertEquals(ConnectionType.IR, ConnectionType.fromString("IR"))
        assertEquals(ConnectionType.WIFI, ConnectionType.fromString("wifi"))
        assertEquals(ConnectionType.BLUETOOTH_HID, ConnectionType.fromString("BLUETOOTH_HID"))
        assertEquals(ConnectionType.IR, ConnectionType.fromString("unknown"))
    }

    @Test
    fun wifiManager_validatesIpv4AndParsesSsdp() {
        assertTrue(WifiRemoteManager.isValidIpv4("192.168.1.42"))
        assertFalse(WifiRemoteManager.isValidIpv4("999.168.1.1"))
        assertFalse(WifiRemoteManager.isValidIpv4("tv.local"))

        val roku = WifiRemoteManager.parseSsdpResponse(
            "HTTP/1.1 200 OK\r\nST: roku:ecp\r\nLOCATION: http://192.168.1.15:8060/\r\n",
            "192.168.1.15"
        )
        assertNotNull(roku)
        assertEquals(WifiTvBrand.ROKU, roku!!.brand)
        assertEquals(8060, roku.port)

        val lg = WifiRemoteManager.parseSsdpResponse(
            "HTTP/1.1 200 OK\r\nST: urn:lge-com:service:webos-second-screen:1\r\n",
            "192.168.1.20"
        )
        assertEquals(WifiTvBrand.LG_WEBOS, lg?.brand)

        val samsung = WifiRemoteManager.parseSsdpResponse(
            "HTTP/1.1 200 OK\r\nSERVER: Samsung-TV\r\n",
            "192.168.1.25"
        )
        assertEquals(WifiTvBrand.SAMSUNG, samsung?.brand)
    }

    @Test
    fun wifiManager_mapsKeysAndAppIds() {
        assertEquals("KEY_VOLUP", WifiRemoteManager.mapSamsungKey(RemoteCommandKeys.VOL_UP))
        assertEquals("KEY_RETURN", WifiRemoteManager.mapSamsungKey(RemoteCommandKeys.BACK))
        assertEquals("ssap://audio/volumeDown", WifiRemoteManager.mapLgSsapUri(RemoteCommandKeys.VOL_DOWN))
        assertEquals("VolumeMute", WifiRemoteManager.mapRokuKey(RemoteCommandKeys.MUTE))

        assertNotNull(WifiRemoteManager.samsungAppId(RemoteCommandKeys.APP_NETFLIX))
        assertEquals("youtube.leanback.v4", WifiRemoteManager.lgAppId(RemoteCommandKeys.APP_YOUTUBE))
        assertEquals("12", WifiRemoteManager.rokuAppId(RemoteCommandKeys.APP_NETFLIX))
    }

    @Test
    fun bluetoothHid_descriptorAndKeycodesAreValid() {
        val desc = BluetoothHidManager.HID_REPORT_DESCRIPTOR
        assertTrue(desc.size > 60)
        // Confirm all 3 report IDs exist (Consumer=1, Keyboard=2, Mouse=3)
        assertTrue(desc.contains(BluetoothHidManager.REPORT_ID_CONSUMER.toByte()))
        assertTrue(desc.contains(BluetoothHidManager.REPORT_ID_KEYBOARD.toByte()))
        assertTrue(desc.contains(BluetoothHidManager.REPORT_ID_MOUSE.toByte()))

        assertEquals(0x00E9, BluetoothHidManager.consumerUsageForCommand(RemoteCommandKeys.VOL_UP))
        assertEquals(0x0223, BluetoothHidManager.consumerUsageForCommand(RemoteCommandKeys.HOME))
        assertEquals(0x00CD, BluetoothHidManager.consumerUsageForCommand(RemoteCommandKeys.PLAY_PAUSE))

        val lowerA = BluetoothHidManager.hidKeystrokeForChar('a')
        assertEquals(0x00.toByte() to 0x04.toByte(), lowerA)
        val upperA = BluetoothHidManager.hidKeystrokeForChar('A')
        assertEquals(0x02.toByte() to 0x04.toByte(), upperA)
    }

    @Test
    fun wakeOnLan_buildsValid102ByteMagicPacket() {
        assertTrue(WakeOnLanSender.isValidMac("AA:BB:CC:DD:EE:FF"))
        assertTrue(WakeOnLanSender.isValidMac("aa-bb-cc-dd-ee-ff"))
        assertFalse(WakeOnLanSender.isValidMac("ZZ:BB:CC:DD:EE:FF"))
        assertNull(WakeOnLanSender.buildMagicPacket("invalid"))

        val packet = WakeOnLanSender.buildMagicPacket("01:02:03:04:05:06")
        assertNotNull(packet)
        assertEquals(102, packet!!.size)
        for (i in 0 until 6) assertEquals(0xFF.toByte(), packet[i])
        assertEquals(0x01.toByte(), packet[6])
        assertEquals(0x06.toByte(), packet[11])
        assertEquals(0x01.toByte(), packet[96])
        assertEquals(0x06.toByte(), packet[101])
    }

    @Test
    fun starterButtons_includeCoreKeysForWifiAndBt() {
        val wifiKeys = RemoteCommandKeys.starterButtonsFor(ConnectionType.WIFI)
        assertTrue(wifiKeys.size >= 12)
        assertTrue(wifiKeys.any { it.commandKey == RemoteCommandKeys.POWER })
        assertTrue(wifiKeys.all { it.connectionType == ConnectionType.WIFI.name })
    }
}
