package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BackupExporter
import com.example.data.RemoteWithButtons
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.ChassisGlow
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

@Composable
fun ToolsScreen(
    languageCode: String,
    remotes: List<RemoteWithButtons>,
    notificationBarEnabled: Boolean,
    hwVolumeEnabled: Boolean,
    autoReconnect: Boolean,
    keepScreenAwake: Boolean,
    oledDimMode: Boolean,
    compactGrid: Boolean,
    onToggleNotificationBar: (Boolean) -> Unit,
    onToggleHwVolume: (Boolean) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleKeepAwake: (Boolean) -> Unit,
    onToggleOledDim: (Boolean) -> Unit,
    onToggleCompactGrid: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onOpenAutoFinder: () -> Unit,
    onRestoreBackupJson: (String) -> Unit,
    onOpenTestGuide: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleNotificationBar(true)
        else onShowMessage("Notification permission denied")
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            val json = BackupExporter.exportLibraryToJson(remotes)
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            onShowMessage(if (ok) "Exported ${remotes.size} remotes to JSON backup" else "Backup export failed")
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                onShowMessage("Could not read backup JSON")
            } else {
                onRestoreBackupJson(text)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ChassisGlow, ChassisBlack, ChassisBlack)
                )
            )
            .testTag("tools_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.tools_title),
                style = MaterialTheme.typography.headlineLarge,
                color = InkPrimary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Language switch (System / Arabic RTL / English LTR)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = AmberGlow)
                        Text(
                            text = stringResource(R.string.tools_language),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "system" to stringResource(R.string.lang_system),
                            "ar" to stringResource(R.string.lang_ar),
                            "en" to stringResource(R.string.lang_en)
                        ).forEach { (code, label) ->
                            val selected = languageCode == code
                            FilterChip(
                                selected = selected,
                                onClick = { onLanguageChange(code) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ChassisBlack,
                                    labelColor = InkSecondary,
                                    selectedContainerColor = AmberMuted,
                                    selectedLabelColor = AmberGlow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HardwareBorder,
                                    selectedBorderColor = AmberPrimary
                                )
                            )
                        }
                    }
                }
            }
        }

        // Auto-Finder Power Tester card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoMode, contentDescription = null, tint = AmberGlow)
                        Text(
                            text = stringResource(R.string.tools_autofinder_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.tools_autofinder_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                    Button(
                        onClick = onOpenAutoFinder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_autofinder_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = AmberInk
                        )
                    ) {
                        Text(stringResource(R.string.action_auto_finder))
                    }
                }
            }
        }

        // Backup & Restore (JSON)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, tint = AmberGlow)
                        Text(
                            text = stringResource(R.string.tools_backup_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                    Button(
                        onClick = { exportBackupLauncher.launch("pulseir_backup.json") },
                        enabled = remotes.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberMuted,
                            contentColor = AmberGlow
                        )
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.tools_export_json))
                    }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HardwareBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.tools_import_json))
                    }
                }
            }
        }

        // Universal remote preferences & Notification Bar
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.remote_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    ToolsSwitchRow(stringResource(R.string.pref_notif_bar), notificationBarEnabled) { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onToggleNotificationBar(enable)
                        }
                    }
                    ToolsSwitchRow(stringResource(R.string.pref_hw_volume), hwVolumeEnabled, onToggleHwVolume)
                    ToolsSwitchRow(stringResource(R.string.pref_auto_reconnect), autoReconnect, onToggleAutoReconnect)
                    ToolsSwitchRow(stringResource(R.string.pref_keep_awake), keepScreenAwake, onToggleKeepAwake)
                    ToolsSwitchRow(stringResource(R.string.pref_oled_dim), oledDimMode, onToggleOledDim)
                    ToolsSwitchRow(stringResource(R.string.pref_compact_grid), compactGrid, onToggleCompactGrid)
                }
            }
        }

        // Widget & Quick Settings Tile info
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = DeckSurface,
                border = BorderStroke(1.dp, HardwareBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Widgets, contentDescription = null, tint = AmberGlow)
                        Text(
                            text = stringResource(R.string.tools_widget_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.tools_widget_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                    OutlinedButton(
                        onClick = onOpenTestGuide,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HardwareBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                    ) {
                        Icon(Icons.Rounded.HelpOutline, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_test_guide))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = AmberInk, checkedTrackColor = AmberPrimary)
        )
    }
}
