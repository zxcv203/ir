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
import com.example.data.QrShareHelper
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteDeviceEntity
import com.example.data.RemoteRepository
import com.example.data.RemoteWithButtons
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import com.example.ir.IrTransmissionResult
import com.example.ir.IrdbSource
import com.example.ir.ParsedFlipperButton
import com.example.transport.BluetoothBondedDevice
import com.example.transport.BluetoothHidManager
import com.example.transport.ConnectionType
import com.example.transport.DiscoveredWifiDevice
import com.example.transport.IrRemoteTransport
import com.example.transport.RemoteCommandKeys
import com.example.transport.RemoteTransport
import com.example.transport.TransportConnectionState
import com.example.transport.TransportSendResult
import com.example.transport.WakeOnLanSender
import com.example.transport.WifiRemoteManager
import com.example.transport.WifiTvBrand
import com.example.ui.screens.AutoFinderState
import com.example.widget.PulseIrWidgetProvider
import com.example.widget.RemoteNotificationHelper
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

data class UniversalTransportUiState(
    val discoveredWifiDevices: List<DiscoveredWifiDevice> = emptyList(),
    val isScanningWifi: Boolean = false,
    val bondedBtDevices: List<BluetoothBondedDevice> = emptyList(),
    val isBtApiSupported: Boolean = true,
    val isBtEnabled: Boolean = false,
    val hasBtPermissions: Boolean = false,
    val isBtHidRegistered: Boolean = false,
    val btError: String? = null
)

data class PrefsUiState(
    val languageCode: String = "system",
    val keepScreenAwake: Boolean = true,
    val oledDimMode: Boolean = false,
    val hwVolumeEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
    val notificationBarEnabled: Boolean = false,
    val compactGrid: Boolean = false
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
    val activeRoomFilter: String? = null,
    val selectedDeviceId: Long? = null,
    val lastSendResult: TransportSendResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val acStates: Map<Long, AcDisplayState> = emptyMap(),
    val sleepTimerRemainingSec: Int? = null,
    val connectionStates: Map<Long, TransportConnectionState> = emptyMap(),
    val transportUi: UniversalTransportUiState = UniversalTransportUiState(),
    val prefs: PrefsUiState = PrefsUiState(),
    val irdb: IrdbUiState = IrdbUiState(),
    val autoFinder: AutoFinderState = AutoFinderState()
) {
    val selectedRemote: RemoteWithButtons?
        get() = remotes.firstOrNull { it.device.id == selectedDeviceId }
}

