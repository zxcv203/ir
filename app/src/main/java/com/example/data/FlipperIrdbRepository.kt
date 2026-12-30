package com.example.data

import com.example.ir.DeviceType
import com.example.ir.FlipperIrParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Progress snapshot emitted during batch downloading of multiple `.ir` remotes into Room.
 */
data class BatchDownloadProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentName: String,
    val savedCount: Int,
    val failedCount: Int
)

/**
 * Fetches the live public Flipper-IRDB catalog (`Lucaslhm/Flipper-IRDB`) from GitHub,
 * persists the entire searchable device index inside Room for offline browsing, and
 * downloads full `.ir` button files directly into the app's offline remotes database.
 */
class FlipperIrdbRepository(
    private val dao: RemoteDao
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    val catalogEntries: Flow<List<IrdbEntryEntity>> = dao.observeAllIrdbEntries()

    suspend fun getCachedCount(): Int = withContext(Dispatchers.IO) {
        dao.getIrdbEntryCount()
    }

    /**
     * Pulls the complete recursive GitHub tree for `Lucaslhm/Flipper-IRDB` in a single request
     * and inserts every `.ir` file entry into Room so all categories, brands, and models are
     * searchable offline inside the app.
     */
    suspend fun syncFullIndex(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(TREE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PulseIR-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 403) {
                    error("GitHub API rate limit reached. Try again shortly.")
                }
                if (!response.isSuccessful) {
                    error("Failed to fetch IRDB index (HTTP ${response.code}).")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tree = json.getJSONArray("tree")
                val entries = ArrayList<IrdbEntryEntity>(tree.length())

                for (i in 0 until tree.length()) {
                    val item = tree.getJSONObject(i)
                    if (item.optString("type") != "blob") continue
                    val path = item.optString("path")
                    if (!path.endsWith(".ir", ignoreCase = true)) continue
                    // Skip hidden or non-device utility folders
                    if (path.startsWith(".") || path.startsWith("_")) continue

                    val parts = path.split("/")
                    if (parts.size < 2) continue

                    val category = parts[0]
                    val brand = if (parts.size >= 3) {
                        parts[1].replace('_', ' ')
                    } else {
                        "Generic"
                    }
                    val fileName = parts.last().removeSuffix(".ir").removeSuffix(".IR")
                    val modelName = fileName
                        .replace('_', ' ')
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .ifBlank { fileName }

                    entries.add(
                        IrdbEntryEntity(
                            path = path,
                            category = category,
                            brand = brand,
                            modelName = modelName,
                            deviceType = mapCategoryToDeviceType(category).name
                        )
                    )
                }

                require(entries.isNotEmpty()) {
                    "No .ir device files found in Flipper-IRDB repository."
                }

                // Batch insert in chunks so Room stays fast and responsive
                entries.chunked(500).forEach { chunk ->
                    dao.insertIrdbEntriesIgnoreExisting(chunk)
                }
                entries.size
            }
        }
    }

    /**
     * Downloads a single `.ir` file from `raw.githubusercontent.com`, parses it with
     * [FlipperIrParser], saves the full remote + buttons into Room, and marks the catalog
     * entry as downloaded.
     */
    suspend fun downloadAndSaveEntry(entry: IrdbEntryEntity): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedPath = entry.path.split("/").joinToString("/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
            val url = "$RAW_BASE_URL/$encodedPath"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PulseIR-Android")
                .build()

            val irContent = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Download failed (HTTP ${response.code}).")
                }
                response.body?.string().orEmpty()
            }

            val parsed = FlipperIrParser.parse(irContent, entry.modelName).getOrThrow()
            val existingCount = dao.getRemoteCount()
            val device = RemoteDeviceEntity(
                name = entry.modelName,
                brand = entry.brand,
                deviceType = entry.deviceType,
                sortOrder = existingCount
            )
            val buttonEntities = parsed.buttons.mapIndexed { index, btn ->
                RemoteButtonEntity(
                    deviceId = 0L,
                    label = btn.name,
                    section = btn.section.name,
                    iconKey = btn.iconKey,
                    format = btn.format.name,
                    frequencyHz = btn.frequencyHz,
                    payload = btn.payload,
                    sortOrder = index
                )
            }
            val remoteId = dao.insertRemoteWithButtons(device, buttonEntities)
            dao.markIrdbDownloaded(entry.path, remoteId, buttonEntities.size)
            remoteId
        }
    }

    private fun mapCategoryToDeviceType(category: String): DeviceType {
        val lower = category.lowercase()
        return when {
            lower.contains("ac") || lower.contains("air") || lower.contains("fan") ||
                lower.contains("heater") || lower.contains("humidifier") || lower.contains("purifier") ->
                DeviceType.AC
            lower.contains("audio") || lower.contains("receiver") || lower.contains("soundbar") ||
                lower.contains("speaker") || lower.contains("amp") || lower.contains("stereo") ||
                lower.contains("hi-fi") ->
                DeviceType.RECEIVER
            else -> DeviceType.TV
        }
    }

    companion object {
        private const val TREE_API_URL =
            "https://api.github.com/repos/Lucaslhm/Flipper-IRDB/git/trees/main?recursive=1"
        private const val RAW_BASE_URL =
            "https://raw.githubusercontent.com/Lucaslhm/Flipper-IRDB/main"
    }
}
