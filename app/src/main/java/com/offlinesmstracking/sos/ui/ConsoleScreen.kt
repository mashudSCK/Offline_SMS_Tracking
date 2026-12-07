package com.offlinesmstracking.sos.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.DeviceDiagnostics

@Composable
fun ConsoleScreen(
    diagnostics: DeviceDiagnostics,
    logLines: List<String>,
    onRefreshDiagnostics: () -> Unit,
    onRequestSmsPermission: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboardManager = LocalClipboardManager.current
    var copyFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Debug Console",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = "Copy these diagnostics and logs to share for debugging without USB/ADB.",
            style = MaterialTheme.typography.bodySmall,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (diagnostics.sendSmsGranted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
            ),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (diagnostics.sendSmsGranted) {
                        "SMS Permission: Ready for automatic sending"
                    } else {
                        "SMS Permission: Blocked / Not Granted"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                SelectionContainer {
                    Text(
                        text = diagnostics.toSummaryBlock(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                if (!diagnostics.sendSmsGranted || diagnostics.sendSmsAppOpMode != "ALLOWED") {
                    Text(
                        text = "Android 13+ sideloaded APKs restrict SEND_SMS by default. Tap 'App Info' -> 3-dot menu (top right) -> 'Allow restricted settings' -> Permissions -> SMS -> Allow.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRefreshDiagnostics,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text("Refresh")
                    }
                    if (!diagnostics.sendSmsGranted) {
                        Button(
                            onClick = onRequestSmsPermission,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp),
                        ) {
                            Text("Grant SMS")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenAppInfo,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text("App Info")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    val text = DebugLogger.dumpAsText(header = diagnostics.toSummaryBlock())
                    clipboardManager.setText(AnnotatedString(text))
                    copyFeedback = "Copied diagnostics + ${logLines.size} log line(s)."
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text("Copy Full Log")
            }
            OutlinedButton(
                onClick = {
                    onClearLogs()
                    copyFeedback = "Console cleared."
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Clear")
            }
        }

        copyFeedback?.let { feedback ->
            Text(
                text = feedback,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
        ) {
            SelectionContainer {
                Text(
                    text = if (logLines.isEmpty()) {
                        "(no log entries yet — trigger SOS, Test Message, or Find My Phone)"
                    } else {
                        logLines.joinToString("\n")
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .padding(12.dp)
                        .horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}
