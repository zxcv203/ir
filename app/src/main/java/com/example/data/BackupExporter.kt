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
            sb.appendLine("#")
            val safeName = btn.label.replace(Regex("[^A-Za-z0-9_+\\-]"), "_").ifBlank { "Key" }
            sb.appendLine("name: $safeName")
            val converted = IrManagerHelper.convertPayloadToPattern(btn.irFormat, btn.frequencyHz, btn.payload)
            if (converted.isSuccess) {
                val raw = converted.getOrThrow()
                sb.appendLine("type: raw")
                sb.appendLine("frequency: ${raw.frequencyHz}")
                sb.appendLine("duty_cycle: 0.330000")
                sb.appendLine("data: ${raw.pattern.joinToString(" ")}")
            } else {
                sb.appendLine("type: raw")
                sb.appendLine("frequency: ${btn.frequencyHz}")
                sb.appendLine("duty_cycle: 0.330000")
                sb.appendLine("data: 9000 4500 562 562")
            }
        }
        return sb.toString()
    }

    fun exportLibraryToJson(remotes: List<RemoteWithButtons>): String {
        val root = JSONObject()
        root.put("app", "PulseIR")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val arr = JSONArray()
        for (remote in remotes) {
            val rObj = JSONObject()
            rObj.put("name", remote.device.name)
            rObj.put("brand", remote.device.brand)
            rObj.put("type", remote.device.deviceType)
            val bArr = JSONArray()
            for (btn in remote.sortedButtons) {
                val bObj = JSONObject()
                bObj.put("label", btn.label)
                bObj.put("section", btn.section)
                bObj.put("iconKey", btn.iconKey)
                bObj.put("format", btn.format)
                bObj.put("frequencyHz", btn.frequencyHz)
                bObj.put("payload", btn.payload)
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
                val device = RemoteDeviceEntity(
                    name = obj.getString("name"),
                    brand = obj.optString("brand", "Custom"),
                    deviceType = DeviceType.fromString(obj.optString("type")).name,
                    sortOrder = i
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
                                sortOrder = j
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
