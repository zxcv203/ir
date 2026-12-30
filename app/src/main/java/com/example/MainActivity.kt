package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.RemoteWithButtons
import com.example.ui.AcDisplayState
import com.example.ui.PulseIrViewModel
import com.example.ui.screens.AddCustomButtonSheet
import com.example.ui.screens.AutoFinderSheet
import com.example.ui.screens.ConfirmDeleteDialog
import com.example.ui.screens.DatabaseScreen
import com.example.ui.screens.HardwareTestGuideDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportIrSheet
import com.example.ui.screens.MacrosScreen
import com.example.ui.screens.NewRemoteDialog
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PulseIrTheme {
                PulseIrApp()
            }
        }
    }
}

@Composable
fun PulseIrApp(
    viewModel: PulseIrViewModel = viewModel()
) {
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
    uiState: com.example.ui.PulseIrUiState
) {
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(HomeTab.REMOTES) }
    var showNewRemoteDialog by remember { mutableStateOf(false) }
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
                            onRemoteClick = { viewModel.selectRemote(it) },
                            onDeleteRemote = { pendingDeleteRemote = it },
                            onOpenNewRemote = { showNewRemoteDialog = true },
                            onOpenImportIr = { showImportIrSheet = true },
                            onOpenTestGuide = { showTestGuide = true },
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

                if (isExpanded) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .width(390.dp)
                                .fillMaxHeight()
                        ) {
                            tabContent(activeRemote?.device?.id)
                        }
                        VerticalDivider(color = HardwareBorder, thickness = 1.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            if (activeRemote != null) {
                                RemoteScreen(
                                    remote = activeRemote,
                                    hasEmitter = uiState.hasIrEmitter,
                                    pulseSequenceId = uiState.pulseSequenceId,
                                    lastTransmission = uiState.lastTransmission,
                                    acDisplayState = uiState.acStates[activeRemote.device.id] ?: AcDisplayState(),
                                    showBackButton = false,
                                    onBack = {},
                                    onPressButton = viewModel::transmitButton,
                                    onOpenAddButton = { showAddButtonSheet = true },
                                    onDeleteButton = viewModel::deleteButton,
                                    onShowMessage = viewModel::showMessage
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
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
                        RemoteScreen(
                            remote = selected,
                            hasEmitter = uiState.hasIrEmitter,
                            pulseSequenceId = uiState.pulseSequenceId,
                            lastTransmission = uiState.lastTransmission,
                            acDisplayState = uiState.acStates[selected.device.id] ?: AcDisplayState(),
                            showBackButton = true,
                            onBack = { viewModel.selectRemote(null) },
                            onPressButton = viewModel::transmitButton,
                            onOpenAddButton = { showAddButtonSheet = true },
                            onDeleteButton = viewModel::deleteButton,
                            onShowMessage = viewModel::showMessage
                        )
                    } else {
                        if (activeTab != HomeTab.REMOTES) {
                            BackHandler { activeTab = HomeTab.REMOTES }
                        }
                        tabContent(null)
                    }
                }

                if (showNewRemoteDialog) {
                    NewRemoteDialog(
                        onDismiss = { showNewRemoteDialog = false },
                        onCreate = { name, brand, type ->
                            showNewRemoteDialog = false
                            viewModel.createRemote(name, brand, type) {}
                        }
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
