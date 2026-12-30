package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.transport.ConnectionType
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates and decodes compact offline QR payloads for sharing a single remote
 * (IR, Wi-Fi, or Bluetooth HID) between phones with zero cloud or camera permission.
 */
object QrShareHelper {

    fun encodeRemoteToShareJson(remote: RemoteWithButtons): String {
        val obj = JSONObject()
        obj.put("pulse", 1)
        obj.put("n", remote.device.name)
        obj.put("b", remote.device.brand)
        obj.put("t", remote.device.deviceType)
        obj.put("c", remote.device.connectionType)
        obj.put("r", remote.device.roomTag)
        remote.device.hostAddress?.let { obj.put("h", it) }
        remote.device.port?.let { obj.put("p", it) }
        remote.device.wifiBrand?.let { obj.put("wb", it) }
        remote.device.macAddress?.let { obj.put("m", it) }
        remote.device.bluetoothAddress?.let { obj.put("bt", it) }

        val btns = JSONArray()
        var approxBytes = obj.toString().toByteArray(Charsets.UTF_8).size + 16
        for (btn in remote.sortedButtons.take(24)) {
            val b = JSONObject()
            b.put("l", btn.label)
            b.put("s", btn.section)
            b.put("i", btn.iconKey)
            b.put("f", btn.format)
            b.put("q", btn.frequencyHz)
            // Keep QR payload compact if raw payload is huge
            b.put("d", if (btn.payload.length > 160) btn.payload.take(160) else btn.payload)
            btn.commandKey?.let { b.put("k", it) }
            val entryBytes = b.toString().toByteArray(Charsets.UTF_8).size + 1
            if (approxBytes + entryBytes > 2200) break
            btns.put(b)
            approxBytes += entryBytes
        }
        obj.put("keys", btns)
        return obj.toString()
    }

    fun decodeShareJson(raw: String): Result<Pair<RemoteDeviceEntity, List<RemoteButtonEntity>>> = runCatching {
        val obj = JSONObject(raw.trim())
        val conn = ConnectionType.fromString(obj.optString("c", "IR")).name
        val device = RemoteDeviceEntity(
            name = obj.optString("n", "Shared Remote"),
            brand = obj.optString("b", "Shared"),
            deviceType = DeviceType.fromString(obj.optString("t")).name,
            connectionType = conn,
            roomTag = obj.optString("r", "Living Room"),
            hostAddress = obj.optString("h").takeIf { it.isNotBlank() },
            port = if (obj.has("p")) obj.optInt("p") else null,
            wifiBrand = obj.optString("wb").takeIf { it.isNotBlank() },
            macAddress = obj.optString("m").takeIf { it.isNotBlank() },
            bluetoothAddress = obj.optString("bt").takeIf { it.isNotBlank() }
        )
        val arr = obj.optJSONArray("keys") ?: JSONArray()
        val buttons = mutableListOf<RemoteButtonEntity>()
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            buttons.add(
                RemoteButtonEntity(
                    deviceId = 0L,
                    label = b.optString("l", "Key ${i + 1}"),
                    section = ButtonSection.fromString(b.optString("s")).name,
                    iconKey = b.optString("i", "radio"),
                    format = IrFormat.fromString(b.optString("f")).name,
                    frequencyHz = b.optInt("q", 38_000),
                    payload = b.optString("d", "04:08"),
                    sortOrder = i,
                    connectionType = conn,
                    commandKey = b.optString("k").takeIf { it.isNotBlank() }
                )
            )
        }
        device to buttons
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return runCatching {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    pixels[y * sizePx + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    fun decodeQrFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Could not open selected image.")
        val bitmap = stream.use { BitmapFactory.decodeStream(it) }
            ?: error("Selected file is not a valid image.")
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        MultiFormatReader().decode(binary).text
    }
}
