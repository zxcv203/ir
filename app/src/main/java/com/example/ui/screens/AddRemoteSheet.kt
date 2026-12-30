package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ir.DeviceType
import com.example.transport.BluetoothBondedDevice
import com.example.transport.BluetoothHidManager
import com.example.transport.ConnectionType
import com.example.transport.DiscoveredWifiDevice
import com.example.transport.WifiRemoteManager
import com.example.transport.WifiTvBrand
import com.example.ui.components.deviceTypeIcon
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.BtIndigo
import com.example.ui.theme.BtIndigoMuted
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.WifiCyan
import com.example.ui.theme.WifiCyanMuted

/**
 * Unified **Add Remote** modal sheet with sleek segmented mode tabs:
 * **IR Blaster | Wi-Fi Smart TV | Bluetooth Remote**.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRemoteSheet(
    discoveredWifiDevices: List<DiscoveredWifiDevice>,
    isScanningWifi: Boolean,
    bondedBtDevices: List<BluetoothBondedDevice>,
    isBtApiSupported: Boolean,
    isBtEnabled: Boolean,
    hasBtPermissions: Boolean,
    isBtHidRegistered: Boolean,
    btError: String?,
    onStartWifiScan: () -> Unit,
    onStopWifiScan: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onStartBluetoothHid: () -> Unit,
    onCreateIrRemote: (name: String, brand: String, type: DeviceType) -> Unit,
    onOpenImportIr: () -> Unit,
    onAddWifiRemote: (name: String, brand: WifiTvBrand, ip: String, port: Int) -> Unit,
    onAddBluetoothRemote: (name: String, address: String) -> Unit,
    onDismiss: () -> Unit,
    initialTab: ConnectionType = ConnectionType.IR
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(initialTab) }

    DisposableEffect(Unit) {
        onDispose { onStopWifiScan() }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onStopWifiScan()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.add_remote_title),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )

            // Segmented mode selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ChassisBlack)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeTabPill(
                    label = stringResource(R.string.mode_ir),
                    icon = Icons.Rounded.SettingsRemote,
                    selected = activeTab == ConnectionType.IR,
                    accent = AmberGlow,
                    accentBg = AmberMuted,
                    onClick = { activeTab = ConnectionType.IR },
                    tag = "add_tab_ir",
                    modifier = Modifier.weight(1f)
                )
                ModeTabPill(
                    label = stringResource(R.string.mode_wifi),
                    icon = Icons.Rounded.Wifi,
                    selected = activeTab == ConnectionType.WIFI,
                    accent = WifiCyan,
                    accentBg = WifiCyanMuted,
                    onClick = { activeTab = ConnectionType.WIFI },
                    tag = "add_tab_wifi",
                    modifier = Modifier.weight(1f)
                )
                ModeTabPill(
                    label = stringResource(R.string.mode_bt),
                    icon = Icons.Rounded.Bluetooth,
                    selected = activeTab == ConnectionType.BLUETOOTH_HID,
                    accent = BtIndigo,
                    accentBg = BtIndigoMuted,
                    onClick = { activeTab = ConnectionType.BLUETOOTH_HID },
                    tag = "add_tab_bt",
                    modifier = Modifier.weight(1f)
                )
            }

            when (activeTab) {
                ConnectionType.IR -> IrTabContent(
                    onCreate = onCreateIrRemote,
                    onOpenImportIr = onOpenImportIr
                )
                ConnectionType.WIFI -> WifiTabContent(
                    discoveredDevices = discoveredWifiDevices,
                    isScanning = isScanningWifi,
                    onStartScan = onStartWifiScan,
                    onAddWifiRemote = onAddWifiRemote
                )
                ConnectionType.BLUETOOTH_HID -> BluetoothTabContent(
                    bondedDevices = bondedBtDevices,
                    isApiSupported = isBtApiSupported,
                    isBtEnabled = isBtEnabled,
                    hasPermissions = hasBtPermissions,
                    isHidRegistered = isBtHidRegistered,
                    errorText = btError,
                    onRefresh = onRefreshBluetooth,
                    onStartHid = onStartBluetoothHid,
                    onAddBluetoothRemote = onAddBluetoothRemote
                )
            }
        }
    }
}

@Composable
private fun ModeTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    accentBg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accentBg else ChassisBlack,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.7f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else InkSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IrTabContent(
    onCreate: (String, String, DeviceType) -> Unit,
    onOpenImportIr: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(DeviceType.TV) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Remote Name") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ir_remote_name_input"),
            colors = fieldColors()
        )
        OutlinedTextField(
            value = brand,
            onValueChange = { brand = it },
            label = { Text("Brand (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeviceType.entries.forEach { dt ->
                FilterChip(
                    selected = type == dt,
                    onClick = { type = dt },
                    label = { Text(dt.displayName) },
                    leadingIcon = {
                        Icon(
                            imageVector = deviceTypeIcon(dt),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ChassisBlack,
                        labelColor = InkSecondary,
                        selectedContainerColor = AmberMuted,
                        selectedLabelColor = AmberGlow,
                        selectedLeadingIconColor = AmberGlow
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = type == dt,
                        borderColor = HardwareBorder,
                        selectedBorderColor = AmberPrimary
                    )
                )
            }
        }
        Button(
            onClick = { if (name.isNotBlank()) onCreate(name, brand, type) },
            enabled = name.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("create_ir_remote_btn"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = AmberInk)
        ) {
            Text(stringResource(R.string.action_new_remote))
        }
        OutlinedButton(
            onClick = onOpenImportIr,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ir_tab_import_btn"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow)
        ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_import_ir))
        }
    }
}

@Composable
private fun WifiTabContent(
    discoveredDevices: List<DiscoveredWifiDevice>,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onAddWifiRemote: (String, WifiTvBrand, String, Int) -> Unit
) {
    var selectedBrand by remember { mutableStateOf(WifiTvBrand.SAMSUNG) }
    var ipInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf(WifiTvBrand.SAMSUNG.defaultPort.toString()) }
    var customName by remember { mutableStateOf("") }
    var ipError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (discoveredDevices.isEmpty() && !isScanning) onStartScan()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = WifiCyan
                    )
                } else {
                    Icon(Icons.Rounded.Radar, contentDescription = null, tint = WifiCyan, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = if (isScanning) stringResource(R.string.wifi_scanning)
                    else stringResource(R.string.wifi_discovered_header),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
            }
            OutlinedButton(
                onClick = onStartScan,
                enabled = !isScanning,
                modifier = Modifier
                    .height(40.dp)
                    .testTag("wifi_scan_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, WifiCyan.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = WifiCyan)
            ) {
                Text(stringResource(R.string.wifi_scan_now), style = MaterialTheme.typography.labelMedium)
            }
        }

        if (discoveredDevices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                discoveredDevices.forEach { dev ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onAddWifiRemote(dev.name, dev.brand, dev.ip, dev.port)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = ChassisBlack,
                        border = BorderStroke(1.dp, WifiCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(WifiCyanMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = null, tint = WifiCyan, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Text(
                                    "${dev.brand.displayName} • ${dev.ip}:${dev.port} • ${dev.source}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Text(stringResource(R.string.action_connect), style = MaterialTheme.typography.labelLarge, color = WifiCyan)
                        }
                    }
                }
            }
        } else if (!isScanning) {
            Text(
                text = stringResource(R.string.wifi_none_found),
                style = MaterialTheme.typography.bodySmall,
                color = InkTertiary
            )
        }

        // Manual IP fallback
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = ChassisBlack,
            border = BorderStroke(1.dp, HardwareBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.wifi_manual_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = InkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WifiTvBrand.entries.forEach { brand ->
                        val selected = selectedBrand == brand
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedBrand = brand
                                portInput = brand.defaultPort.toString()
                            },
                            label = { Text(brand.displayName, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = DeckSurface,
                                labelColor = InkSecondary,
                                selectedContainerColor = WifiCyanMuted,
                                selectedLabelColor = WifiCyan
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HardwareBorder,
                                selectedBorderColor = WifiCyan
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = {
                            ipInput = it
                            ipError = null
                        },
                        label = { Text(stringResource(R.string.wifi_ip_hint)) },
                        singleLine = true,
                        isError = ipError != null,
                        modifier = Modifier
                            .weight(1.7f)
                            .testTag("wifi_manual_ip_input"),
                        colors = fieldColors()
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                        colors = fieldColors()
                    )
                }
                if (ipError != null) {
                    Text(ipError!!, style = MaterialTheme.typography.labelSmall, color = PowerCrimsonBright)
                }
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Remote Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors()
                )
                Button(
                    onClick = {
                        val trimmedIp = ipInput.trim()
                        if (!WifiRemoteManager.isValidIpv4(trimmedIp)) {
                            ipError = "Enter a valid IPv4 address (e.g. 192.168.1.50)"
                        } else {
                            val port = portInput.toIntOrNull()?.takeIf { it in 1..65535 } ?: selectedBrand.defaultPort
                            val name = customName.trim().ifBlank { "${selectedBrand.displayName} ($trimmedIp)" }
                            onAddWifiRemote(name, selectedBrand, trimmedIp, port)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("wifi_manual_connect_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WifiCyan, contentColor = ChassisBlack)
                ) {
                    Text(stringResource(R.string.wifi_connect_save))
                }
            }
        }
    }
}

@Composable
private fun BluetoothTabContent(
    bondedDevices: List<BluetoothBondedDevice>,
    isApiSupported: Boolean,
    isBtEnabled: Boolean,
    hasPermissions: Boolean,
    isHidRegistered: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onStartHid: () -> Unit,
    onAddBluetoothRemote: (String, String) -> Unit
) {
    val context = LocalContext.current
    var permDenied by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        permDenied = !allGranted
        if (allGranted) {
            onStartHid()
            onRefresh()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onStartHid()
        onRefresh()
    }

    LaunchedEffect(hasPermissions, isBtEnabled) {
        if (hasPermissions && isBtEnabled) {
            onStartHid()
            onRefresh()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!isApiSupported) {
            InfoBannerCard(
                title = "Android 9.0+ Required",
                body = "Bluetooth HID Device mode is only supported on Android 9.0 (API 28) or newer.",
                accent = PowerCrimsonBright
            )
            return@Column
        }

        if (!hasPermissions || permDenied) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = BtIndigoMuted,
                border = BorderStroke(1.dp, BtIndigo.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.bt_permission_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.bt_permission_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val perms = BluetoothHidManager.requiredPermissions()
                                if (perms.isNotEmpty()) permLauncher.launch(perms)
                            },
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("bt_grant_permissions_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BtIndigo, contentColor = ChassisBlack)
                        ) {
                            Text(stringResource(R.string.bt_grant_permissions))
                        }
                        if (permDenied) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HardwareBorder)
                            ) {
                                Text("Settings", color = InkPrimary)
                            }
                        }
                    }
                }
            }
            return@Column
        }

        if (!isBtEnabled) {
            InfoBannerCard(
                title = stringResource(R.string.bt_disabled_title),
                body = stringResource(R.string.bt_disabled_desc),
                accent = AmberGlow
            )
            Button(
                onClick = {
                    runCatching { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BtIndigo, contentColor = ChassisBlack)
            ) {
                Text(stringResource(R.string.bt_turn_on))
            }
            return@Column
        }

        // Ready state
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isHidRegistered) StatusEmerald else AmberGlow)
                )
                Text(
                    text = if (isHidRegistered) stringResource(R.string.bt_hid_ready)
                    else stringResource(R.string.bt_hid_starting),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                        }
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BtIndigo.copy(alpha = 0.6f))
            ) {
                Text(stringResource(R.string.bt_make_discoverable), style = MaterialTheme.typography.labelSmall, color = BtIndigo)
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(errorText, style = MaterialTheme.typography.labelSmall, color = PowerCrimsonBright)
        }

        Text(
            text = stringResource(R.string.bt_paired_header),
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary
        )

        if (bondedDevices.isEmpty()) {
            InfoBannerCard(
                title = stringResource(R.string.bt_no_paired_title),
                body = stringResource(R.string.bt_no_paired_desc),
                accent = BtIndigo
            )
            OutlinedButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Text(stringResource(R.string.bt_open_settings), color = InkPrimary)
            }
        } else {
            bondedDevices.forEach { dev ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onAddBluetoothRemote(dev.name, dev.address) },
                    shape = RoundedCornerShape(14.dp),
                    color = ChassisBlack,
                    border = BorderStroke(
                        1.dp,
                        if (dev.isConnected) StatusEmerald else BtIndigo.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BtIndigoMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = BtIndigo, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(dev.address, style = MaterialTheme.typography.labelSmall, color = InkTertiary)
                        }
                        Text(
                            text = if (dev.isConnected) stringResource(R.string.status_connected)
                            else stringResource(R.string.action_connect),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (dev.isConnected) StatusEmerald else BtIndigo
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoBannerCard(
    title: String,
    body: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = DeckSurfaceHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = accent)
            Text(body, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AmberPrimary,
    unfocusedBorderColor = HardwareBorder,
    focusedContainerColor = ChassisBlack,
    unfocusedContainerColor = ChassisBlack,
    focusedTextColor = InkPrimary,
    unfocusedTextColor = InkPrimary,
    cursorColor = AmberGlow
)
