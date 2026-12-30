package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MacroStepEntity
import com.example.data.MacroWithSteps
import com.example.data.RemoteWithButtons
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.ChassisGlow
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceHigh
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary

@Composable
fun MacrosScreen(
    macros: List<MacroWithSteps>,
    remotes: List<RemoteWithButtons>,
    isRunningMacroId: Long?,
    onRunMacro: (MacroWithSteps) -> Unit,
    onCreateMacro: (name: String, steps: List<MacroStepEntity>) -> Unit,
    onDeleteMacro: (MacroWithSteps) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ChassisGlow, ChassisBlack, ChassisBlack)
                )
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("macros_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                    Text(
                        text = stringResource(R.string.macros_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.macros_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                }
            }

            if (macros.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = DeckSurface,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = AmberGlow,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = stringResource(R.string.macros_empty_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.macros_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                    }
                }
            } else {
                items(macros, key = { it.macro.id }) { item ->
                    val running = isRunningMacroId == item.macro.id
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = if (running) AmberMuted.copy(alpha = 0.55f) else DeckSurface,
                        border = BorderStroke(1.dp, if (running) AmberPrimary else HardwareBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.macro.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.sortedSteps.size} steps • " +
                                            item.sortedSteps.joinToString(" → ") { it.buttonLabel },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkTertiary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDeleteMacro(item) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = InkTertiary
                                    )
                                }
                            }
                            Button(
                                onClick = { onRunMacro(item) },
                                enabled = !running && item.sortedSteps.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPrimary,
                                    contentColor = AmberInk
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (running) "Running…" else "Run Macro")
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateSheet = true },
            containerColor = AmberPrimary,
            contentColor = AmberInk,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("fab_new_macro")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.macros_create)
            )
        }
    }

    if (showCreateSheet) {
        CreateMacroSheet(
            remotes = remotes,
            onDismiss = { showCreateSheet = false },
            onSave = { name, steps ->
                showCreateSheet = false
                onCreateMacro(name, steps)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateMacroSheet(
    remotes: List<RemoteWithButtons>,
    onDismiss: () -> Unit,
    onSave: (name: String, steps: List<MacroStepEntity>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var macroName by remember { mutableStateOf("Cinema Mode") }
    var selectedDelay by remember { mutableLongStateOf(600L) }
    var activeRemoteId by remember { mutableLongStateOf(remotes.firstOrNull()?.device?.id ?: -1L) }
    val steps = remember { mutableStateListOf<MacroStepEntity>() }

    val selectedRemote = remotes.firstOrNull { it.device.id == activeRemoteId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.macros_create),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
            OutlinedTextField(
                value = macroName,
                onValueChange = { macroName = it },
                label = { Text("Scene / Macro name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = pulseTextFieldColors()
            )
            Text("DELAY BETWEEN STEPS", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(300L, 600L, 1200L).forEach { delay ->
                    FilterChip(
                        selected = selectedDelay == delay,
                        onClick = { selectedDelay = delay },
                        label = { Text("${delay}ms") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ChassisBlack,
                            labelColor = InkSecondary,
                            selectedContainerColor = AmberMuted,
                            selectedLabelColor = AmberGlow
                        )
                    )
                }
            }
            if (remotes.isNotEmpty()) {
                Text("ADD STEPS FROM REMOTE", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    remotes.take(4).forEach { remote ->
                        FilterChip(
                            selected = activeRemoteId == remote.device.id,
                            onClick = { activeRemoteId = remote.device.id },
                            label = { Text(remote.device.name, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChassisBlack,
                                labelColor = InkSecondary,
                                selectedContainerColor = AmberMuted,
                                selectedLabelColor = AmberGlow
                            )
                        )
                    }
                }
                val btns = selectedRemote?.sortedButtons.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    btns.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { b ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            steps.add(
                                                MacroStepEntity(
                                                    macroId = 0L,
                                                    buttonId = b.id,
                                                    remoteName = selectedRemote?.device?.name.orEmpty(),
                                                    buttonLabel = b.label,
                                                    delayAfterMs = selectedDelay,
                                                    stepOrder = steps.size
                                                )
                                            )
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeckSurfaceHigh,
                                    border = BorderStroke(1.dp, HardwareBorder)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                        Text(
                                            text = "+ ${b.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            if (steps.isNotEmpty()) {
                Text(
                    text = "SEQUENCE (${steps.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberGlow
                )
                steps.forEachIndexed { idx, s ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ChassisBlack,
                        border = BorderStroke(1.dp, HardwareBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${s.remoteName} → ${s.buttonLabel} (${s.delayAfterMs}ms)",
                                style = MaterialTheme.typography.labelMedium,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { steps.removeAt(idx) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove step", tint = InkTertiary)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onSave(macroName.trim(), steps.toList()) },
                enabled = macroName.isNotBlank() && steps.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = AmberInk
                )
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}
