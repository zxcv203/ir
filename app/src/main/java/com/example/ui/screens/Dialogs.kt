package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ir.DeviceType
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PowerCrimson

@Composable
fun NewRemoteDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, brand: String, type: DeviceType) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(DeviceType.TV) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckSurface,
        title = {
            Text(
                text = "New Remote",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Remote name") },
                    placeholder = { Text("e.g. Office TV") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_remote_name_input"),
                    colors = pulseTextFieldColors()
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Brand") },
                    placeholder = { Text("e.g. LG, Sony, Daikin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = pulseTextFieldColors()
                )
                Text(
                    text = "DEVICE TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeviceType.entries.forEach { type ->
                        val selected = selectedType == type
                        FilterChip(
                            selected = selected,
                            onClick = { selectedType = type },
                            label = { Text(type.displayName) },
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
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), brand.trim(), selectedType) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = AmberInk
                ),
                modifier = Modifier.testTag("confirm_new_remote_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    remoteName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckSurface,
        title = {
            Text(
                text = "Delete Remote?",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
        },
        text = {
            Text(
                text = "Remove \"$remoteName\" and all saved IR buttons from this device?",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PowerCrimson,
                    contentColor = InkPrimary
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

@Composable
fun HardwareTestGuideDialog(
    hasEmitter: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckSurface,
        title = {
            Text(
                text = "Testing on Real Hardware",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (hasEmitter) {
                        "Your device reports an active IR emitter."
                    } else {
                        "This device has no IR emitter, so PulseIR is running safely in Preview Mode."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberGlow
                )
                GuideStep("1. Use an IR phone", "Install PulseIR on an Android phone with a top-edge IR blaster (e.g. Xiaomi, Poco, Redmi, Huawei, or OnePlus 12).")
                GuideStep("2. Camera viewfinder check", "Point the phone's IR LED toward a second phone's camera (or a webcam). Tap Power — you should see a faint violet/white flash.")
                GuideStep("3. Aim line-of-sight", "Hold within 3–5 m directly facing the TV, AC, or receiver sensor window with no obstructions.")
                GuideStep("4. Flipper-IRDB codes", "Download any .ir file from the Flipper-IRDB repository and import it using the amber + button (NEC, NECext, and RAW supported).")
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = AmberInk
                )
            ) {
                Text("Got it")
            }
        }
    )
}

@Composable
private fun GuideStep(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = InkPrimary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = InkSecondary
        )
    }
}
