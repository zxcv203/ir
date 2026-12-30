package com.example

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
import androidx.compose.material.icons.rounded.CloudDownload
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.RemoteWithButtons
import com.example.ui.AcDisplayState
import com.example.ui.PulseIrViewModel
import com.example.ui.screens.AddCustomButtonSheet
import com.example.ui.screens.ConfirmDeleteDialog
import com.example.ui.screens.DatabaseScreen
import com.example.ui.screens.HardwareTestGuideDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportIrSheet
import com.example.ui.screens.NewRemoteDialog
import com.example.ui.screens.RemoteScreen
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PulseIrTheme

private enum class HomeTab {
    REMOTES,
    DATABASE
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
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(HomeTab.REMOTES) }
    var showNewRemoteDialog by remember { mutableStateOf(false) }
    var showImportIrSheet by remember { mutableStateOf(false) }
    var showAddButtonSheet by remember { mutableStateOf(false) }
    var showTestGuide by remember { mutableStateOf(false) }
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
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsRemote,
                                    contentDescription = "Saved remotes"
                                )
                            },
                            label = { Text("Remotes") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AmberGlow,
                                selectedTextColor = AmberGlow,
                                unselectedIconColor = InkSecondary,
                                unselectedTextColor = InkSecondary,
                                indicatorColor = AmberMuted
                            ),
                            modifier = Modifier.testTag("nav_tab_remotes")
                        )
                        NavigationBarItem(
                            selected = activeTab == HomeTab.DATABASE,
                            onClick = { activeTab = HomeTab.DATABASE },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDownload,
                                    contentDescription = "Full device database"
                                )
                            },
                            label = { Text("Database") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AmberGlow,
                                selectedTextColor = AmberGlow,
                                unselectedIconColor = InkSecondary,
                                unselectedTextColor = InkSecondary,
                                indicatorColor = AmberMuted
                            ),
                            modifier = Modifier.testTag("nav_tab_database")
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

                if (isExpanded) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .width(380.dp)
                                .fillMaxHeight()
                        ) {
                            when (activeTab) {
                                HomeTab.REMOTES -> HomeScreen(
                                    uiState = uiState,
                                    onFilterSelected = viewModel::setFilter,
                                    onRemoteClick = { viewModel.selectRemote(it) },
                                    onDeleteRemote = { pendingDeleteRemote = it },
                                    onOpenNewRemote = { showNewRemoteDialog = true },
                                    onOpenImportIr = { showImportIrSheet = true },
                                    onOpenTestGuide = { showTestGuide = true },
                                    selectedDeviceId = activeRemote?.device?.id
                                )
                                HomeTab.DATABASE -> DatabaseScreen(
                                    state = uiState.irdb,
                                    onAppear = viewModel::ensureIrdbSyncedIfEmpty,
                                    onSyncIndex = viewModel::syncIrdbIndex,
                                    onSearchChange = viewModel::setIrdbSearchQuery,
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
                            }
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
                                    onDeleteButton = viewModel::deleteButton
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Select or download a remote",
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
                        BackHandler {
                            viewModel.selectRemote(null)
                        }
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
                            onDeleteButton = viewModel::deleteButton
                        )
                    } else {
                        when (activeTab) {
                            HomeTab.REMOTES -> HomeScreen(
                                uiState = uiState,
                                onFilterSelected = viewModel::setFilter,
                                onRemoteClick = { viewModel.selectRemote(it) },
                                onDeleteRemote = { pendingDeleteRemote = it },
                                onOpenNewRemote = { showNewRemoteDialog = true },
                                onOpenImportIr = { showImportIrSheet = true },
                                onOpenTestGuide = { showTestGuide = true }
                            )
                            HomeTab.DATABASE -> {
                                BackHandler {
                                    activeTab = HomeTab.REMOTES
                                }
                                DatabaseScreen(
                                    state = uiState.irdb,
                                    onAppear = viewModel::ensureIrdbSyncedIfEmpty,
                                    onSyncIndex = viewModel::syncIrdbIndex,
                                    onSearchChange = viewModel::setIrdbSearchQuery,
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
                            }
                        }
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
            }
        }
    }
}
