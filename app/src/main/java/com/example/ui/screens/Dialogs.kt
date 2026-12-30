package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberInk
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PowerCrimson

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
