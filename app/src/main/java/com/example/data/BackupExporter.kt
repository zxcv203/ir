package com.example.data

import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports single remotes to Flipper-IRDB `.ir` format and full library backups to JSON.
 */
object BackupExporter {

    fun exportRemoteToFlipperIr(remote: RemoteWithButtons): String {
        val sb = StringBuilder()
        sb.appendLine("Filetype: IR signals file")
        sb.appendLine("Version: 1")
        sb.appendLine("# Exported from PulseIR: ${remote.device.name} (${remote.device.brand})")

        for (btn in remote.sortedButtons) {
            val converted = IrManagerHelper.convertPayloadToPattern(btn.irFormat, btn.frequencyHz, btn.payload)
            if (converted.isSuccess) {
                sb.appendLine("#")
                val safeName = btn.label.replace(Regex("[^A-Za-z0-9_+\\-]"), "_").ifBlank { "Key" }
                val raw = converted.getOrThrow()
                sb.appendLine("name: $safeName")
                sb.appendLine("type: raw")
                sb.appendLine("frequency: ${raw.frequencyHz}")
                sb.appendLine("duty_cycle: 0.330000")
                sb.appendLine("data: ${raw.pattern.joinToString(" ")}")
            } else {
                sb.appendLine("# Skipped non-IR or unconvertible button: ${btn.label}")
            }
        }
        return sb.toString()
    }

    fun exportLibraryToJson(remotes: List<RemoteWithButtons>): String {
        val root = JSONObject()
        root.put("app", "PulseIR")
        root.put("version", 3)
        root.put("exportedAt", System.currentTimeMillis())

        val arr = JSONArray()
        for (remote in remotes) {
            val rObj = JSONObject()
            rObj.put("name", remote.device.name)
            rObj.put("brand", remote.device.brand)
            rObj.put("type", remote.device.deviceType)
            rObj.put("connectionType", remote.device.connectionType)
            remote.device.hostAddress?.let { rObj.put("hostAddress", it) }
            remote.device.port?.let { rObj.put("port", it) }
            remote.device.wifiBrand?.let { rObj.put("wifiBrand", it) }
            remote.device.bluetoothAddress?.let { rObj.put("bluetoothAddress", it) }
            val bArr = JSONArray()
            for (btn in remote.sortedButtons) {
                val bObj = JSONObject()
                bObj.put("label", btn.label)
                bObj.put("section", btn.section)
                bObj.put("iconKey", btn.iconKey)
                bObj.put("format", btn.format)
                bObj.put("frequencyHz", btn.frequencyHz)
                bObj.put("payload", btn.payload)
                bObj.put("connectionType", btn.connectionType)
                btn.commandKey?.let { bObj.put("commandKey", it) }
                bArr.put(bObj)
            }
            rObj.put("buttons", bArr)
            arr.put(rObj)
        }
        root.put("remotes", arr)
        return root.toString(2)
    }

    fun parseLibraryBackupJson(jsonText: String): Result<List<Pair<RemoteDeviceEntity, List<RemoteButtonEntity>>>> =
        runCatching {
            val root = JSONObject(jsonText)
            val arr = root.getJSONArray("remotes")
            val result = mutableListOf<Pair<RemoteDeviceEntity, List<RemoteButtonEntity>>>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val connType = com.example.transport.ConnectionType.fromString(
                    obj.optString("connectionType", "IR")
                ).name
                val device = RemoteDeviceEntity(
                    name = obj.getString("name"),
                    brand = obj.optString("brand", "Custom"),
                    deviceType = DeviceType.fromString(obj.optString("type")).name,
                    sortOrder = i,
                    connectionType = connType,
                    hostAddress = obj.optString("hostAddress").takeIf { it.isNotBlank() },
                    port = if (obj.has("port")) obj.optInt("port") else null,
                    wifiBrand = obj.optString("wifiBrand").takeIf { it.isNotBlank() },
                    bluetoothAddress = obj.optString("bluetoothAddress").takeIf { it.isNotBlank() }
                )
                val bArr = obj.optJSONArray("buttons")
                val buttons = mutableListOf<RemoteButtonEntity>()
                if (bArr != null) {
                    for (j in 0 until bArr.length()) {
                        val b = bArr.getJSONObject(j)
                        buttons.add(
                            RemoteButtonEntity(
                                deviceId = 0L,
                                label = b.getString("label"),
                                section = ButtonSection.fromString(b.optString("section")).name,
                                iconKey = b.optString("iconKey", "radio"),
                                format = IrFormat.fromString(b.optString("format")).name,
                                frequencyHz = b.optInt("frequencyHz", 38_000),
                                payload = b.getString("payload"),
                                sortOrder = j,
                                connectionType = com.example.transport.ConnectionType.fromString(
                                    b.optString("connectionType", connType)
                                ).name,
                                commandKey = b.optString("commandKey").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
                result.add(device to buttons)
            }
            require(result.isNotEmpty()) { "Backup JSON contains no remotes." }
            result
        }
}
