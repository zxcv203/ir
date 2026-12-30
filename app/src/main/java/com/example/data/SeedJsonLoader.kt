package com.example.data

import android.content.Context
import org.json.JSONObject

/**
 * Loads the bundled `assets/default_remotes.json` seed file into domain entity pairs.
 */
object SeedJsonLoader {
    private const val SEED_ASSET_NAME = "default_remotes.json"

    fun loadSeedRemotes(context: Context): List<Pair<RemoteDeviceEntity, List<RemoteButtonEntity>>> {
        val rawJson = context.assets.open(SEED_ASSET_NAME).bufferedReader().use { it.readText() }
        val root = JSONObject(rawJson)
        val remotesArray = root.getJSONArray("remotes")
        val results = mutableListOf<Pair<RemoteDeviceEntity, List<RemoteButtonEntity>>>()

        for (i in 0 until remotesArray.length()) {
            val obj = remotesArray.getJSONObject(i)
            val device = RemoteDeviceEntity(
                name = obj.getString("name"),
                brand = obj.getString("brand"),
                deviceType = obj.getString("type"),
                sortOrder = i
            )
            val buttonsArray = obj.optJSONArray("buttons")
            val buttons = mutableListOf<RemoteButtonEntity>()
            if (buttonsArray != null) {
                for (j in 0 until buttonsArray.length()) {
                    val b = buttonsArray.getJSONObject(j)
                    buttons.add(
                        RemoteButtonEntity(
                            deviceId = 0L,
                            label = b.getString("label"),
                            section = b.optString("section", "CUSTOM"),
                            iconKey = b.optString("iconKey", "radio"),
                            format = b.optString("format", "NEC"),
                            frequencyHz = b.optInt("frequencyHz", 38_000),
                            payload = b.getString("payload"),
                            sortOrder = j
                        )
                    )
                }
            }
            results.add(device to buttons)
        }
        return results
    }
}
