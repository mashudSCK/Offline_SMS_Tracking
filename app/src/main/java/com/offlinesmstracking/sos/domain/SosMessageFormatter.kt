package com.offlinesmstracking.sos.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object SosMessageFormatter {

    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX", Locale.US)

    fun formatSos(
        resolution: LocationResolution,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return when (resolution) {
            is LocationResolution.Fresh -> {
                val coords = formatCoords(resolution.fix)
                val accuracy = formatAccuracy(resolution.fix.accuracyMeters)
                val time = formatTime(resolution.fix.fixTimeMillis, zoneId)
                "SOS: I need help. Location: $coords$accuracy at $time"
            }
            is LocationResolution.LastKnown -> {
                val coords = formatCoords(resolution.fix)
                val accuracy = formatAccuracy(resolution.fix.accuracyMeters)
                val time = formatTime(resolution.fix.fixTimeMillis, zoneId)
                "SOS: I need help. Last known location: $coords$accuracy at $time"
            }
            LocationResolution.Unavailable -> {
                "SOS: I need help. Location unavailable."
            }
        }
    }

    fun formatTest(): String {
        return "TEST: This is a test message from Offline SMS Tracking. No emergency."
    }

    private fun formatCoords(fix: LocationFix): String {
        return String.format(Locale.US, "%.5f, %.5f", fix.latitude, fix.longitude)
    }

    private fun formatAccuracy(accuracyMeters: Float?): String {
        val positive = accuracyMeters?.takeIf { it > 0f && it.isFinite() } ?: return ""
        return " (±${positive.roundToInt()}m)"
    }

    private fun formatTime(epochMillis: Long, zoneId: ZoneId): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(timestampFormatter)
    }
}
