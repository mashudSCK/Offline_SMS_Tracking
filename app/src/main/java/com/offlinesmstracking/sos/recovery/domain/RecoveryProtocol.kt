package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import java.util.Locale

object RecoveryProtocol {

    const val COMMAND_CHECK = "Check"

    private val rawCoordsRegex = Regex(
        """^\s*(?:(?:GPS\s*TRACKER|Location)\s*:?\s*)?(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val mapsLinkRegex = Regex(
        """https?://(?:www\.)?(?:maps\.google\.com|google\.com/maps)[^\s]*?(?:[?&](?:query|q)=|@)(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""",
        RegexOption.IGNORE_CASE,
    )

    fun isCheckCommand(rawMessage: String): Boolean {
        return rawMessage.trim().equals("check", ignoreCase = true)
    }

    fun formatReply(
        resolution: LocationResolution,
        format: SmsResponseFormat = SmsResponseFormat.RAW_GPS,
    ): String {
        val fix: LocationFix? = when (resolution) {
            is LocationResolution.Fresh -> resolution.fix
            is LocationResolution.LastKnown -> resolution.fix
            LocationResolution.Unavailable -> null
        }
        if (fix == null) {
            return "Location unavailable."
        }
        return when (format) {
            SmsResponseFormat.RAW_GPS -> String.format(Locale.US, "%.7f, %.7f", fix.latitude, fix.longitude)
            SmsResponseFormat.GOOGLE_MAPS_LINK -> String.format(
                Locale.US,
                "https://www.google.com/maps/search/?api=1&query=%.7f,%.7f",
                fix.latitude,
                fix.longitude,
            )
        }
    }

    fun parseCoordinates(rawMessage: String): ParsedCoordinates? {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty()) return null

        val match = rawCoordsRegex.find(trimmed) ?: mapsLinkRegex.find(trimmed) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (!isValidCoordinate(lat, lng)) return null

        return ParsedCoordinates(
            latitude = lat,
            longitude = lng,
            accuracyMeters = 0,
            rawMessage = trimmed,
        )
    }

    fun numbersMatch(a: String, b: String): Boolean {
        val digitsA = a.filter { it.isDigit() }
        val digitsB = b.filter { it.isDigit() }
        if (digitsA.isEmpty() || digitsB.isEmpty()) return false
        if (digitsA == digitsB) return true
        return digitsA.length >= 10 && digitsB.length >= 10 &&
            digitsA.takeLast(10) == digitsB.takeLast(10)
    }

    fun senderKey(phoneNumber: String): String {
        val digits = phoneNumber.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    private fun isValidCoordinate(lat: Double, lng: Double): Boolean {
        return lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0
    }
}