private data class TransientState(
    val isLoading: Boolean = true,
    val activeFilter: DeviceType? = null,
    val activeRoomFilter: String? = null,
    val selectedDeviceId: Long? = null,
    val lastSendResult: TransportSendResult? = null,
    val pulseSequenceId: Long = 0L,
    val snackbarMessage: String? = null,
    val isRunningMacroId: Long? = null,
    val sleepTimerRemainingSec: Int? = null,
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

    private val irTransport = IrRemoteTransport(IrManagerHelper(application))
    private val wifiManager = WifiRemoteManager(application) { deviceId, token ->
        viewModelScope.launch {
            repository.updateWifiPairingToken(deviceId, token)
        }
    }
    private val btHidManager = BluetoothHidManager(application)

    private val hasEmitter: Boolean = irTransport.hasEmitter
    private val carrierRange: String? = irTransport.carrierSummary

    private val transientState = MutableStateFlow(TransientState())
    private val prefsState = MutableStateFlow(loadPrefs())
    private val irdbFilterState = MutableStateFlow(IrdbFilterState())
    private val autoFinderState = MutableStateFlow(AutoFinderState())
    private val btPermissionTick = MutableStateFlow(0)

    private var batchJob: Job? = null
    private var autoFinderJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var allEntriesSnapshot: List<IrdbEntryEntity> = emptyList()
    private var allRemotesSnapshot: List<RemoteWithButtons> = emptyList()

    private fun loadPrefs() = PrefsUiState(
        languageCode = AppPrefs.getLanguageCode(appContext),
        keepScreenAwake = AppPrefs.isKeepScreenAwake(appContext),
        oledDimMode = AppPrefs.isOledDimMode(appContext),
        hwVolumeEnabled = AppPrefs.isHardwareVolumeEnabled(appContext),
        autoReconnect = AppPrefs.isAutoReconnect(appContext),
        notificationBarEnabled = AppPrefs.isNotificationBarEnabled(appContext),
        compactGrid = AppPrefs.isCompactGrid(appContext)
    )

    private fun transportFor(type: ConnectionType): RemoteTransport = when (type) {
        ConnectionType.IR -> irTransport
        ConnectionType.WIFI -> wifiManager
        ConnectionType.BLUETOOTH_HID -> btHidManager
    }

    private val combinedConnectionStates = combine(
        wifiManager.connectionStates,
        btHidManager.connectionStates
    ) { wifiMap, btMap -> wifiMap + btMap }

    private val transportUiFlow = combine(
        wifiManager.discoveredDevices,
        wifiManager.isScanning,
        btHidManager.bondedDevices,
        btHidManager.hidRegistered,
        combine(btHidManager.lastError, btPermissionTick) { err, _ -> err }
    ) { discovered, scanning, bonded, registered, err ->
        UniversalTransportUiState(
            discoveredWifiDevices = discovered,
            isScanningWifi = scanning,
            bondedBtDevices = bonded,
            isBtApiSupported = btHidManager.isApiSupported,
            isBtEnabled = btHidManager.isBluetoothEnabled,
            hasBtPermissions = btHidManager.hasPermissions(),
            isBtHidRegistered = registered,
            btError = err
        )
    }

    private val irdbUiState: StateFlow<IrdbUiState> = combine(
        irdbRepository.catalogEntries,
        irdbFilterState
    ) { entries, filter ->
        allEntriesSnapshot = entries
        val sourceCounts = IrdbSource.entries.associateWith { src -> entries.count { it.irdbSource == src } }
        val bySource = if (filter.selectedSource == null) entries else entries.filter { it.irdbSource == filter.selectedSource }
        val categories = bySource.map { it.category }.distinct().sorted()
        val effectiveCategory = filter.selectedCategory?.takeIf { it in categories }
        val byCategory = if (effectiveCategory == null) bySource else bySource.filter { it.category == effectiveCategory }
        val brands = byCategory.map { it.brand }.distinct().sorted()
        val allBrands = entries.map { it.brand }.distinct().sorted()
        val effectiveBrand = filter.selectedBrand?.takeIf { it in brands }
        val byBrand = if (effectiveBrand == null) byCategory else byCategory.filter { it.brand == effectiveBrand }
        val query = filter.searchQuery.trim()
        val filtered = if (query.isEmpty()) byBrand else byBrand.filter {
            it.modelName.contains(query, ignoreCase = true) ||
                it.brand.contains(query, ignoreCase = true) ||
                it.displayCategory.contains(query, ignoreCase = true)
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IrdbUiState())

    private val extrasFlow = combine(
        combinedConnectionStates,
        transportUiFlow,
        prefsState,
        irdbUiState,
        autoFinderState
    ) { connStates, transportUi, prefs, irdb, finder ->
        ExtrasBundle(connStates, transportUi, prefs, irdb, finder)
    }

    val uiState: StateFlow<PulseIrUiState> = combine(
        repository.allRemotes,
        repository.allMacros,
        transientState,
        extrasFlow
    ) { remotes, macros, transient, extras ->
        allRemotesSnapshot = remotes
        val byRoom = if (transient.activeRoomFilter == null) remotes
        else remotes.filter { it.device.roomTag.equals(transient.activeRoomFilter, ignoreCase = true) }
        val filtered = if (transient.activeFilter == null) byRoom
        else byRoom.filter { it.device.type == transient.activeFilter }

        PulseIrUiState(
            isLoading = transient.isLoading && remotes.isEmpty(),
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange,
            languageCode = extras.prefs.languageCode,
            remotes = remotes,
            filteredRemotes = filtered,
            macros = macros,
            isRunningMacroId = transient.isRunningMacroId,
            activeFilter = transient.activeFilter,
            activeRoomFilter = transient.activeRoomFilter,
            selectedDeviceId = transient.selectedDeviceId,
            lastSendResult = transient.lastSendResult,
            pulseSequenceId = transient.pulseSequenceId,
            snackbarMessage = transient.snackbarMessage,
            acStates = transient.acStates,
            sleepTimerRemainingSec = transient.sleepTimerRemainingSec,
            connectionStates = extras.connStates,
            transportUi = extras.transportUi,
            prefs = extras.prefs,
            irdb = extras.irdb,
            autoFinder = extras.finder
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PulseIrUiState(
            isLoading = true,
            hasIrEmitter = hasEmitter,
            carrierRangeLabel = carrierRange,
            prefs = loadPrefs()
        )
    )

    private data class ExtrasBundle(
        val connStates: Map<Long, TransportConnectionState>,
        val transportUi: UniversalTransportUiState,
        val prefs: PrefsUiState,
        val irdb: IrdbUiState,
        val finder: AutoFinderState
    )

    init {
        viewModelScope.launch {
            repository.seedIfEmpty()
            transientState.update { it.copy(isLoading = false) }
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            if (AppPrefs.isNotificationBarEnabled(appContext)) {
                RemoteNotificationHelper.show(appContext)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        wifiManager.release()
        btHidManager.release()
        sleepTimerJob?.cancel()
    }

    // --- Preferences ---

    fun setLanguage(code: String) {
        AppPrefs.setLanguageCode(appContext, code)
        prefsState.update { it.copy(languageCode = code) }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        AppPrefs.setKeepScreenAwake(appContext, enabled)
        prefsState.update { it.copy(keepScreenAwake = enabled) }
    }

    fun setOledDimMode(enabled: Boolean) {
        AppPrefs.setOledDimMode(appContext, enabled)
        prefsState.update { it.copy(oledDimMode = enabled) }
    }

    fun setHardwareVolumeEnabled(enabled: Boolean) {
        AppPrefs.setHardwareVolumeEnabled(appContext, enabled)
        prefsState.update { it.copy(hwVolumeEnabled = enabled) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        AppPrefs.setAutoReconnect(appContext, enabled)
        prefsState.update { it.copy(autoReconnect = enabled) }
    }

    fun setCompactGrid(enabled: Boolean) {
        AppPrefs.setCompactGrid(appContext, enabled)
        prefsState.update { it.copy(compactGrid = enabled) }
    }

    fun setNotificationBarEnabled(enabled: Boolean) {
        AppPrefs.setNotificationBarEnabled(appContext, enabled)
        prefsState.update { it.copy(notificationBarEnabled = enabled) }
        if (enabled) {
            val activeName = uiState.value.selectedRemote?.device?.name
                ?: allRemotesSnapshot.firstOrNull()?.device?.name
                ?: "PulseIR Remote"
            RemoteNotificationHelper.show(appContext, activeName)
        } else {
            RemoteNotificationHelper.dismiss(appContext)
        }
    }

    fun showMessage(msg: String) {
        transientState.update { it.copy(snackbarMessage = msg) }
    }

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }

    fun setFilter(filter: DeviceType?) {
        transientState.update { it.copy(activeFilter = filter) }
    }

    fun setRoomFilter(room: String?) {
        transientState.update { it.copy(activeRoomFilter = room) }
    }

    fun selectRemote(deviceId: Long?) {
        transientState.update { it.copy(selectedDeviceId = deviceId) }
        if (deviceId != null && deviceId > 0L) {
            AppPrefs.setActiveRemoteId(appContext, deviceId)
            PulseIrWidgetProvider.requestUpdateAll(appContext)
            if (prefsState.value.notificationBarEnabled) {
                val name = allRemotesSnapshot.firstOrNull { it.device.id == deviceId }?.device?.name ?: "PulseIR"
                RemoteNotificationHelper.show(appContext, name)
            }
        }
    }

    // --- Unified Transport Sending ---

    fun pressButton(remote: RemoteWithButtons, button: RemoteButtonEntity) {
        viewModelScope.launch {
            val result = transportFor(remote.device.transportType).sendButton(remote.device, button)
            transientState.update { state ->
                state.copy(
                    lastSendResult = result,
                    pulseSequenceId = state.pulseSequenceId + 1L,
                    acStates = updateAcPreviewState(state.acStates, button),
                    snackbarMessage = if (result is TransportSendResult.Error) "${result.buttonLabel}: ${result.message}" else null
                )
            }
        }
    }

    fun isHardwareVolumeOverrideActive(): Boolean {
        if (!prefsState.value.hwVolumeEnabled) return false
        val remote = uiState.value.selectedRemote ?: return false
        return remote.sortedButtons.any {
            it.buttonSection == ButtonSection.VOLUME_UP || it.buttonSection == ButtonSection.VOLUME_DOWN
        }
    }

    fun handleHardwareVolumeKey(isUp: Boolean): Boolean {
        if (!prefsState.value.hwVolumeEnabled) return false
        val remote = uiState.value.selectedRemote ?: return false
        val targetSection = if (isUp) ButtonSection.VOLUME_UP else ButtonSection.VOLUME_DOWN
        val btn = remote.sortedButtons.firstOrNull { it.buttonSection == targetSection } ?: return false
        pressButton(remote, btn)
        return true
    }

    fun launchApp(remote: RemoteWithButtons, appKey: String) {
        viewModelScope.launch {
            val result = if (remote.device.transportType == ConnectionType.WIFI) {
                wifiManager.launchApp(remote.device, appKey)
            } else {
                TransportSendResult.Error(appKey, remote.device.transportType, "Quick apps require Wi-Fi Smart TV")
            }
            transientState.update {
                it.copy(
                    lastSendResult = result,
                    snackbarMessage = if (result is TransportSendResult.Error) result.message else "Launching $appKey…"
                )
            }
        }
    }

    fun sendRemoteText(remote: RemoteWithButtons, text: String) {
        viewModelScope.launch {
            val result = transportFor(remote.device.transportType).sendText(remote.device, text)
            transientState.update {
                it.copy(
                    lastSendResult = result,
                    snackbarMessage = if (result is TransportSendResult.Error) result.message else "Sent text"
                )
            }
        }
    }

    fun sendSpecialKey(remote: RemoteWithButtons, commandKey: String) {
        val synthetic = RemoteButtonEntity(
            deviceId = remote.device.id,
            label = commandKey,
            section = ButtonSection.CUSTOM.name,
            iconKey = "radio",
            format = IrFormat.NEC.name,
            frequencyHz = 0,
            payload = commandKey,
            connectionType = remote.device.connectionType,
            commandKey = commandKey
        )
        pressButton(remote, synthetic)
    }

    fun sendMouseMove(dx: Int, dy: Int, wheel: Int) {
        btHidManager.sendMouseMove(dx, dy, wheel)
    }

    fun sendMouseClick(rightClick: Boolean) {
        viewModelScope.launch {
            val ok = btHidManager.sendMouseClick(rightClick)
            if (!ok) showMessage("Connect a Bluetooth HID host for mouse control")
        }
    }

    fun connectRemote(remote: RemoteWithButtons) {
        viewModelScope.launch {
            if (remote.device.transportType == ConnectionType.WIFI) {
                val host = remote.device.hostAddress
                val port = remote.device.port ?: (remote.device.tvBrand?.defaultPort ?: 8002)
                if (!host.isNullOrBlank()) {
                    val reachable = wifiManager.pingHost(host, port)
                    if (!reachable) {
                        showMessage("TV $host:$port unreachable — try Wake-on-LAN or check Wi-Fi")
                    }
                }
            }
            transportFor(remote.device.transportType).connect(remote.device)
        }
    }

    fun disconnectRemote(remote: RemoteWithButtons) {
        viewModelScope.launch {
            transportFor(remote.device.transportType).disconnect(remote.device)
        }
    }

    // --- Wi-Fi Discovery & Bluetooth HID Setup ---

    fun startWifiScan() = wifiManager.startDiscovery()
    fun stopWifiScan() = wifiManager.stopDiscovery()

    fun refreshBluetoothState() {
        btHidManager.refreshBondedDevices()
        btPermissionTick.update { it + 1 }
    }

    fun startBluetoothHid() {
        btHidManager.startHidProfile()
        btPermissionTick.update { it + 1 }
    }

    fun sendWakeOnLan(macAddress: String, hostHintIp: String?) {
        viewModelScope.launch {
            WakeOnLanSender.sendMagicPacket(macAddress, hostHintIp).fold(
                onSuccess = { showMessage(it) },
                onFailure = { showMessage(it.message ?: "Wake-on-LAN failed") }
            )
        }
    }

    // --- Sleep Timer ---

    fun startSleepTimer(remote: RemoteWithButtons, minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = viewModelScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                transientState.update { it.copy(sleepTimerRemainingSec = remaining) }
                delay(1_000L)
                remaining--
            }
            transientState.update { it.copy(sleepTimerRemainingSec = null) }
            val powerBtn = remote.sortedButtons.firstOrNull { it.buttonSection == ButtonSection.POWER }
            if (powerBtn != null) {
                pressButton(remote, powerBtn)
                showMessage("Sleep timer sent Power Off to ${remote.device.name}")
            }
        }
        showMessage("Sleep timer set for ${minutes}m")
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        transientState.update { it.copy(sleepTimerRemainingSec = null) }
        showMessage("Sleep timer cancelled")
    }

    private fun updateAcPreviewState(current: Map<Long, AcDisplayState>, button: RemoteButtonEntity): Map<Long, AcDisplayState> {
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
                ac.copy(modeLabel = modes[(modes.indexOf(ac.modeLabel) + 1) % modes.size], powerOn = true)
            }
            label.contains("fan") -> {
                val fans = listOf("AUTO", "LOW", "MED", "HIGH")
                ac.copy(fanLabel = fans[(fans.indexOf(ac.fanLabel) + 1) % fans.size], powerOn = true)
            }
            else -> return current
        }
        return current + (button.deviceId to next)
    }

    // --- CRUD & Reordering ---

    fun createRemote(name: String, brand: String, type: DeviceType, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createRemote(name, brand, type)
            selectRemote(id)
            showMessage("Created \"${name.trim()}\"")
            onCreated(id)
        }
    }

    fun createWifiRemote(name: String, brand: WifiTvBrand, ip: String, port: Int, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createWifiRemote(name, brand, ip, port)
            selectRemote(id)
            val created = repository.getRemoteById(id)
            if (created != null) wifiManager.connect(created)
            showMessage("Saved ${brand.displayName} TV ($ip)")
            onCreated(id)
        }
    }

    fun createBluetoothRemote(name: String, address: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createBluetoothRemote(name, address)
            selectRemote(id)
            val created = repository.getRemoteById(id)
            if (created != null) btHidManager.connect(created)
            showMessage("Saved Bluetooth remote \"$name\"")
            onCreated(id)
        }
    }

    fun importQrPayload(raw: String) {
        viewModelScope.launch {
            QrShareHelper.decodeShareJson(raw).fold(
                onSuccess = { (device, buttons) ->
                    val id = database.remoteDao().insertRemoteWithButtons(device, buttons)
                    selectRemote(id)
                    showMessage("Imported \"${device.name}\" from QR")
                },
                onFailure = { err -> showMessage(err.message ?: "Invalid PulseIR QR code") }
            )
        }
    }

    fun moveRemote(index: Int, delta: Int) {
        val current = allRemotesSnapshot.toMutableList()
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val item = current.removeAt(index)
        current.add(target, item)
        viewModelScope.launch {
            repository.reorderRemotes(current.map { it.device.id })
        }
    }

    fun saveRemoteRoom(deviceId: Long, roomTag: String) {
        viewModelScope.launch {
            repository.updateRemoteRoom(deviceId, roomTag)
            showMessage("Moved to $roomTag")
        }
    }

    fun saveRemoteMac(deviceId: Long, mac: String) {
        viewModelScope.launch {
            repository.updateRemoteMac(deviceId, mac)
            showMessage("Saved Wake-on-LAN MAC")
        }
    }

    fun customizeButton(button: RemoteButtonEntity, isPinned: Boolean, colorHex: String?) {
        viewModelScope.launch {
            repository.updateButtonCustomization(button.id, isPinned, colorHex)
            showMessage(if (isPinned) "Pinned \"${button.label}\"" else "Updated \"${button.label}\"")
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
            selectRemote(id)
            showMessage("Imported ${buttons.size} buttons into \"${name.trim()}\"")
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
            showMessage("Added \"${label.trim()}\" (${format.displayName})")
        }
    }

    fun deleteRemote(remote: RemoteWithButtons) {
        viewModelScope.launch {
            transportFor(remote.device.transportType).disconnect(remote.device)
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
            showMessage("Removed \"${button.label}\"")
        }
    }

    fun restoreBackupJson(jsonText: String) {
        viewModelScope.launch {
            repository.restoreBackupJson(jsonText).fold(
                onSuccess = { count -> showMessage("Restored $count remotes from backup") },
                onFailure = { err -> showMessage(err.message ?: "Invalid backup JSON") }
            )
        }
    }

    // --- Cross-Transport Macros / Scenes ---

    fun createMacro(name: String, steps: List<MacroStepEntity>) {
        viewModelScope.launch {
            repository.createMacro(name, steps)
            showMessage("Saved macro \"$name\"")
        }
    }

    fun deleteMacro(macro: MacroWithSteps) {
        viewModelScope.launch {
            repository.deleteMacro(macro.macro.id)
            showMessage("Deleted \"${macro.macro.name}\"")
        }
    }

    fun runMacro(macro: MacroWithSteps) {
        if (transientState.value.isRunningMacroId != null) return
        viewModelScope.launch {
            transientState.update { it.copy(isRunningMacroId = macro.macro.id) }
            for (step in macro.sortedSteps) {
                val button = repository.getButtonById(step.buttonId)
                val device = button?.let { repository.getRemoteById(it.deviceId) }
                if (button != null && device != null) {
                    val res = transportFor(device.transportType).sendButton(device, button)
                    transientState.update { s ->
                        s.copy(lastSendResult = res, pulseSequenceId = s.pulseSequenceId + 1L)
                    }
                }
                delay(step.delayAfterMs.coerceIn(100L, 5_000L))
            }
            transientState.update {
                it.copy(isRunningMacroId = null, snackbarMessage = "Finished macro \"${macro.macro.name}\"")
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
                it.copy(isSyncingIndex = true, syncingSourceLabel = source?.displayName ?: "All Sources", syncError = null)
            }
            irdbRepository.syncSources(source) { activeName ->
                irdbFilterState.update { it.copy(syncingSourceLabel = activeName) }
            }.fold(
                onSuccess = { count ->
                    irdbFilterState.update { it.copy(isSyncingIndex = false, syncingSourceLabel = null, syncError = null) }
                    showMessage("Synced $count device entries offline")
                },
                onFailure = { err ->
                    irdbFilterState.update {
                        it.copy(isSyncingIndex = false, syncingSourceLabel = null, syncError = err.message ?: "Sync failed")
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
                    showMessage("Saved \"${entry.modelName}\" offline")
                },
                onFailure = { err ->
                    irdbFilterState.update { it.copy(downloadingPaths = it.downloadingPaths - entry.path) }
                    showMessage(err.message ?: "Failed to download ${entry.modelName}")
                }
            )
        }
    }

    fun downloadFilteredBatch(entries: List<IrdbEntryEntity>) {
        if (batchJob?.isActive == true) return
        val targets = entries.filter { !it.isDownloaded }
        if (targets.isEmpty()) {
            showMessage("All matching remotes are already saved offline")
            return
        }
        batchJob = viewModelScope.launch {
            var saved = 0
            var failed = 0
            targets.forEachIndexed { index, entry ->
                irdbFilterState.update {
                    it.copy(
                        batchProgress = BatchDownloadProgress(index + 1, targets.size, entry.modelName, saved, failed)
                    )
                }
                if (irdbRepository.downloadAndSaveEntry(entry).isSuccess) saved++ else failed++
            }
            irdbFilterState.update { it.copy(batchProgress = null) }
            showMessage(if (failed == 0) "Saved all $saved remotes offline" else "Saved $saved remotes ($failed failed)")
        }
    }

    fun cancelBatchDownload() {
        batchJob?.cancel()
        batchJob = null
        irdbFilterState.update { it.copy(batchProgress = null) }
        showMessage("Batch download stopped")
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
                it.copy(isTesting = true, currentIndex = idx + 1, statusText = "Testing ${entry.modelName} (${entry.irdbSource.badgeLabel})…")
            }
            irdbRepository.fetchAndParseEntry(entry).fold(
                onSuccess = { parsed ->
                    val powerBtn = parsed.buttons.firstOrNull { it.section == ButtonSection.POWER } ?: parsed.buttons.firstOrNull()
                    if (powerBtn != null) {
                        val tx = irTransport.transmitRaw(powerBtn.name, powerBtn.format, powerBtn.frequencyHz, powerBtn.payload)
                        val sendRes = when (tx) {
                            is IrTransmissionResult.Sent -> TransportSendResult.Sent(tx.buttonLabel, ConnectionType.IR, tx.protocolLabel, tx.simulated, tx.frequencyHz, tx.pulseCount)
                            is IrTransmissionResult.Error -> TransportSendResult.Error(tx.buttonLabel, ConnectionType.IR, tx.message)
                        }
                        transientState.update { s -> s.copy(lastSendResult = sendRes, pulseSequenceId = s.pulseSequenceId + 1L) }
                        autoFinderState.update {
                            it.copy(isTesting = false, currentParsed = parsed, currentPowerLabel = powerBtn.name, statusText = "Sent ${powerBtn.name} from ${entry.modelName}")
                        }
                    } else {
                        autoFinderState.update { it.copy(isTesting = false, statusText = "No Power code found in ${entry.modelName}") }
                    }
                },
                onFailure = { err ->
                    autoFinderState.update { it.copy(isTesting = false, statusText = "Skipped ${entry.modelName}: ${err.message}") }
                }
            )
        }
    }

    fun toggleAutoFinderAutoCycle() {
        if (autoFinderState.value.isAutoCycling) stopAutoFinderCycle()
        else {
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
            selectRemote(remoteId)
            showMessage("Matched & saved \"${parsed.suggestedName}\"")
            onSaved(remoteId)
        }
    }
}
