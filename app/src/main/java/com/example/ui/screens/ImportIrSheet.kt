package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ir.DeviceType
import com.example.ir.FlipperIrParser
import com.example.ir.FlipperParseResult
import com.example.ir.ParsedFlipperButton
import com.example.ui.components.FormatBadge
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ChassisBlack
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.HardwareBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.PowerCrimsonBright
import com.example.ui.theme.PowerCrimsonContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportIrSheet(
    onDismiss: () -> Unit,
    onImportConfirmed: (
        name: String,
        brand: String,
        type: DeviceType,
        buttons: List<ParsedFlipperButton>
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var rawText by remember { mutableStateOf("") }
    var fileNameHint by remember { mutableStateOf<String?>(null) }
    var parseResult by remember { mutableStateOf<FlipperParseResult?>(null) }
    var parseError by remember { mutableStateOf<String?>(null) }

    var remoteName by remember { mutableStateOf("") }
    var remoteBrand by remember { mutableStateOf("") }
    var remoteType by remember { mutableStateOf(DeviceType.TV) }

    fun runParse(text: String, hint: String?) {
        rawText = text
        fileNameHint = hint
        FlipperIrParser.parse(text, hint).fold(
            onSuccess = { parsed ->
                parseResult = parsed
                parseError = null
                remoteName = parsed.suggestedName
                remoteBrand = parsed.suggestedBrand
                remoteType = parsed.suggestedType
            },
            onFailure = { err ->
                parseResult = null
                parseError = err.message ?: "Unable to parse .ir file."
            }
        )
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val displayName = resolveDisplayName(context, uri)
            if (content.isNullOrBlank()) {
                parseError = "Could not read selected file."
            } else {
                runParse(content, displayName)
            }
        }
    }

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
                text = "Import Flipper-IRDB (.ir)",
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )
            Text(
                text = "Pick a .ir file using Android's system picker (no storage permission required) or paste Flipper IR contents directly.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { documentPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_ir_file_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileOpen,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose .ir")
                }

                OutlinedButton(
                    onClick = { runParse(FlipperIrParser.SAMPLE_FLIPPER_IR, "Samsung_TV_Sample.ir") },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("load_sample_ir_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HardwareBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Sample")
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("Flipper .ir content") },
                placeholder = { Text("Filetype: IR signals file\nVersion: 1\nname: Power\ntype: parsed...") },
                textStyle = MaterialTheme.typography.labelMedium,
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paste_ir_content_input"),
                colors = pulseTextFieldColors()
            )

            if (rawText.isNotBlank() && parseResult == null) {
                Button(
                    onClick = { runParse(rawText, fileNameHint) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberMuted,
                        contentColor = AmberGlow
                    )
                ) {
                    Text("Parse .ir Preview")
                }
            }

            if (parseError != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = PowerCrimsonContainer,
                    border = BorderStroke(1.dp, PowerCrimsonBright.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = parseError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            val parsed = parseResult
            if (parsed != null) {
                OutlinedTextField(
                    value = remoteName,
                    onValueChange = { remoteName = it },
                    label = { Text("Remote name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = pulseTextFieldColors()
                )
                OutlinedTextField(
                    value = remoteBrand,
                    onValueChange = { remoteBrand = it },
                    label = { Text("Brand") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = pulseTextFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeviceType.entries.forEach { t ->
                        val selected = remoteType == t
                        FilterChip(
                            selected = selected,
                            onClick = { remoteType = t },
                            label = { Text(t.displayName) },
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

                Text(
                    text = "PARSED SIGNALS (${parsed.buttons.count { it.selected }} SELECTED)",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    parsed.buttons.forEachIndexed { index, btn ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val updated = parsed.buttons.toMutableList()
                                    updated[index] = btn.copy(selected = !btn.selected)
                                    parseResult = parsed.copy(buttons = updated)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = ChassisBlack,
                            border = BorderStroke(1.dp, HardwareBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = btn.selected,
                                    onCheckedChange = { checked ->
                                        val updated = parsed.buttons.toMutableList()
                                        updated[index] = btn.copy(selected = checked)
                                        parseResult = parsed.copy(buttons = updated)
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = AmberPrimary,
                                        checkmarkColor = AmberInk,
                                        uncheckedColor = InkTertiary
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = btn.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = btn.protocolDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkTertiary,
                                        maxLines = 1
                                    )
                                }
                                FormatBadge(format = btn.format)
                            }
                        }
                    }
                }

                val selectedButtons = parsed.buttons.filter { it.selected }
                Button(
                    onClick = {
                        onImportConfirmed(
                            remoteName.ifBlank { parsed.suggestedName },
                            remoteBrand.ifBlank { parsed.suggestedBrand },
                            remoteType,
                            selectedButtons
                        )
                    },
                    enabled = selectedButtons.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_import_ir_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = AmberInk
                    )
                ) {
                    Text(
                        text = "Import ${selectedButtons.size} Button${if (selectedButtons.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
