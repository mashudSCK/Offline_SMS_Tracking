package com.offlinesmstracking.sos.recovery.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.DeviceDiagnostics
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import com.offlinesmstracking.sos.ui.theme.AppColors

@Composable
fun PermissionsScreen(
    diagnostics: DeviceDiagnostics,
    responseFormat: SmsResponseFormat,
    isFetchingCurrentLocation: Boolean,
    currentLocationSummary: String?,
    logLines: List<String>,
    onRequestSmsPermissions: () -> Unit,
    onRequestFineLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onGetCurrentLocation: () -> Unit,
    onSelectResponseFormat: (SmsResponseFormat) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val smsReady = diagnostics.receiveSmsGranted && diagnostics.sendSmsGranted

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Permissions Status",
            style = MaterialTheme.typography.headlineMedium,
            color = AppColors.PrimaryText,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "All required permissions must be granted for the app to work properly",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.SecondaryText,
        )

        Spacer(modifier = Modifier.height(16.dp))

        PermissionStatusCard(
            title = "Receive SMS",
            subtitle = if (smsReady) {
                "Required to listen for incoming location requests"
            } else {
                "Tap to grant Receive & Send SMS permissions"
            },
            granted = smsReady,
            onClick = {
                if (!smsReady) onRequestSmsPermissions()
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionStatusCard(
            title = "Access Fine Location",
            subtitle = "Required to get your GPS coordinates",
            granted = diagnostics.fineLocationGranted,
            onClick = {
                if (!diagnostics.fineLocationGranted) onRequestFineLocation()
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionStatusCard(
            title = "Background Location",
            subtitle = "Required to get GPS when the app is closed",
            granted = diagnostics.backgroundLocationGranted,
            onClick = {
                if (!diagnostics.backgroundLocationGranted) onRequestBackgroundLocation()
            },
        )

        if (!smsReady || !diagnostics.backgroundLocationGranted) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onOpenAppInfo) {
                Text(
                    text = "Open App Info (Android 13+ Restricted Settings / Always Allow)",
                    color = AppColors.PrimaryBrown,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onGetCurrentLocation,
            enabled = !isFetchingCurrentLocation,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.PrimaryBrown,
                contentColor = AppColors.OnPrimary,
            ),
        ) {
            if (isFetchingCurrentLocation) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = AppColors.OnPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Getting Location...")
            } else {
                Text(
                    text = "Get Current Location",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (!currentLocationSummary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = currentLocationSummary,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.PrimaryText,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "SMS response format",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.PrimaryText,
        )

        Spacer(modifier = Modifier.height(10.dp))

        ResponseFormatOption(
            title = "Raw GPS data",
            subtitle = "GPS TRACKER with latitude and longitude",
            selected = responseFormat == SmsResponseFormat.RAW_GPS,
            onClick = { onSelectResponseFormat(SmsResponseFormat.RAW_GPS) },
        )

        Spacer(modifier = Modifier.height(10.dp))

        ResponseFormatOption(
            title = "Google Maps link",
            subtitle = "A link that opens the location in Google Maps",
            selected = responseFormat == SmsResponseFormat.GOOGLE_MAPS_LINK,
            onClick = { onSelectResponseFormat(SmsResponseFormat.GOOGLE_MAPS_LINK) },
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Debug Console",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.PrimaryText,
            )
            Row {
                TextButton(
                    onClick = {
                        val fullDump = DebugLogger.dumpAsText(diagnostics.toSummaryBlock())
                        clipboard.setText(AnnotatedString(fullDump))
                    },
                ) {
                    Text("Copy", color = AppColors.PrimaryBrown)
                }
                TextButton(onClick = onClearLogs) {
                    Text("Clear", color = AppColors.PrimaryBrown)
                }
            }
        }

        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 260.dp),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, AppColors.OutlineMuted),
            colors = CardDefaults.cardColors(containerColor = AppColors.Background),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Text(
                    text = "Events",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.SecondaryText,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    SelectionContainer {
                        Text(
                            text = if (logLines.isEmpty()) {
                                "Waiting for SMS or GPS events..."
                            } else {
                                logLines.joinToString("\n")
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = AppColors.PrimaryText,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionStatusCard(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (granted) AppColors.GrantedBg else AppColors.MissingBg
    val accentColor = if (granted) AppColors.GrantedGreen else AppColors.MissingRed
    val icon = if (granted) Icons.Default.Check else Icons.Default.Close

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.SecondaryText,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = icon,
                contentDescription = if (granted) "Granted" else "Not granted",
                tint = accentColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ResponseFormatOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) AppColors.RadioSelectedBg else Color.Transparent

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = AppColors.PrimaryBrown,
                    unselectedColor = AppColors.PrimaryText,
                ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppColors.PrimaryText,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.SecondaryText,
                )
            }
        }
    }
}
