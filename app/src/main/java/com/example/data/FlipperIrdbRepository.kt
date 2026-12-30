package com.example.data

import com.example.ir.DeviceType
import com.example.ir.FlipperIrParser
import com.example.ir.FlipperParseResult
import com.example.ir.IrdbCsvParser
import com.example.ir.IrdbSource
import com.example.ir.LircConfParser
import com.example.ir.ParsedFlipperButton
import com.example.ir.SmartIrBroadlinkDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Progress snapshot emitted during batch downloading of multiple remotes into Room.
 */
data class BatchDownloadProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentName: String,
    val savedCount: Int,
    val failedCount: Int
)

/**
 * Unified multi-source IR database repository syncing all 4 public GitHub repositories:
 * 1. `Lucaslhm/Flipper-IRDB` (`.ir`)
 * 2. `probonopd/irdb` (`.csv`)
 * 3. `smartHomeHub/SmartIR` (Broadlink Base64 `.json`)
 * 4. `jpmikkers/lirc-remotes` (`.lircd.conf`)
 */
class FlipperIrdbRepository(
    private val dao: RemoteDao
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    val catalogEntries: Flow<List<IrdbEntryEntity>> = dao.observeAllIrdbEntries()

    suspend fun getCachedCount(): Int = withContext(Dispatchers.IO) {
        dao.getIrdbEntryCount()
    }

    /**
     * Syncs the specified source (or all 4 sources when [source] is null) into Room.
     */
    suspend fun syncSources(
        source: IrdbSource? = null,
        onProgress: (String) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        val targets = if (source != null) listOf(source) else IrdbSource.entries
        var totalAdded = 0
        val errors = mutableListOf<String>()

        for (target in targets) {
            onProgress(target.displayName)
            val res = when (target) {
                IrdbSource.FLIPPER -> syncFlipperIrdb()
                IrdbSource.IRDB -> syncProbonopdIrdb()
                IrdbSource.SMARTIR -> syncSmartIr()
                IrdbSource.LIRC -> syncLircRemotes()
            }
            res.fold(
                onSuccess = { count -> totalAdded += count },
                onFailure = { err -> errors.add("${target.displayName}: ${err.message}") }
            )
        }

        if (totalAdded > 0 || errors.isEmpty()) {
            Result.success(totalAdded)
        } else {
            Result.failure(IllegalStateException(errors.first()))
        }
    }

    suspend fun syncFullIndex(): Result<Int> = syncSources(source = null)

    private fun fetchTreeJson(repo: String, branch: String): JSONObject {
        val url = "https://api.github.com/repos/$repo/git/trees/$branch?recursive=1"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PulseIR-Android")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 403) error("GitHub API rate limit reached. Try again later.")
            if (!response.isSuccessful) error("HTTP ${response.code} for $repo")
            return JSONObject(response.body?.string().orEmpty())
        }
    }

    private suspend fun syncFlipperIrdb(): Result<Int> = runCatching {
        val tree = fetchTreeJson(FLIPPER_REPO, "main").getJSONArray("tree")
        val entries = ArrayList<IrdbEntryEntity>(tree.length() / 2)
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            if (item.optString("type") != "blob") continue
            val path = item.optString("path")
            if (!path.endsWith(".ir", ignoreCase = true) || path.startsWith(".") || path.startsWith("_")) continue
            val parts = path.split("/")
            if (parts.size < 2) continue
            val category = parts[0]
            val brand = if (parts.size >= 3) parts[1].replace('_', ' ') else "Generic"
            val modelName = parts.last().removeSuffix(".ir").removeSuffix(".IR")
                .replace('_', ' ').trim().ifBlank { parts.last() }
            entries.add(
                IrdbEntryEntity(
                    path = path,
                    category = category,
                    brand = brand,
                    modelName = modelName,
                    deviceType = mapCategoryToDeviceType(category).name,
                    source = IrdbSource.FLIPPER.name
                )
            )
        }
        saveChunked(entries)
        entries.size
    }

    private suspend fun syncProbonopdIrdb(): Result<Int> = runCatching {
        val tree = fetchTreeJson(IRDB_REPO, "master").getJSONArray("tree")
        val entries = ArrayList<IrdbEntryEntity>(tree.length() / 2)
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            if (item.optString("type") != "blob") continue
            val path = item.optString("path")
            if (!path.startsWith("codes/") || !path.endsWith(".csv", ignoreCase = true)) continue
            val parts = path.split("/")
            // Expected: codes/<Brand>/<DeviceType>/<file.csv>
            if (parts.size < 4) continue
            val brand = parts[1].replace('_', ' ')
            val category = parts[2]
            val codeFile = parts.last().removeSuffix(".csv")
            val modelName = "$brand ${category.replace('_', ' ')} ($codeFile)"
            entries.add(
                IrdbEntryEntity(
                    path = "IRDB:$path",
                    category = category,
                    brand = brand,
                    modelName = modelName,
                    deviceType = mapCategoryToDeviceType(category).name,
                    source = IrdbSource.IRDB.name
                )
            )
        }
        saveChunked(entries)
        entries.size
    }

    private suspend fun syncSmartIr(): Result<Int> = runCatching {
        val tree = fetchTreeJson(SMARTIR_REPO, "master").getJSONArray("tree")
        val entries = ArrayList<IrdbEntryEntity>()
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            if (item.optString("type") != "blob") continue
            val path = item.optString("path")
            if (!path.startsWith("codes/") || !path.endsWith(".json", ignoreCase = true)) continue
            val parts = path.split("/")
            if (parts.size < 3) continue
            val rawCat = parts[1]
            val category = when (rawCat.lowercase()) {
                "climate" -> "ACs"
                "fan" -> "Fans"
                "media_player" -> "TVs"
                else -> rawCat
            }
            val codeId = parts.last().removeSuffix(".json")
            entries.add(
                IrdbEntryEntity(
                    path = "SMARTIR:$path",
                    category = category,
                    brand = "SmartIR",
                    modelName = "${rawCat.replace('_', ' ').replaceFirstChar(Char::uppercase)} #$codeId",
                    deviceType = mapCategoryToDeviceType(category).name,
                    source = IrdbSource.SMARTIR.name
                )
            )
        }
        saveChunked(entries)
        entries.size
    }

    private suspend fun syncLircRemotes(): Result<Int> = runCatching {
        val (repo, branch) = try {
            val j = fetchTreeJson(LIRC_REPO, "master")
            if (j.getJSONArray("tree").length() > 0) LIRC_REPO to "master" else LIRC_FALLBACK_REPO to "master"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            LIRC_FALLBACK_REPO to "master"
        }
        val tree = fetchTreeJson(repo, branch).getJSONArray("tree")
        val entries = ArrayList<IrdbEntryEntity>()
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            if (item.optString("type") != "blob") continue
            val path = item.optString("path")
            val lower = path.lowercase()
            val isLircConf = lower.endsWith(".lircd.conf") || lower.contains("lircd.conf.")
            if (!isLircConf) continue
            val parts = path.split("/")
            val brand = if (parts.size >= 2) parts[parts.size - 2].replace('_', ' ') else "LIRC"
            val modelName = parts.last()
                .removeSuffix(".lircd.conf")
                .removePrefix("lircd.conf.")
                .replace('_', ' ')
                .trim()
                .ifBlank { parts.last() }
            entries.add(
                IrdbEntryEntity(
                    path = "LIRC:$repo@$branch|$path",
                    category = "LIRC_Archive",
                    brand = brand.replaceFirstChar(Char::uppercase),
                    modelName = modelName,
                    deviceType = DeviceType.TV.name,
                    source = IrdbSource.LIRC.name
                )
            )
        }
        saveChunked(entries)
        entries.size
    }

    private suspend fun saveChunked(entries: List<IrdbEntryEntity>) {
        if (entries.isEmpty()) return
        entries.chunked(500).forEach { chunk ->
            dao.insertIrdbEntriesIgnoreExisting(chunk)
        }
    }

    /**
     * Fetches and parses an [IrdbEntryEntity] into a [FlipperParseResult] without saving yet
     * (used by both the downloader and the **Auto-Finder** power tester).
     */
    suspend fun fetchAndParseEntry(entry: IrdbEntryEntity): Result<FlipperParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveRawUrl(entry)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PulseIR-Android")
                .build()
            val body = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Download failed (HTTP ${response.code}).")
                response.body?.string().orEmpty()
            }
            when (entry.irdbSource) {
                IrdbSource.FLIPPER -> FlipperIrParser.parse(body, entry.modelName).getOrThrow()
                IrdbSource.IRDB -> IrdbCsvParser.parse(body, entry.modelName).getOrThrow()
                IrdbSource.SMARTIR -> SmartIrBroadlinkDecoder.parseSmartIrJson(body, entry.modelName).getOrThrow()
                IrdbSource.LIRC -> LircConfParser.parse(body, entry.modelName).getOrThrow()
            }
        }
    }

    /**
     * Downloads a single entry from its source repository, saves it to Room, and marks it saved.
     */
    suspend fun downloadAndSaveEntry(entry: IrdbEntryEntity): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = fetchAndParseEntry(entry).getOrThrow()
            saveParsedRemote(entry, parsed)
        }
    }

    /**
     * Saves an already-fetched [FlipperParseResult] (e.g., when Auto-Finder matches a device!).
     */
    suspend fun saveParsedRemote(entry: IrdbEntryEntity, parsed: FlipperParseResult): Long = withContext(Dispatchers.IO) {
        val existingCount = dao.getRemoteCount()
        val device = RemoteDeviceEntity(
            name = parsed.suggestedName.ifBlank { entry.modelName },
            brand = parsed.suggestedBrand.ifBlank { entry.brand },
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

    private fun resolveRawUrl(entry: IrdbEntryEntity): String {
        return when (entry.irdbSource) {
            IrdbSource.FLIPPER -> {
                val enc = encodePath(entry.path)
                "https://raw.githubusercontent.com/$FLIPPER_REPO/main/$enc"
            }
            IrdbSource.IRDB -> {
                val rel = entry.path.removePrefix("IRDB:")
                "https://raw.githubusercontent.com/$IRDB_REPO/master/${encodePath(rel)}"
            }
            IrdbSource.SMARTIR -> {
                val rel = entry.path.removePrefix("SMARTIR:")
                "https://raw.githubusercontent.com/$SMARTIR_REPO/master/${encodePath(rel)}"
            }
            IrdbSource.LIRC -> {
                val stripped = entry.path.removePrefix("LIRC:")
                val meta = stripped.substringBefore("|")
                val rel = stripped.substringAfter("|")
                val repo = meta.substringBefore("@")
                val branch = meta.substringAfter("@", "master")
                "https://raw.githubusercontent.com/$repo/$branch/${encodePath(rel)}"
            }
        }
    }

    private fun encodePath(path: String): String {
        return path.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
    }

    private fun mapCategoryToDeviceType(category: String): DeviceType {
        val lower = category.lowercase()
        return when {
            lower.contains("ac") || lower.contains("air") || lower.contains("fan") ||
                lower.contains("heater") || lower.contains("humidifier") || lower.contains("purifier") ||
                lower.contains("climate") -> DeviceType.AC
            lower.contains("audio") || lower.contains("receiver") || lower.contains("soundbar") ||
                lower.contains("speaker") || lower.contains("amp") || lower.contains("stereo") ||
                lower.contains("hi-fi") -> DeviceType.RECEIVER
            else -> DeviceType.TV
        }
    }

    companion object {
        private const val FLIPPER_REPO = "Lucaslhm/Flipper-IRDB"
        private const val IRDB_REPO = "probonopd/irdb"
        private const val SMARTIR_REPO = "smartHomeHub/SmartIR"
        private const val LIRC_REPO = "jpmikkers/lirc-remotes"
        private const val LIRC_FALLBACK_REPO = "abandonware/lirc"
    }
}
