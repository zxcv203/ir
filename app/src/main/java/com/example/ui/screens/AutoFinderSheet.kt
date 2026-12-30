package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.IrdbEntryEntity
import com.example.ir.FlipperParseResult
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StatusEmerald

data class AutoFinderState(
    val selectedBrand: String? = null,
    val candidates: List<IrdbEntryEntity> = emptyList(),
    val currentIndex: Int = 0,
    val isTesting: Boolean = false,
    val isAutoCycling: Boolean = false,
    val currentParsed: FlipperParseResult? = null,
    val currentPowerLabel: String? = null,
    val statusText: String = "Select a brand to test Power codes"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoFinderSheet(
    availableBrands: List<String>,
    state: AutoFinderState,
    onSelectBrand: (String) -> Unit,
    onTestNext: () -> Unit,
    onToggleAutoCycle: () -> Unit,
    onConfirmMatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoMode,
                    contentDescription = null,
                    tint = AmberGlow
                )
                Text(
                    text = "Auto-Finder Power Tester",
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary
                )
            }
            Text(
                text = "Point your phone at the device. Cycle Power codes from synced databases until it responds, then save the working model.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )

            if (availableBrands.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ChassisBlack,
                    border = BorderStroke(1.dp, HardwareBorder)
                ) {
                    Text(
                        text = "Open the Database tab and sync first so Auto-Finder has brands to test.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberGlow,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Text("BRAND", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(availableBrands.take(40)) { brand ->
                        val selected = state.selectedBrand == brand
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectBrand(brand) },
                            label = { Text(brand) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ChassisBlack,
                                labelColor = InkSecondary,
                                selectedContainerColor = AmberMuted,
                                selectedLabelColor = AmberGlow
                            )
                        )
                    }
                }
            }

            if (state.candidates.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = ChassisBlack,
                    border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Code ${state.currentIndex.coerceAtLeast(1)} / ${state.candidates.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberGlow
                            )
                            if (state.isTesting) {
                                CircularProgressIndicator(
                                    color = AmberGlow,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = {
                                (state.currentIndex.toFloat() / state.candidates.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                            },
                            color = AmberPrimary,
                            trackColor = DeckSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTestNext,
                        enabled = !state.isTesting,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = AmberInk
                        )
                    ) {
                        Text("Test Next Power")
                    }
                    OutlinedButton(
                        onClick = onToggleAutoCycle,
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow)
                    ) {
                        Icon(
                            imageVector = if (state.isAutoCycling) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.isAutoCycling) "Stop" else "Auto")
                    }
                }

                if (state.currentParsed != null) {
                    Button(
                        onClick = onConfirmMatch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusEmerald,
                            contentColor = ChassisBlack
                        )
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("It worked! Save this remote")
                    }
                }
            }
        }
    }
}
