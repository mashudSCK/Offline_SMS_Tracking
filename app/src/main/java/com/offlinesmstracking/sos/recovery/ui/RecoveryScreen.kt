package com.offlinesmstracking.sos.recovery.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val historyTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

@Composable
fun RecoveryScreen(
    uiState: RecoveryUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onAddWhitelist: (phone: String, label: String?) -> Unit,
    onRemoveWhitelist: (phone: String) -> Unit,
    onDisableAndClearAll: () -> Unit,
    onLocateLostPhone: (targetNumber: String, pin: String) -> Unit,
    onRefreshHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ownerPinInput by rememberSaveable { mutableStateOf("") }
    var whitelistPhoneInput by rememberSaveable { mutableStateOf("") }
    var whitelistLabelInput by rememberSaveable { mutableStateOf("") }

    var lostPhoneInput by rememberSaveable { mutableStateOf("") }
    var lostPinInput by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Find My Phone (Offline SMS)",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "When enabled, any whitelisted phone can text \"LOCATE <PIN>\" (from this app or any standard SMS app) and this phone will automatically reply with its location over cellular SMS.",
            style = MaterialTheme.typography.bodyMedium,
        )

        uiState.errorMessage?.let { err ->
            Text(
                text = err,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        uiState.statusNotice?.let { notice ->
            Text(
                text = notice,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        // Section 1: Owner Setup (Protect THIS Phone)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (uiState.config.isReadyToRespond) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (uiState.config.enabled) "Find My Phone: Enabled" else "Find My Phone: Disabled",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Switch(
                        checked = uiState.config.enabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
                val readiness = when {
                    !uiState.config.enabled -> "Off. Incoming LOCATE texts are ignored."
                    !uiState.config.hasPin -> "Set a secret PIN below to activate replies."
                    uiState.config.whitelist.isEmpty() -> "Add at least one trusted number to the whitelist below."
                    else -> "Active. ${uiState.config.whitelist.size} whitelisted number(s) can request this phone's location."
                }
                Text(text = readiness, style = MaterialTheme.typography.bodySmall)
            }
        }

        // Secret PIN Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (uiState.config.hasPin) "Secret PIN (Saved in Keystore)" else "Set Secret PIN (Required)",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    value = ownerPinInput,
                    onValueChange = { ownerPinInput = it },
                    label = { Text("Secret PIN / passphrase (min 4 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onSavePin(ownerPinInput)
                        ownerPinInput = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(if (uiState.config.hasPin) "Update Secret PIN" else "Save Secret PIN")
                }
            }
        }

        // Trusted Whitelist Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Whitelisted Trusted Numbers",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedTextField(
                    value = whitelistPhoneInput,
                    onValueChange = { whitelistPhoneInput = it },
                    label = { Text("Trusted phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = whitelistLabelInput,
                    onValueChange = { whitelistLabelInput = it },
                    label = { Text("Label (optional, e.g., Mom, Backup Phone)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onAddWhitelist(whitelistPhoneInput, whitelistLabelInput)
                        whitelistPhoneInput = ""
                        whitelistLabelInput = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Add to Whitelist")
                }

                if (uiState.config.whitelist.isEmpty()) {
                    Text(
                        text = "No whitelisted numbers yet.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    uiState.config.whitelist.forEach { contact ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val title = contact.label?.let { "$it (${contact.phoneNumber})" } ?: contact.phoneNumber
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onRemoveWhitelist(contact.phoneNumber) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onDisableAndClearAll,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Disable & Clear Whitelist + PIN")
                    }
                }
            }
        }

        // Section 2: Locate a Lost Phone (Requester Mode)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Locate a Lost Phone",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Use this from a whitelisted phone to send \"LOCATE <PIN>\" automatically (or text \"LOCATE <PIN>\" from any normal SMS app).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = lostPhoneInput,
                    onValueChange = { lostPhoneInput = it },
                    label = { Text("Lost phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = lostPinInput,
                    onValueChange = { lostPinInput = it },
                    label = { Text("Lost phone's secret PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onLocateLostPhone(lostPhoneInput, lostPinInput) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Locate Lost Phone via SMS")
                }

                when (val reqState = uiState.requesterState) {
                    RequesterWaitState.Idle -> Unit
                    is RequesterWaitState.Waiting -> {
                        val method = if (reqState.sentAutomatically) "SMS sent automatically" else "SMS composer opened"
                        Text(
                            text = "$method. Waiting for location reply... ${reqState.secondsRemaining}s remaining",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    is RequesterWaitState.NoReplyYet -> {
                        Text(
                            text = "No reply yet. The lost phone may be out of coverage, powered off, or this number/PIN is not whitelisted.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                    is RequesterWaitState.ReplyReceived -> {
                        Text(
                            text = reqState.reply.rawMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                }
            }
        }

        // Section 3: Redacted Local History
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
                        text = "No Find My Phone requests recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    uiState.history.take(15).forEach { entry ->
                        val ts = formatEpoch(entry.timestampMillis)
                        Text(
                            text = "$ts | ${entry.stage.name} | ${entry.reason} | reply=${entry.replyDispatched}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

private fun formatEpoch(millis: Long): String {
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(historyTimeFormatter)
}
