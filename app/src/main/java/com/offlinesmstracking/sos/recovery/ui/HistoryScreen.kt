package com.offlinesmstracking.sos.recovery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.ui.theme.AppColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val historyTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM dd, HH:mm:ss", Locale.US)

@Composable
fun HistoryScreen(
    entries: List<LocationHistoryEntry>,
    onSelectEntry: (LocationHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Location History",
            style = MaterialTheme.typography.headlineMedium,
            color = AppColors.PrimaryText,
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (entries.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "No location history yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.PrimaryText,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Locations sent in response to 'check' SMS commands and locations received from allowed contacts will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.SecondaryText,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    HistoryEntryCard(
                        entry = entry,
                        onClick = { onSelectEntry(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: LocationHistoryEntry,
    onClick: () -> Unit,
) {
    val badgeLabel = when (entry.direction) {
        LocationDirection.RECEIVED -> "Received"
        LocationDirection.SENT -> "Sent"
    }
    val formattedTime = Instant.ofEpochMilli(entry.timestampMillis)
        .atZone(ZoneId.systemDefault())
        .format(historyTimeFormatter)
    val coordsText = String.format(Locale.US, "%.7f, %.7f", entry.latitude, entry.longitude)
        .replace(Regex("0+(?=,)"), "")
        .replace(Regex("0+$"), "")
        .replace(".,", ".0,")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.phoneNumber,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.PrimaryText,
                    )
                    if (!entry.contactName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = entry.contactName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.SecondaryText,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AppColors.GrantedBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AppColors.GrantedGreen,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.GrantedGreen,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = AppColors.CardDivider, thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Location: $coordsText",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.PrimaryText,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Accuracy: ±${entry.accuracyMeters}m",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.PrimaryText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.SecondaryText,
            )
        }
    }
}
