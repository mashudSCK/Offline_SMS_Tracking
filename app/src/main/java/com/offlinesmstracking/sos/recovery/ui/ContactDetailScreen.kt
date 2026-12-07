package com.offlinesmstracking.sos.recovery.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.ui.theme.AppColors
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.util.Locale

@Composable
fun ContactDetailScreen(
    contact: WhitelistedContact,
    latestLocation: LocationHistoryEntry?,
    statusNotice: String?,
    errorMessage: String?,
    onBack: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenStreetView: (latitude: Double, longitude: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, AppColors.OutlineMuted),
        ) {
            Text(
                text = "Back",
                color = AppColors.PrimaryBrown,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = contact.label ?: contact.phoneNumber,
            style = MaterialTheme.typography.headlineMedium,
            color = AppColors.PrimaryText,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = contact.phoneNumber,
            style = MaterialTheme.typography.bodyLarge,
            color = AppColors.SecondaryText,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onRequestLocation,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.PrimaryBrown,
                contentColor = AppColors.OnPrimary,
            ),
        ) {
            Text(
                text = "Request Location",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (!statusNotice.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusNotice,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.GrantedGreen,
            )
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.DeleteRed,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AppColors.CardSurface),
        ) {
            if (latestLocation != null) {
                OsmContactMapView(
                    latitude = latestLocation.latitude,
                    longitude = latestLocation.longitude,
                    markerTitle = contact.label ?: contact.phoneNumber,
                    modifier = Modifier.fillMaxSize(),
                )

                Button(
                    onClick = { onOpenStreetView(latestLocation.latitude, latestLocation.longitude) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.PrimaryBrown,
                        contentColor = AppColors.OnPrimary,
                    ),
                ) {
                    Text(
                        text = "Open Google Street View",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No location received yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.PrimaryText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tap 'Request Location' above to send a 'Check' SMS. Once a reply arrives, their pin will appear on the map here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.SecondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun OsmContactMapView(
    latitude: Double,
    longitude: Double,
    markerTitle: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.5)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { view ->
            val point = GeoPoint(latitude, longitude)
            view.controller.setCenter(point)
            view.overlays.clear()
            val marker = Marker(view).apply {
                position = point
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = markerTitle
                snippet = String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
            }
            view.overlays.add(marker)
            view.invalidate()
        },
    )
}
