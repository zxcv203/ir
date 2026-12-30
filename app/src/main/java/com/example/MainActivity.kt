package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RemoteWithButtons
import com.example.ui.AcDisplayState
import com.example.ui.PulseIrUiState
import com.example.ui.PulseIrViewModel
import com.example.ui.screens.AddCustomButtonSheet
import com.example.ui.screens.AddRemoteSheet
import com.example.ui.screens.AutoFinderSheet
import com.example.ui.screens.ConfirmDeleteDialog
import com.example.ui.screens.DatabaseScreen
import com.example.ui.screens.HardwareTestGuideDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportIrSheet
import com.example.ui.screens.MacrosScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PulseIrTheme
import java.util.Locale

private enum class HomeTab {
    REMOTES,
    DATABASE,
    MACROS,
    TOOLS
}

class MainActivity : ComponentActivity() {
    private val sharedViewModel: PulseIrViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PulseIrTheme {
                PulseIrApp(viewModel = sharedViewModel)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (sharedViewModel.handleHardwareVolumeKey(isUp = true)) return true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (sharedViewModel.handleHardwareVolumeKey(isUp = false)) return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            sharedViewModel.isHardwareVolumeOverrideActive()
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}

@Composable
fun PulseIrApp(viewModel: PulseIrViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current

    val localizedContext = remember(uiState.languageCode, baseContext) {
        buildLocalizedContext(baseContext, uiState.languageCode)
    }
    val layoutDirection = remember(uiState.languageCode, localizedContext) {
        val locale = localizedContext.resources.configuration.locales[0]
        if (locale.language.equals("ar", ignoreCase = true)) LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalLayoutDirection provides layoutDirection
    ) {
        PulseIrAppContent(viewModel = viewModel, uiState = uiState)
    }
}

private fun buildLocalizedContext(base: Context, languageCode: String): Context {
    if (languageCode == "system") return base
    val locale = Locale.forLanguageTag(languageCode)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return base.createConfigurationContext(config)
}

@Composable
private fun PulseIrAppContent(
    viewModel: PulseIrViewModel,
    uiState: PulseIrUiState
) {
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(HomeTab.REMOTES) }
    var showAddRemoteSheet by remember { mutableStateOf(false) }
    var showImportIrSheet by remember { mutableStateOf(false) }
    var showAddButtonSheet by remember { mutableStateOf(false) }
    var showTestGuide by remember { mutableStateOf(false) }
    var showAutoFinder by remember { mutableStateOf(false) }
    var pendingDeleteRemote by remember { mutableStateOf<RemoteWithButtons?>(null) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val viewingRemoteOnCompact = uiState.selectedRemote != null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ChassisBlack)
    ) {
        val isExpanded = maxWidth >= 700.dp
        val showBottomNav = isExpanded || !viewingRemoteOnCompact

        val navItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = AmberGlow,
            selectedTextColor = AmberGlow,
            unselectedIconColor = InkSecondary,
            unselectedTextColor = InkSecondary,
            indicatorColor = AmberMuted
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ChassisBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = DeckSurfaceHigh,
                        contentColor = InkPrimary,
                        actionColor = AmberGlow,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            bottomBar = {
                if (showBottomNav) {
                    NavigationBar(
                        containerColor = DeckSurface,
                        contentColor = InkPrimary,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = activeTab == HomeTab.REMOTES,
                            onClick = { activeTab = HomeTab.REMOTES },
                            icon = { Icon(Icons.Rounded.SettingsRemote, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_remotes)) },
                            colors = navItemColors,
                            modifier = Modifier.testTag("nav_tab_remotes")
                        )
                        NavigationBarItem(
                            selected = activeTab == HomeTab.DATABASE,
                            onClick = { activeTab = HomeTab.DATABASE },
                            icon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_database)) },
                            colors = navItemColors,
                            modifier = Modifier.testTag("nav_tab_database")
                        )
                        NavigationBarItem(
                            selected = activeTab == HomeTab.MACROS,
                            onClick = { activeTab = HomeTab.MACROS },
                            icon = { Icon(Icons.Rounded.PlaylistPlay, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_macros)) },
                            colors = navItemColors,
                            modifier = Modifier.testTag("nav_tab_macros")
                        )
                        NavigationBarItem(
                            selected = activeTab == HomeTab.TOOLS,
                            onClick = { activeTab = HomeTab.TOOLS },
                            icon = { Icon(Icons.Rounded.Build, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_tools)) },
                            colors = navItemColors,
                            modifier = Modifier.testTag("nav_tab_tools")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val activeRemote = uiState.selectedRemote
                    ?: if (isExpanded) uiState.filteredRemotes.firstOrNull() ?: uiState.remotes.firstOrNull() else null

                val tabContent: @Composable (Long?) -> Unit = { selectedId ->
                    when (activeTab) {
                        HomeTab.REMOTES -> HomeScreen(
                            uiState = uiState,
                            onFilterSelected = viewModel::setFilter,
                            onRoomSelected = viewModel::setRoomFilter,
                            onMoveRemote = viewModel::moveRemote,
                            onRemoteClick = { viewModel.selectRemote(it) },
                            onDeleteRemote = { pendingDeleteRemote = it },
                            onOpenAddRemote = { showAddRemoteSheet = true },
                            onImportQrPayload = viewModel::importQrPayload,
                            onOpenTestGuide = { showTestGuide = true },
                            onShowMessage = viewModel::showMessage,
                            selectedDeviceId = selectedId
                        )
                        HomeTab.DATABASE -> DatabaseScreen(
                            state = uiState.irdb,
                            onAppear = viewModel::ensureIrdbSyncedIfEmpty,
                            onSyncIndex = { viewModel.syncIrdbIndex(uiState.irdb.selectedSource) },
                            onSearchChange = viewModel::setIrdbSearchQuery,
                            onSelectSource = viewModel::setIrdbSource,
                            onSelectCategory = viewModel::setIrdbCategory,
                            onSelectBrand = viewModel::setIrdbBrand,
                            onDownloadEntry = viewModel::downloadIrdbEntry,
                            onDownloadBatch = viewModel::downloadFilteredBatch,
                            onCancelBatch = viewModel::cancelBatchDownload,
                            onOpenSavedRemote = { id ->
                                viewModel.selectRemote(id)
                                activeTab = HomeTab.REMOTES
                            }
                        )
                        HomeTab.MACROS -> MacrosScreen(
                            macros = uiState.macros,
                            remotes = uiState.remotes,
                            isRunningMacroId = uiState.isRunningMacroId,
                            onRunMacro = viewModel::runMacro,
                            onCreateMacro = viewModel::createMacro,
                            onDeleteMacro = viewModel::deleteMacro
                        )
                        HomeTab.TOOLS -> ToolsScreen(
                            languageCode = uiState.languageCode,
                            remotes = uiState.remotes,
                            notificationBarEnabled = uiState.prefs.notificationBarEnabled,
                            hwVolumeEnabled = uiState.prefs.hwVolumeEnabled,
                            autoReconnect = uiState.prefs.autoReconnect,
                            keepScreenAwake = uiState.prefs.keepScreenAwake,
                            oledDimMode = uiState.prefs.oledDimMode,
                            compactGrid = uiState.prefs.compactGrid,
                            onToggleNotificationBar = viewModel::setNotificationBarEnabled,
                            onToggleHwVolume = viewModel::setHardwareVolumeEnabled,
                            onToggleAutoReconnect = viewModel::setAutoReconnect,
                            onToggleKeepAwake = viewModel::setKeepScreenAwake,
                            onToggleOledDim = viewModel::setOledDimMode,
                            onToggleCompactGrid = viewModel::setCompactGrid,
                            onLanguageChange = viewModel::setLanguage,
                            onOpenAutoFinder = {
                                viewModel.ensureIrdbSyncedIfEmpty()
                                showAutoFinder = true
                            },
                            onRestoreBackupJson = viewModel::restoreBackupJson,
                            onOpenTestGuide = { showTestGuide = true },
                            onShowMessage = viewModel::showMessage
                        )
                    }
                }

                @Composable
                fun RenderRemote(remote: RemoteWithButtons, showBack: Boolean) {
                    RemoteScreen(
                        remote = remote,
                        hasEmitter = uiState.hasIrEmitter,
                        connectionState = uiState.connectionStates[remote.device.id],
                        pulseSequenceId = uiState.pulseSequenceId,
                        lastSendResult = uiState.lastSendResult,
                        acDisplayState = uiState.acStates[remote.device.id] ?: AcDisplayState(),
                        sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                        keepScreenAwake = uiState.prefs.keepScreenAwake,
                        oledDimMode = uiState.prefs.oledDimMode,
                        hwVolumeEnabled = uiState.prefs.hwVolumeEnabled,
                        compactGrid = uiState.prefs.compactGrid,
                        autoReconnect = uiState.prefs.autoReconnect,
                        showBackButton = showBack,
                        onBack = { viewModel.selectRemote(null) },
                        onPressButton = { btn -> viewModel.pressButton(remote, btn) },
                        onLaunchApp = { appKey -> viewModel.launchApp(remote, appKey) },
                        onSendText = { text -> viewModel.sendRemoteText(remote, text) },
                        onSendSpecialKey = { key -> viewModel.sendSpecialKey(remote, key) },
                        onMouseMove = viewModel::sendMouseMove,
                        onMouseClick = viewModel::sendMouseClick,
                        onConnect = { viewModel.connectRemote(remote) },
                        onDisconnect = { viewModel.disconnectRemote(remote) },
                        onOpenAddButton = { showAddButtonSheet = true },
                        onDeleteButton = viewModel::deleteButton,
                        onCustomizeButton = viewModel::customizeButton,
                        onStartSleepTimer = { mins -> viewModel.startSleepTimer(remote, mins) },
                        onCancelSleepTimer = viewModel::cancelSleepTimer,
                        onSaveRoom = { room -> viewModel.saveRemoteRoom(remote.device.id, room) },
                        onSaveMac = { mac -> viewModel.saveRemoteMac(remote.device.id, mac) },
                        onSendWol = { mac -> viewModel.sendWakeOnLan(mac, remote.device.hostAddress) },
                        onToggleKeepAwake = viewModel::setKeepScreenAwake,
                        onToggleOledDim = viewModel::setOledDimMode,
                        onToggleHwVolume = viewModel::setHardwareVolumeEnabled,
                        onToggleCompactGrid = viewModel::setCompactGrid,
                        onShowMessage = viewModel::showMessage
                    )
                }

                if (isExpanded) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(390.dp).fillMaxHeight()) {
                            tabContent(activeRemote?.device?.id)
                        }
                        VerticalDivider(color = HardwareBorder, thickness = 1.dp)
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (activeRemote != null) {
                                RenderRemote(activeRemote, showBack = false)
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.last_signal_idle),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkSecondary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val selected = uiState.selectedRemote
                    if (selected != null) {
                        BackHandler { viewModel.selectRemote(null) }
                        RenderRemote(selected, showBack = true)
                    } else {
                        if (activeTab != HomeTab.REMOTES) {
                            BackHandler { activeTab = HomeTab.REMOTES }
                        }
                        tabContent(null)
                    }
                }

                if (showAddRemoteSheet) {
                    AddRemoteSheet(
                        discoveredWifiDevices = uiState.transportUi.discoveredWifiDevices,
                        isScanningWifi = uiState.transportUi.isScanningWifi,
                        bondedBtDevices = uiState.transportUi.bondedBtDevices,
                        isBtApiSupported = uiState.transportUi.isBtApiSupported,
                        isBtEnabled = uiState.transportUi.isBtEnabled,
                        hasBtPermissions = uiState.transportUi.hasBtPermissions,
                        isBtHidRegistered = uiState.transportUi.isBtHidRegistered,
                        btError = uiState.transportUi.btError,
                        onStartWifiScan = viewModel::startWifiScan,
                        onStopWifiScan = viewModel::stopWifiScan,
                        onRefreshBluetooth = viewModel::refreshBluetoothState,
                        onStartBluetoothHid = viewModel::startBluetoothHid,
                        onCreateIrRemote = { name, brand, type ->
                            showAddRemoteSheet = false
                            viewModel.createRemote(name, brand, type) {}
                        },
                        onOpenImportIr = {
                            showAddRemoteSheet = false
                            showImportIrSheet = true
                        },
                        onAddWifiRemote = { name, brand, ip, port ->
                            showAddRemoteSheet = false
                            viewModel.createWifiRemote(name, brand, ip, port) {}
                        },
                        onAddBluetoothRemote = { name, address ->
                            showAddRemoteSheet = false
                            viewModel.createBluetoothRemote(name, address) {}
                        },
                        onDismiss = { showAddRemoteSheet = false }
                    )
                }

                if (showImportIrSheet) {
                    ImportIrSheet(
                        onDismiss = { showImportIrSheet = false },
                        onImportConfirmed = { name, brand, type, buttons ->
                            showImportIrSheet = false
                            viewModel.importFlipperRemote(name, brand, type, buttons) {}
                        }
                    )
                }

                val currentTargetForAdd = uiState.selectedRemote ?: activeRemote
                if (showAddButtonSheet && currentTargetForAdd != null) {
                    AddCustomButtonSheet(
                        onDismiss = { showAddButtonSheet = false },
                        onSave = { label, format, freq, payload ->
                            showAddButtonSheet = false
                            viewModel.addCustomButton(
                                deviceId = currentTargetForAdd.device.id,
                                label = label,
                                format = format,
                                frequencyHz = freq,
                                payload = payload,
                                existingCount = currentTargetForAdd.buttons.size
                            )
                        }
                    )
                }

                val deleteCandidate = pendingDeleteRemote
                if (deleteCandidate != null) {
                    ConfirmDeleteDialog(
                        remoteName = deleteCandidate.device.name,
                        onDismiss = { pendingDeleteRemote = null },
                        onConfirm = {
                            pendingDeleteRemote = null
                            viewModel.deleteRemote(deleteCandidate)
                        }
                    )
                }

                if (showTestGuide) {
                    HardwareTestGuideDialog(
                        hasEmitter = uiState.hasIrEmitter,
                        onDismiss = { showTestGuide = false }
                    )
                }

                if (showAutoFinder) {
                    AutoFinderSheet(
                        availableBrands = uiState.irdb.allBrands,
                        state = uiState.autoFinder,
                        onSelectBrand = viewModel::selectAutoFinderBrand,
                        onTestNext = viewModel::testNextAutoFinderPower,
                        onToggleAutoCycle = viewModel::toggleAutoFinderAutoCycle,
                        onConfirmMatch = {
                            viewModel.confirmAutoFinderMatch {
                                showAutoFinder = false
                                activeTab = HomeTab.REMOTES
                            }
                        },
                        onDismiss = {
                            viewModel.stopAutoFinderCycle()
                            showAutoFinder = false
                        }
                    )
                }
            }
        }
    }
}
