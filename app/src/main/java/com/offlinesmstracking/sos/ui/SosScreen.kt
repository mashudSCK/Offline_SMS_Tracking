package com.offlinesmstracking.sos.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.offlinesmstracking.sos.domain.SosStatus
import com.offlinesmstracking.sos.domain.SosUiState
import kotlinx.coroutines.delay

private const val HOLD_DURATION_MILLIS = 2_000L
private const val HOLD_TICK_MILLIS = 50L

@Composable
fun SosScreen(
    uiState: SosUiState,
    onSaveContact: (phoneNumber: String, displayName: String?) -> Unit,
    onPrepareTestMessage: () -> Unit,
    onInitiateSos: () -> Unit,
    onOpenAccessibleConfirm: () -> Unit,
    onDismissAccessibleConfirm: () -> Unit,
    onConfirmAccessibleSos: () -> Unit,
    onCancelSos: () -> Unit,
    onDismissStatus: () -> Unit,
    hasSendSmsPermission: Boolean = true,
    onRequestSmsPermission: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var phoneInput by rememberSaveable(uiState.savedContact?.phoneNumber) {
        mutableStateOf(uiState.savedContact?.phoneNumber.orEmpty())
    }
    var nameInput by rememberSaveable(uiState.savedContact?.displayName) {
        mutableStateOf(uiState.savedContact?.displayName.orEmpty())
    }

    val isCountingOrFinalizing = uiState.status is SosStatus.CountingDown ||
        uiState.status is SosStatus.FinalizingLocation

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Offline SMS SOS",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "Automatically sends a plain-text SOS SMS to your trusted contact (falls back to your messaging app if SMS permission is denied). Works without Wi-Fi or mobile data.",
                style = MaterialTheme.typography.bodyMedium,
            )

            if (!hasSendSmsPermission) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Automatic SMS is blocked (SEND_SMS not granted)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "Without SMS permission, SOS opens your messaging app and requires tapping Send manually. On Android 13+ sideloaded APKs, tap 'Open App Info' -> 3-dot menu (top right) -> 'Allow restricted settings', then enable SMS permission.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onRequestSmsPermission,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                            ) {
                                Text("Grant SMS")
                            }
                            OutlinedButton(
                                onClick = onOpenAppInfo,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                            ) {
                                Text("Open App Info")
                            }
                        }
                    }
                }
            }

            // Section 1: Primary SOS Contact Setup
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Primary SOS Contact",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone number (required)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        isError = uiState.contactError != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Primary SOS contact phone number" },
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Contact label (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Primary SOS contact label" },
                    )
                    uiState.contactError?.let { errorText ->
                        Text(
                            text = errorText,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                    Button(
                        onClick = { onSaveContact(phoneInput, nameInput) },
                        enabled = !isCountingOrFinalizing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Save primary SOS contact" },
                    ) {
                        Text(if (uiState.hasValidContact) "Update SOS Contact" else "Save SOS Contact")
                    }
                    OutlinedButton(
                        onClick = onPrepareTestMessage,
                        enabled = uiState.hasValidContact && !isCountingOrFinalizing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Send clearly labeled test SMS message" },
                    ) {
                        Text("Send Test Message")
                    }
                }
            }

            // Section 2: SOS Trigger or Active Countdown
            if (isCountingOrFinalizing) {
                ActiveCountdownCard(
                    status = uiState.status,
                    onCancelSos = onCancelSos,
                )
            } else {
                SosTriggerSection(
                    enabled = uiState.hasValidContact,
                    onHoldCompleted = onInitiateSos,
                    onOpenAccessibleConfirm = onOpenAccessibleConfirm,
                )
            }

            // Section 3: Status / Fallback Feedback
            when (val status = uiState.status) {
                is SosStatus.SmsSent -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .semantics { liveRegion = LiveRegionMode.Assertive },
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val title = if (status.message.kind == com.offlinesmstracking.sos.domain.MessageKind.TEST) {
                                "Test SMS sent"
                            } else {
                                "SOS sent via SMS"
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = status.message.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            OutlinedButton(
                                onClick = onDismissStatus,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = "Dismiss SMS sent notice" },
                            ) {
                                Text("OK")
                            }
                        }
                    }
                }
                is SosStatus.MessagePrepared -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Message prepared",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Delivery status is unknown. Tap Send in your messaging app to transmit the SMS.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            OutlinedButton(
                                onClick = onDismissStatus,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = "Dismiss message prepared notice" },
                            ) {
                                Text("OK")
                            }
                        }
                    }
                }
                is SosStatus.ComposerUnavailable -> {
                    ComposerFallbackCard(
                        recipient = status.recipient,
                        body = status.body,
                        onDismiss = onDismissStatus,
                    )
                }
                SosStatus.Cancelled -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .semantics { liveRegion = LiveRegionMode.Assertive },
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "SOS cancelled",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "No SMS draft was opened.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            OutlinedButton(
                                onClick = onDismissStatus,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
                SosStatus.Idle,
                SosStatus.ConfirmingAccessible,
                is SosStatus.CountingDown,
                SosStatus.FinalizingLocation,
                -> Unit
            }
        }
    }

    if (uiState.status == SosStatus.ConfirmingAccessible) {
        AlertDialog(
            onDismissRequest = onDismissAccessibleConfirm,
            title = { Text("Start SOS countdown?") },
            text = {
                Text(
                    "This starts a 5-second cancellable countdown and automatically sends an SOS SMS to your primary contact (or opens your messaging app if SMS permission is denied).",
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmAccessibleSos,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Confirm and start SOS countdown" },
                ) {
                    Text("Start SOS")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissAccessibleConfirm,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Cancel SOS confirmation" },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SosTriggerSection(
    enabled: Boolean,
    onHoldCompleted: () -> Unit,
    onOpenAccessibleConfirm: () -> Unit,
) {
    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isHolding, enabled) {
        if (!isHolding || !enabled) {
            holdProgress = 0f
            return@LaunchedEffect
        }
        var elapsed = 0L
        while (elapsed < HOLD_DURATION_MILLIS && isHolding) {
            delay(HOLD_TICK_MILLIS)
            elapsed += HOLD_TICK_MILLIS
            holdProgress = (elapsed.toFloat() / HOLD_DURATION_MILLIS.toFloat()).coerceIn(0f, 1f)
        }
        if (isHolding && enabled) {
            isHolding = false
            holdProgress = 0f
            onHoldCompleted()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = if (enabled) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        waitForUpOrCancellation()
                        isHolding = false
                    }
                }
                .semantics {
                    contentDescription = "Hold for 2 seconds to start SOS countdown"
                    stateDescription = if (enabled) {
                        if (isHolding) "Holding to start SOS" else "Ready"
                    } else {
                        "Disabled until primary SOS contact is saved"
                    }
                },
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isHolding) "Keep holding for SOS..." else "Hold 2 Seconds for SOS",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (isHolding) {
                    LinearProgressIndicator(
                        progress = { holdProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onOpenAccessibleConfirm,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                    contentDescription = "Accessible SOS option: tap and confirm without holding"
                },
        ) {
            Text("Accessible SOS (Tap & Confirm)")
        }
    }
}

@Composable
private fun ActiveCountdownCard(
    status: SosStatus,
    onCancelSos: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val headline = when (status) {
                is SosStatus.CountingDown -> "Preparing SOS in ${status.secondsRemaining}..."
                SosStatus.FinalizingLocation -> "Finalizing location for SOS..."
                else -> "Preparing SOS..."
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
            Button(
                onClick = onCancelSos,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Cancel SOS countdown immediately" },
            ) {
                Text("Cancel SOS")
            }
        }
    }
}
