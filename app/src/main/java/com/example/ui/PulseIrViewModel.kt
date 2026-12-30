package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.BatchDownloadProgress
import com.example.data.FlipperIrdbRepository
import com.example.data.IrdbEntryEntity
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteRepository
import com.example.data.RemoteWithButtons
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import com.example.ir.IrTransmissionResult
import com.example.ir.ParsedFlipperButton
import kotlinx.coroutines.Job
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
 * State for the offline Flipper-IRDB Device Database catalog tab.
 */
data class IrdbUiState(
    val totalCachedCount: Int = 0,
    val downloadedCount: Int = 0,
    val isSyncingIndex: Boolean = false,
    val syncError: String? = null,
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val selectedBrand: String? = null,
    val categories: List<String> = emptyList(),
    val brandsForCategory: List<String> = emptyList(),
    val filteredEntries: List<IrdbEntryEntity> = emptyList(),
    val downloadingPaths: Set<String> = emptySet(),
    val batchProgress: BatchDownloadProgress? = null
)

data class PulseIrUiState(
    val isLoading: Boolean = true,
    val hasIrEmitter: Boolean = false,
    val carrierRangeLabel: String? = null,
    val remotes: List<RemoteWithButtons> = emptyList(),
    val filteredRemotes: List<RemoteWithButtons> = emptyList(),
    val activeFilter: DeviceType? = null,
    val selectedDeviceId: Long? = null,
    val lastTransmission: IrTransmissionResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val acStates: Map<Long, AcDisplayState> = emptyMap(),
    val irdb: IrdbUiState = IrdbUiState()
) {
    val selectedRemote: RemoteWithButtons?
        get() = remotes.firstOrNull { it.device.id == selectedDeviceId }
}

private data class TransientState(
    val isLoading: Boolean = true,
    val activeFilter: DeviceType? = null,
    val selectedDeviceId: Long? = null,
    val lastTransmission: IrTransmissionResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val acStates: Map<Long, AcDisplayState> = emptyMap()
)

private data class IrdbFilterState(
    val isSyncingIndex: Boolean = false,
    val syncError: String? = null,
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val selectedBrand: String? = null,
    val downloadingPaths: Set<String> = emptySet(),
    val batchProgress: BatchDownloadProgress? = null
)

class PulseIrViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = RemoteRepository(application, database.remoteDao())
    private val irdbRepository = FlipperIrdbRepository(database.remoteDao())
    private val irHelper = IrManagerHelper(application)

    private val hasEmitter: Boolean = irHelper.hasIrEmitter()
    private val carrierRange: String? = irHelper.carrierFrequencySummary()

    private val transientState = MutableStateFlow(TransientState())
    private val irdbFilterState = MutableStateFlow(IrdbFilterState())
    private var batchJob: Job? = null

    private val irdbUiState: StateFlow<IrdbUiState> = combine(
        irdbRepository.catalogEntries,
        irdbFilterState
    ) { entries, filter ->
        val categories = entries.map { it.category }.distinct().sorted()
        val byCategory = if (filter.selectedCategory == null) {
            entries
        } else {
            entries.filter { it.category == filter.selectedCategory }
        }
        val brands = byCategory.map { it.brand }.distinct().sorted()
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
            syncError = filter.syncError,
            searchQuery = filter.searchQuery,
            selectedCategory = filter.selectedCategory,
            selectedBrand = effectiveBrand,
            categories = categories,
            brandsForCategory = brands,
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
        transientState,
        irdbUiState
    ) { remotes, transient, irdb ->
        val filtered = if (transient.activeFilter == null) {
            remotes
        } else {
            remotes.filter { it.device.type == transient.activeFilter }
        }
        PulseIrUiState(
            isLoading = transient.isLoading && remotes.isEmpty(),
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange,
            remotes = remotes,
            filteredRemotes = filtered,
            activeFilter = transient.activeFilter,
            selectedDeviceId = transient.selectedDeviceId,
            lastTransmission = transient.lastTransmission,
            pulseSequenceId = transient.pulseSequenceId,
            snackbarMessage = transient.snackbarMessage,
            acStates = transient.acStates,
            irdb = irdb
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PulseIrUiState(
            isLoading = true,
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange
        )
    )

    init {
        viewModelScope.launch {
            repository.seedIfEmpty()
            transientState.update { it.copy(isLoading = false) }
        }
    }

    fun setFilter(filter: DeviceType?) {
        transientState.update { it.copy(activeFilter = filter) }
    }

    fun selectRemote(deviceId: Long?) {
        transientState.update { it.copy(selectedDeviceId = deviceId) }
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
            transientState.update {
                it.copy(
                    selectedDeviceId = id,
                    snackbarMessage = "Created \"${name.trim()}\""
                )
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
            transientState.update {
                it.copy(snackbarMessage = "Removed \"${button.label}\"")
            }
        }
    }

    // --- Flipper-IRDB offline database sync actions ---

    fun ensureIrdbSyncedIfEmpty() {
        viewModelScope.launch {
            if (!irdbFilterState.value.isSyncingIndex && irdbRepository.getCachedCount() == 0) {
                syncIrdbIndex()
            }
        }
    }

    fun syncIrdbIndex() {
        if (irdbFilterState.value.isSyncingIndex) return
        viewModelScope.launch {
            irdbFilterState.update { it.copy(isSyncingIndex = true, syncError = null) }
            irdbRepository.syncFullIndex().fold(
                onSuccess = { count ->
                    irdbFilterState.update { it.copy(isSyncingIndex = false, syncError = null) }
                    transientState.update {
                        it.copy(snackbarMessage = "Synced $count device profiles into local database")
                    }
                },
                onFailure = { err ->
                    val message = err.message ?: "Unable to reach Flipper-IRDB on GitHub."
                    irdbFilterState.update { it.copy(isSyncingIndex = false, syncError = message) }
                }
            )
        }
    }

    fun setIrdbSearchQuery(query: String) {
        irdbFilterState.update { it.copy(searchQuery = query) }
    }

    fun setIrdbCategory(category: String?) {
        irdbFilterState.update {
            it.copy(selectedCategory = category, selectedBrand = null)
        }
    }

    fun setIrdbBrand(brand: String?) {
        irdbFilterState.update { it.copy(selectedBrand = brand) }
    }

    fun downloadIrdbEntry(entry: IrdbEntryEntity) {
        if (entry.path in irdbFilterState.value.downloadingPaths) return
        viewModelScope.launch {
            irdbFilterState.update {
                it.copy(downloadingPaths = it.downloadingPaths + entry.path)
            }
            irdbRepository.downloadAndSaveEntry(entry).fold(
                onSuccess = {
                    irdbFilterState.update {
                        it.copy(downloadingPaths = it.downloadingPaths - entry.path)
                    }
                    transientState.update {
                        it.copy(snackbarMessage = "Saved \"${entry.modelName}\" offline")
                    }
                },
                onFailure = { err ->
                    irdbFilterState.update {
                        it.copy(downloadingPaths = it.downloadingPaths - entry.path)
                    }
                    transientState.update {
                        it.copy(snackbarMessage = err.message ?: "Failed to download ${entry.modelName}")
                    }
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
}
