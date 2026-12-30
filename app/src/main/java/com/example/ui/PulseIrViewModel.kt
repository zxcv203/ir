package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppPrefs
import com.example.data.BatchDownloadProgress
import com.example.data.FlipperIrdbRepository
import com.example.data.IrdbEntryEntity
import com.example.data.MacroStepEntity
import com.example.data.MacroWithSteps
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteRepository
import com.example.data.RemoteWithButtons
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import com.example.ir.IrTransmissionResult
import com.example.ir.IrdbSource
import com.example.ir.ParsedFlipperButton
import com.example.ui.screens.AutoFinderState
import com.example.widget.PulseIrWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI-local AC display state updated when user taps Temp +/- or Mode on an AC deck.
 */
data class AcDisplayState(
    val targetTempC: Int = 22,
    val modeLabel: String = "COOL",
    val fanLabel: String = "AUTO",
    val powerOn: Boolean = true
)

/**
 * State for the unified multi-source Device Database catalog tab.
 */
data class IrdbUiState(
    val totalCachedCount: Int = 0,
    val downloadedCount: Int = 0,
    val isSyncingIndex: Boolean = false,
    val syncingSourceLabel: String? = null,
    val syncError: String? = null,
    val searchQuery: String = "",
    val selectedSource: IrdbSource? = null,
    val sourceCounts: Map<IrdbSource, Int> = emptyMap(),
    val selectedCategory: String? = null,
    val selectedBrand: String? = null,
    val categories: List<String> = emptyList(),
    val brandsForCategory: List<String> = emptyList(),
    val allBrands: List<String> = emptyList(),
    val filteredEntries: List<IrdbEntryEntity> = emptyList(),
    val downloadingPaths: Set<String> = emptySet(),
    val batchProgress: BatchDownloadProgress? = null
)

data class PulseIrUiState(
    val isLoading: Boolean = true,
    val hasIrEmitter: Boolean = false,
    val carrierRangeLabel: String? = null,
    val languageCode: String = "system",
    val remotes: List<RemoteWithButtons> = emptyList(),
    val filteredRemotes: List<RemoteWithButtons> = emptyList(),
    val macros: List<MacroWithSteps> = emptyList(),
    val isRunningMacroId: Long? = null,
    val activeFilter: DeviceType? = null,
    val selectedDeviceId: Long? = null,
    val lastTransmission: IrTransmissionResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val acStates: Map<Long, AcDisplayState> = emptyMap(),
    val irdb: IrdbUiState = IrdbUiState(),
    val autoFinder: AutoFinderState = AutoFinderState()
) {
    val selectedRemote: RemoteWithButtons?
        get() = remotes.firstOrNull { it.device.id == selectedDeviceId }
}

private data class TransientState(
    val isLoading: Boolean = true,
    val languageCode: String = "system",
    val activeFilter: DeviceType? = null,
    val selectedDeviceId: Long? = null,
    val lastTransmission: IrTransmissionResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val isRunningMacroId: Long? = null,
    val acStates: Map<Long, AcDisplayState> = emptyMap()
)

private data class IrdbFilterState(
    val isSyncingIndex: Boolean = false,
    val syncingSourceLabel: String? = null,
    val syncError: String? = null,
    val searchQuery: String = "",
    val selectedSource: IrdbSource? = null,
    val selectedCategory: String? = null,
    val selectedBrand: String? = null,
    val downloadingPaths: Set<String> = emptySet(),
    val batchProgress: BatchDownloadProgress? = null
)

class PulseIrViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(application)
    private val repository = RemoteRepository(application, database.remoteDao())
    private val irdbRepository = FlipperIrdbRepository(database.remoteDao())
    private val irHelper = IrManagerHelper(application)

    private val hasEmitter: Boolean = irHelper.hasIrEmitter()
    private val carrierRange: String? = irHelper.carrierFrequencySummary()

    private val transientState = MutableStateFlow(
        TransientState(languageCode = AppPrefs.getLanguageCode(appContext))
    )
    private val irdbFilterState = MutableStateFlow(IrdbFilterState())
    private val autoFinderState = MutableStateFlow(AutoFinderState())
    private var batchJob: Job? = null
    private var autoFinderJob: Job? = null
    private var allEntriesSnapshot: List<IrdbEntryEntity> = emptyList()

    private val irdbUiState: StateFlow<IrdbUiState> = combine(
        irdbRepository.catalogEntries,
        irdbFilterState
    ) { entries, filter ->
        allEntriesSnapshot = entries
        val sourceCounts = IrdbSource.entries.associateWith { src ->
            entries.count { it.irdbSource == src }
        }
        val bySource = if (filter.selectedSource == null) {
            entries
        } else {
            entries.filter { it.irdbSource == filter.selectedSource }
        }
        val categories = bySource.map { it.category }.distinct().sorted()
        val effectiveCategory = filter.selectedCategory?.takeIf { it in categories }
        val byCategory = if (effectiveCategory == null) {
            bySource
        } else {
            bySource.filter { it.category == effectiveCategory }
        }
        val brands = byCategory.map { it.brand }.distinct().sorted()
        val allBrands = entries.map { it.brand }.distinct().sorted()
        val effectiveBrand = filter.selectedBrand?.takeIf { it in brands }
        val byBrand = if (effectiveBrand == null) {
            byCategory
        } else {
            byCategory.filter { it.brand == effectiveBrand }
        }
        val query = filter.searchQuery.trim()
        val filtered = if (query.isEmpty()) {
            byBrand
        } else {
            byBrand.filter {
                it.modelName.contains(query, ignoreCase = true) ||
                    it.brand.contains(query, ignoreCase = true) ||
                    it.displayCategory.contains(query, ignoreCase = true)
            }
        }
        IrdbUiState(
            totalCachedCount = entries.size,
            downloadedCount = entries.count { it.isDownloaded },
            isSyncingIndex = filter.isSyncingIndex,
            syncingSourceLabel = filter.syncingSourceLabel,
            syncError = filter.syncError,
            searchQuery = filter.searchQuery,
            selectedSource = filter.selectedSource,
            sourceCounts = sourceCounts,
            selectedCategory = effectiveCategory,
            selectedBrand = effectiveBrand,
            categories = categories,
            brandsForCategory = brands,
            allBrands = allBrands,
            filteredEntries = filtered,
            downloadingPaths = filter.downloadingPaths,
            batchProgress = filter.batchProgress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IrdbUiState()
    )

    val uiState: StateFlow<PulseIrUiState> = combine(
        repository.allRemotes,
        repository.allMacros,
        transientState,
        irdbUiState,
        autoFinderState
    ) { remotes, macros, transient, irdb, finder ->
        val filtered = if (transient.activeFilter == null) {
            remotes
        } else {
            remotes.filter { it.device.type == transient.activeFilter }
        }
        PulseIrUiState(
            isLoading = transient.isLoading && remotes.isEmpty(),
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange,
            languageCode = transient.languageCode,
            remotes = remotes,
            filteredRemotes = filtered,
            macros = macros,
            isRunningMacroId = transient.isRunningMacroId,
            activeFilter = transient.activeFilter,
            selectedDeviceId = transient.selectedDeviceId,
            lastTransmission = transient.lastTransmission,
            pulseSequenceId = transient.pulseSequenceId,
            snackbarMessage = transient.snackbarMessage,
            acStates = transient.acStates,
            irdb = irdb,
            autoFinder = finder
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PulseIrUiState(
            isLoading = true,
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange,
            languageCode = AppPrefs.getLanguageCode(appContext)
        )
    )

    init {
        viewModelScope.launch {
            repository.seedIfEmpty()
            transientState.update { it.copy(isLoading = false) }
            PulseIrWidgetProvider.requestUpdateAll(appContext)
        }
    }

    fun setLanguage(code: String) {
        AppPrefs.setLanguageCode(appContext, code)
        transientState.update { it.copy(languageCode = code) }
    }

    fun showMessage(msg: String) {
        transientState.update { it.copy(snackbarMessage = msg) }
    }

    fun setFilter(filter: DeviceType?) {
        transientState.update { it.copy(activeFilter = filter) }
    }

    fun selectRemote(deviceId: Long?) {
        transientState.update { it.copy(selectedDeviceId = deviceId) }
        if (deviceId != null && deviceId > 0L) {
            AppPrefs.setActiveRemoteId(appContext, deviceId)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
        }
    }

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }

    fun transmitButton(button: RemoteButtonEntity) {
        val result = irHelper.transmitButton(
            label = button.label,
            format = button.irFormat,
            frequencyHz = button.frequencyHz,
            payload = button.payload
        )
        transientState.update { state ->
            val updatedAcStates = updateAcPreviewState(state.acStates, button)
            state.copy(
                lastTransmission = result,
                pulseSequenceId = state.pulseSequenceId + 1L,
                acStates = updatedAcStates,
                snackbarMessage = if (result is IrTransmissionResult.Error) {
                    "${result.buttonLabel}: ${result.message}"
                } else {
                    null
                }
            )
        }
    }

    private fun updateAcPreviewState(
        current: Map<Long, AcDisplayState>,
        button: RemoteButtonEntity
    ): Map<Long, AcDisplayState> {
        val ac = current[button.deviceId] ?: AcDisplayState()
        val label = button.label.lowercase()
        val next = when {
            button.buttonSection == ButtonSection.TEMP_UP || label.contains("temp +") || label.contains("temp+") ->
                ac.copy(targetTempC = (ac.targetTempC + 1).coerceAtMost(30), powerOn = true)
            button.buttonSection == ButtonSection.TEMP_DOWN || label.contains("temp -") || label.contains("temp-") ->
                ac.copy(targetTempC = (ac.targetTempC - 1).coerceAtLeast(16), powerOn = true)
            button.buttonSection == ButtonSection.POWER ->
                ac.copy(powerOn = !ac.powerOn)
            label.contains("mode") -> {
                val modes = listOf("COOL", "HEAT", "DRY", "FAN", "AUTO")
                val nextMode = modes[(modes.indexOf(ac.modeLabel) + 1) % modes.size]
                ac.copy(modeLabel = nextMode, powerOn = true)
            }
            label.contains("fan") -> {
                val fans = listOf("AUTO", "LOW", "MED", "HIGH")
                val nextFan = fans[(fans.indexOf(ac.fanLabel) + 1) % fans.size]
                ac.copy(fanLabel = nextFan, powerOn = true)
            }
            else -> return current
        }
        return current + (button.deviceId to next)
    }

    fun createRemote(name: String, brand: String, type: DeviceType, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createRemote(name, brand, type)
            AppPrefs.setActiveRemoteId(appContext, id)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            transientState.update {
                it.copy(selectedDeviceId = id, snackbarMessage = "Created \"${name.trim()}\"")
            }
            onCreated(id)
        }
    }

    fun importFlipperRemote(
        name: String,
        brand: String,
        type: DeviceType,
        buttons: List<ParsedFlipperButton>,
        onImported: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val id = repository.importFlipperRemote(name, brand, type, buttons)
            AppPrefs.setActiveRemoteId(appContext, id)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            transientState.update {
                it.copy(
                    selectedDeviceId = id,
                    snackbarMessage = "Imported ${buttons.size} buttons into \"${name.trim()}\""
                )
            }
            onImported(id)
        }
    }

    fun addCustomButton(
        deviceId: Long,
        label: String,
        format: IrFormat,
        frequencyHz: Int,
        payload: String,
        existingCount: Int
    ) {
        viewModelScope.launch {
            repository.addCustomButton(
                deviceId = deviceId,
                label = label,
                section = ButtonSection.CUSTOM,
                iconKey = "radio",
                format = format,
                frequencyHz = frequencyHz,
                payload = payload,
                sortOrder = existingCount
            )
            transientState.update {
                it.copy(snackbarMessage = "Added \"${label.trim()}\" (${format.displayName})")
            }
        }
    }

    fun deleteRemote(remote: RemoteWithButtons) {
        viewModelScope.launch {
            repository.deleteRemote(remote.device.id)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            transientState.update { state ->
                state.copy(
                    selectedDeviceId = if (state.selectedDeviceId == remote.device.id) null else state.selectedDeviceId,
                    snackbarMessage = "Deleted \"${remote.device.name}\""
                )
            }
        }
    }

    fun deleteButton(button: RemoteButtonEntity) {
        viewModelScope.launch {
            repository.deleteButton(button.id)
            transientState.update { it.copy(snackbarMessage = "Removed \"${button.label}\"") }
        }
    }

    fun restoreBackupJson(jsonText: String) {
        viewModelScope.launch {
            repository.restoreBackupJson(jsonText).fold(
                onSuccess = { count ->
                    transientState.update { it.copy(snackbarMessage = "Restored $count remotes from backup") }
                },
                onFailure = { err ->
                    transientState.update { it.copy(snackbarMessage = err.message ?: "Invalid backup JSON") }
                }
            )
        }
    }

    // --- Macros / Scenes ---

    fun createMacro(name: String, steps: List<MacroStepEntity>) {
        viewModelScope.launch {
            repository.createMacro(name, steps)
            transientState.update { it.copy(snackbarMessage = "Saved macro \"$name\"") }
        }
    }

    fun deleteMacro(macro: MacroWithSteps) {
        viewModelScope.launch {
            repository.deleteMacro(macro.macro.id)
            transientState.update { it.copy(snackbarMessage = "Deleted \"${macro.macro.name}\"") }
        }
    }

    fun runMacro(macro: MacroWithSteps) {
        if (transientState.value.isRunningMacroId != null) return
        viewModelScope.launch {
            transientState.update { it.copy(isRunningMacroId = macro.macro.id) }
            for (step in macro.sortedSteps) {
                val button = repository.getButtonById(step.buttonId)
                if (button != null) {
                    transmitButton(button)
                }
                delay(step.delayAfterMs.coerceIn(100L, 5_000L))
            }
            transientState.update {
                it.copy(
                    isRunningMacroId = null,
                    snackbarMessage = "Finished macro \"${macro.macro.name}\""
                )
            }
        }
    }

    // --- Multi-source IRDB sync actions ---

    fun ensureIrdbSyncedIfEmpty() {
        viewModelScope.launch {
            if (!irdbFilterState.value.isSyncingIndex && irdbRepository.getCachedCount() == 0) {
                syncIrdbIndex(null)
            }
        }
    }

    fun syncIrdbIndex(source: IrdbSource? = null) {
        if (irdbFilterState.value.isSyncingIndex) return
        viewModelScope.launch {
            irdbFilterState.update {
                it.copy(
                    isSyncingIndex = true,
                    syncingSourceLabel = source?.displayName ?: "All Sources",
                    syncError = null
                )
            }
            irdbRepository.syncSources(source) { activeName ->
                irdbFilterState.update { it.copy(syncingSourceLabel = activeName) }
            }.fold(
                onSuccess = { count ->
                    irdbFilterState.update {
                        it.copy(isSyncingIndex = false, syncingSourceLabel = null, syncError = null)
                    }
                    transientState.update {
                        it.copy(snackbarMessage = "Synced $count device entries offline")
                    }
                },
                onFailure = { err ->
                    irdbFilterState.update {
                        it.copy(
                            isSyncingIndex = false,
                            syncingSourceLabel = null,
                            syncError = err.message ?: "Sync failed"
                        )
                    }
                }
            )
        }
    }

    fun setIrdbSource(source: IrdbSource?) {
        irdbFilterState.update { it.copy(selectedSource = source, selectedCategory = null, selectedBrand = null) }
    }

    fun setIrdbSearchQuery(query: String) {
        irdbFilterState.update { it.copy(searchQuery = query) }
    }

    fun setIrdbCategory(category: String?) {
        irdbFilterState.update { it.copy(selectedCategory = category, selectedBrand = null) }
    }

    fun setIrdbBrand(brand: String?) {
        irdbFilterState.update { it.copy(selectedBrand = brand) }
    }

    fun downloadIrdbEntry(entry: IrdbEntryEntity) {
        if (entry.path in irdbFilterState.value.downloadingPaths) return
        viewModelScope.launch {
            irdbFilterState.update { it.copy(downloadingPaths = it.downloadingPaths + entry.path) }
            irdbRepository.downloadAndSaveEntry(entry).fold(
                onSuccess = {
                    irdbFilterState.update { it.copy(downloadingPaths = it.downloadingPaths - entry.path) }
                    transientState.update { it.copy(snackbarMessage = "Saved \"${entry.modelName}\" offline") }
                },
                onFailure = { err ->
                    irdbFilterState.update { it.copy(downloadingPaths = it.downloadingPaths - entry.path) }
                    transientState.update { it.copy(snackbarMessage = err.message ?: "Failed to download ${entry.modelName}") }
                }
            )
        }
    }

    fun downloadFilteredBatch(entries: List<IrdbEntryEntity>) {
        if (batchJob?.isActive == true) return
        val targets = entries.filter { !it.isDownloaded }
        if (targets.isEmpty()) {
            transientState.update { it.copy(snackbarMessage = "All matching remotes are already saved offline") }
            return
        }
        batchJob = viewModelScope.launch {
            var saved = 0
            var failed = 0
            targets.forEachIndexed { index, entry ->
                irdbFilterState.update {
                    it.copy(
                        batchProgress = BatchDownloadProgress(
                            currentIndex = index + 1,
                            totalCount = targets.size,
                            currentName = entry.modelName,
                            savedCount = saved,
                            failedCount = failed
                        )
                    )
                }
                val result = irdbRepository.downloadAndSaveEntry(entry)
                if (result.isSuccess) saved++ else failed++
            }
            irdbFilterState.update { it.copy(batchProgress = null) }
            transientState.update {
                it.copy(
                    snackbarMessage = if (failed == 0) {
                        "Saved all $saved remotes offline"
                    } else {
                        "Saved $saved remotes offline ($failed unsupported or failed)"
                    }
                )
            }
        }
    }

    fun cancelBatchDownload() {
        batchJob?.cancel()
        batchJob = null
        irdbFilterState.update { it.copy(batchProgress = null) }
        transientState.update { it.copy(snackbarMessage = "Batch download stopped") }
    }

    // --- Auto-Finder Power Code Tester ---

    fun selectAutoFinderBrand(brand: String) {
        stopAutoFinderCycle()
        val candidates = allEntriesSnapshot.filter { it.brand.equals(brand, ignoreCase = true) }
        autoFinderState.value = AutoFinderState(
            selectedBrand = brand,
            candidates = candidates,
            currentIndex = 0,
            statusText = "${candidates.size} models ready to test for $brand"
        )
    }

    fun testNextAutoFinderPower() {
        val current = autoFinderState.value
        if (current.candidates.isEmpty() || current.isTesting) return
        val idx = current.currentIndex % current.candidates.size
        val entry = current.candidates[idx]

        viewModelScope.launch {
            autoFinderState.update {
                it.copy(
                    isTesting = true,
                    currentIndex = idx + 1,
                    statusText = "Testing ${entry.modelName} (${entry.irdbSource.badgeLabel})…"
                )
            }
            irdbRepository.fetchAndParseEntry(entry).fold(
                onSuccess = { parsed ->
                    val powerBtn = parsed.buttons.firstOrNull { it.section == ButtonSection.POWER }
                        ?: parsed.buttons.firstOrNull()
                    if (powerBtn != null) {
                        val tx = irHelper.transmitButton(
                            label = powerBtn.name,
                            format = powerBtn.format,
                            frequencyHz = powerBtn.frequencyHz,
                            payload = powerBtn.payload
                        )
                        transientState.update { s ->
                            s.copy(lastTransmission = tx, pulseSequenceId = s.pulseSequenceId + 1L)
                        }
                        autoFinderState.update {
                            it.copy(
                                isTesting = false,
                                currentParsed = parsed,
                                currentPowerLabel = powerBtn.name,
                                statusText = "Sent ${powerBtn.name} from ${entry.modelName}"
                            )
                        }
                    } else {
                        autoFinderState.update {
                            it.copy(isTesting = false, statusText = "No Power code found in ${entry.modelName}")
                        }
                    }
                },
                onFailure = { err ->
                    autoFinderState.update {
                        it.copy(isTesting = false, statusText = "Skipped ${entry.modelName}: ${err.message}")
                    }
                }
            )
        }
    }

    fun toggleAutoFinderAutoCycle() {
        if (autoFinderState.value.isAutoCycling) {
            stopAutoFinderCycle()
        } else {
            autoFinderState.update { it.copy(isAutoCycling = true) }
            autoFinderJob = viewModelScope.launch {
                while (autoFinderState.value.isAutoCycling) {
                    testNextAutoFinderPower()
                    delay(2_200L)
                }
            }
        }
    }

    fun stopAutoFinderCycle() {
        autoFinderJob?.cancel()
        autoFinderJob = null
        autoFinderState.update { it.copy(isAutoCycling = false) }
    }

    fun confirmAutoFinderMatch(onSaved: (Long) -> Unit) {
        stopAutoFinderCycle()
        val state = autoFinderState.value
        val parsed = state.currentParsed ?: return
        val idx = (state.currentIndex - 1).coerceIn(0, state.candidates.lastIndex)
        val entry = state.candidates.getOrNull(idx) ?: return
        viewModelScope.launch {
            val remoteId = irdbRepository.saveParsedRemote(entry, parsed)
            AppPrefs.setActiveRemoteId(appContext, remoteId)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            transientState.update {
                it.copy(
                    selectedDeviceId = remoteId,
                    snackbarMessage = "Matched & saved \"${parsed.suggestedName}\""
                )
            }
            onSaved(remoteId)
        }
    }
}
