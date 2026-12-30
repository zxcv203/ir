package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ir.IrFormat
import com.example.ir.IrManagerHelper
import com.example.ir.IrValidationState
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.PowerCrimsonContainer
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCustomButtonSheet(
    onDismiss: () -> Unit,
    onSave: (label: String, format: IrFormat, frequencyHz: Int, payload: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember { mutableStateOf("") }
    var format by remember { mutableStateOf(IrFormat.NEC) }
    var frequencyText by remember { mutableStateOf("38000") }
    var payload by remember { mutableStateOf("") }

    val parsedFreq = frequencyText.trim().toIntOrNull() ?: IrManagerHelper.DEFAULT_NEC_FREQUENCY_HZ
    val validation by remember(format, parsedFreq, payload) {
        derivedStateOf {
            IrManagerHelper.validateAndPreview(format, parsedFreq, payload)
        }
    }
    val canSave = label.isNotBlank() && validation is IrValidationState.Valid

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Add Custom Button",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
            Text(
                text = "Paste an NEC hex pair, Pronto Hex code, or raw microsecond timing array.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Button label") },
                placeholder = { Text("e.g. HDMI 3, Night Mode, Sub+") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_button_label_input"),
                colors = pulseTextFieldColors()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SIGNAL FORMAT",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IrFormat.entries.forEach { option ->
                        val selected = format == option
                        FilterChip(
                            selected = selected,
                            onClick = {
                                format = option
                                payload = when (option) {
                                    IrFormat.NEC -> "04:08"
                                    IrFormat.PRONTO -> "0000 006D 0006 0000 0156 00AB 0016 0016 0016 0041 0016 0016 0016 0041 0016 0689"
                                    IrFormat.RAW -> "9000 4500 562 562 562 1687 562 562 562 40000"
                                }
                            },
                            label = { Text(option.displayName) },
                            modifier = Modifier.testTag("format_chip_${option.name.lowercase()}"),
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

            if (format == IrFormat.RAW) {
                OutlinedTextField(
                    value = frequencyText,
                    onValueChange = { frequencyText = it.filter(Char::isDigit) },
                    label = { Text("Carrier frequency (Hz)") },
                    placeholder = { Text("38000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = pulseTextFieldColors()
                )
            }

            OutlinedTextField(
                value = payload,
                onValueChange = { payload = it },
                label = {
                    Text(
                        when (format) {
                            IrFormat.NEC -> "NEC Address:Command Hex"
                            IrFormat.PRONTO -> "Pronto Hex String (0000 ...)"
                            IrFormat.RAW -> "Raw Microsecond Durations"
                        }
                    )
                },
                placeholder = {
                    Text(
                        when (format) {
                            IrFormat.NEC -> "04:08 or NECext:0707:FD02"
                            IrFormat.PRONTO -> "0000 006D 0022 0002 ..."
                            IrFormat.RAW -> "9000 4500 562 562 ..."
                        }
                    )
                },
                textStyle = MaterialTheme.typography.labelMedium,
                minLines = if (format == IrFormat.NEC) 1 else 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_button_payload_input"),
                colors = pulseTextFieldColors()
            )

            // Live validation feedback card
            when (val v = validation) {
                IrValidationState.Empty -> Unit
                is IrValidationState.Valid -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StatusEmeraldContainer,
                        border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Valid signal",
                                tint = StatusEmerald
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${v.protocolLabel} • %.1f kHz • ${v.pulseCount} pulses (%.1f ms)"
                                    .format(v.frequencyHz / 1000.0, v.totalDurationMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = InkPrimary
                            )
                        }
                    }
                }
                is IrValidationState.Invalid -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = PowerCrimsonContainer,
                        border = BorderStroke(1.dp, PowerCrimsonBright.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Invalid signal",
                                tint = PowerCrimsonBright
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = v.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val validState = validation as? IrValidationState.Valid ?: return@Button
                    onSave(label.trim(), format, validState.frequencyHz, payload.trim())
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_custom_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = AmberInk,
                    disabledContainerColor = HardwareBorder,
                    disabledContentColor = InkSecondary
                )
            ) {
                Text("Save Button", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
fun pulseTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AmberPrimary,
    unfocusedBorderColor = HardwareBorder,
    focusedLabelColor = AmberGlow,
    unfocusedLabelColor = InkSecondary,
    cursorColor = AmberPrimary,
    focusedTextColor = InkPrimary,
    unfocusedTextColor = InkPrimary,
    focusedContainerColor = ChassisBlack,
    unfocusedContainerColor = ChassisBlack
)
