package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object RecoveryProtocol {

    private const val COMMAND_KEYWORD = "LOCATE"
    private const val REPLY_PREFIX = "FINDMYPHONE:"

    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX", Locale.US)

    fun formatLocateCommand(pin: String): String = "$COMMAND_KEYWORD ${pin.trim()}"

    fun parseLocateCommand(rawMessage: String): LocateCommand? {
        val trimmed = rawMessage.trim()
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        if (parts.size != 2) return null
        if (!parts[0].equals(COMMAND_KEYWORD, ignoreCase = true)) return null
        val pin = parts[1].trim()
        if (pin.isEmpty()) return null
        return LocateCommand(pin = pin)
    }

    fun formatReply(
        resolution: LocationResolution,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return when (resolution) {
            is LocationResolution.Fresh -> {
                val coords = formatCoords(resolution.fix)
                val accuracy = formatAccuracy(resolution.fix.accuracyMeters)
                val time = formatTime(resolution.fix.fixTimeMillis, zoneId)
                "$REPLY_PREFIX Location: $coords$accuracy at $time"
            }
            is LocationResolution.LastKnown -> {
                val coords = formatCoords(resolution.fix)
                val accuracy = formatAccuracy(resolution.fix.accuracyMeters)
                val time = formatTime(resolution.fix.fixTimeMillis, zoneId)
                "$REPLY_PREFIX Last known location: $coords$accuracy at $time"
            }
            LocationResolution.Unavailable -> {
                "$REPLY_PREFIX Location unavailable."
            }
        }
    }

    fun parseReply(rawMessage: String): ParsedLocationReply? {
        val trimmed = rawMessage.trim()
        if (!trimmed.startsWith(REPLY_PREFIX, ignoreCase = true)) return null
        val body = trimmed.substring(REPLY_PREFIX.length).trim()
        val state = when {
            body.startsWith("Location unavailable", ignoreCase = true) -> ReplyLocationState.UNAVAILABLE
            body.startsWith("Last known location:", ignoreCase = true) -> ReplyLocationState.LAST_KNOWN
            body.startsWith("Location:", ignoreCase = true) -> ReplyLocationState.FRESH
            else -> return null
        }
        return ParsedLocationReply(state = state, rawMessage = trimmed)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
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
