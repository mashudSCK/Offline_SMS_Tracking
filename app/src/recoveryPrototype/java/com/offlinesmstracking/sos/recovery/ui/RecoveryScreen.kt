package com.offlinesmstracking.sos.recovery.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.offlinesmstracking.sos.recovery.domain.ReplyLocationState
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val displayTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

@Composable
fun RecoveryScreen(
    uiState: RecoveryUiState,
    onGenerateCode: () -> Unit,
    onPairDevice: (phone: String, label: String?, code: String) -> Unit,
    onRevokeAccess: () -> Unit,
    onSendRequest: () -> Unit,
    onRefreshHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var phoneInput by rememberSaveable(uiState.config.pairedPhoneNumber) {
        mutableStateOf(uiState.config.pairedPhoneNumber.orEmpty())
    }
    var labelInput by rememberSaveable(uiState.config.pairedDeviceLabel) {
        mutableStateOf(uiState.config.pairedDeviceLabel.orEmpty())
    }
    var codeInput by rememberSaveable(uiState.generatedPairingCode) {
        mutableStateOf(uiState.generatedPairingCode.orEmpty())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Find My Phone (Prototype)",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Find My Phone recovery is off by default. If you turn it on and pair one trusted recovery phone, that paired phone can request a single SMS reply with your location even while this phone is locked. You can revoke recovery access at any time without internet.",
            style = MaterialTheme.typography.bodyMedium,
        )

        // Status & Revocation Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (uiState.config.isPairedAndEnabled) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (uiState.config.isPairedAndEnabled) "Recovery: Enabled" else "Recovery: Disabled",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (uiState.config.isPairedAndEnabled) {
                    val label = uiState.config.pairedDeviceLabel ?: "Paired Recovery Phone"
                    Text(
                        text = "Paired device: $label",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onRevokeAccess,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Revoke Recovery Access")
                    }
                } else {
                    Text(
                        text = "No recovery device is paired. Recovery authorization is separate from your SOS contact.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // Pairing Setup Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Pair One Recovery Device",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Paired device phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text("Device label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Shared pairing code (Keystore-protected)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = onGenerateCode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Generate One-Time Pairing Code")
                }
                uiState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
                Button(
                    onClick = { onPairDevice(phoneInput, labelInput, codeInput) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(if (uiState.config.isPairedAndEnabled) "Replace Paired Device" else "Enable & Save Pairing")
                }
            }
        }

        // Requester Card (for Phone B / swapped role)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Requester Mode (Locate Paired Phone)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Button(
                    onClick = onSendRequest,
                    enabled = uiState.config.isPairedAndEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Request Location via SMS")
                }
                when (val reqState = uiState.requesterState) {
                    RequesterWaitState.Idle -> Unit
                    is RequesterWaitState.Waiting -> {
                        Text(
                            text = "Waiting for reply (${reqState.requestId})... ${reqState.secondsRemaining}s remaining",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    is RequesterWaitState.NoReplyYet -> {
                        Text(
                            text = "No reply yet. The paired phone may be out of coverage, powered off, or unable to reply.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                    is RequesterWaitState.ReplyReceived -> {
                        val reply = reqState.reply
                        val summary = when (reply.locationState) {
                            ReplyLocationState.FRESH -> {
                                val f = reply.fix!!
                                val ts = formatEpoch(f.fixTimeMillis)
                                val acc = f.accuracyMeters?.let { " (±${it.toInt()}m)" }.orEmpty()
                                "Fresh location: ${"%.5f".format(Locale.US, f.latitude)}, ${"%.5f".format(Locale.US, f.longitude)}$acc at $ts"
                            }
                            ReplyLocationState.LAST_KNOWN -> {
                                val f = reply.fix!!
                                val ts = formatEpoch(f.fixTimeMillis)
                                val acc = f.accuracyMeters?.let { " (±${it.toInt()}m)" }.orEmpty()
                                "Last known location: ${"%.5f".format(Locale.US, f.latitude)}, ${"%.5f".format(Locale.US, f.longitude)}$acc at $ts"
                            }
                            ReplyLocationState.UNAVAILABLE -> "Location unavailable."
                        }
                        Text(
                            text = "Verified reply (${reply.requestId}): $summary",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                }
            }
        }

        // Redacted Local Request History Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Local Request History (Redacted)",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(
                    onClick = onRefreshHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Refresh History")
                }
                if (uiState.history.isEmpty()) {
                    Text(
                        text = "No recovery requests recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    uiState.history.take(15).forEach { entry ->
                        val ts = formatEpoch(entry.timestampMillis)
                        val reqLabel = entry.requestId ?: "none"
                        Text(
                            text = "$ts | id=$reqLabel | ${entry.stage.name} | ${entry.reason} | reply=${entry.replyDispatched}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

private fun formatEpoch(millis: Long): String {
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(displayTimeFormatter)
}
