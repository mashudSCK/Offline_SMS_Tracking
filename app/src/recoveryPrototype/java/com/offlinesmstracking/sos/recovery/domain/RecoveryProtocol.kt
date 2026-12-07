package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFix
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.roundToInt

object RecoveryProtocol {

    private const val PREFIX = "FMP1"
    private const val TYPE_REQ = "REQ"
    private const val TYPE_RES = "RES"
    private const val HMAC_ALGO = "HmacSHA256"
    private const val TAG_HEX_LEN = 16 // 64-bit truncated HMAC fits comfortably inside 1 SMS segment

    fun generateRequestId(): String {
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun encodePairingCode(secret: ByteArray): String {
        return secret.joinToString("") { "%02X".format(Locale.US, it) }
            .chunked(4)
            .joinToString("-")
    }

    fun decodePairingCode(code: String): ByteArray? {
        val hex = code.replace("-", "").replace(" ", "").trim()
        if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return null
        }
        return ByteArray(32) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun createSignedRequest(
        requestId: String,
        createdAtEpochSec: Long,
        secret: ByteArray,
    ): String {
        val canonical = "$TYPE_REQ|$requestId|$createdAtEpochSec"
        val tag = computeTagHex(canonical, secret)
        return "$PREFIX|$canonical|$tag"
    }

    fun parseRequest(rawMessage: String): RecoveryRequest? {
        val parts = rawMessage.trim().split("|")
        if (parts.size != 5 || parts[0] != PREFIX || parts[1] != TYPE_REQ) return null
        val reqId = parts[2].takeIf { it.isNotBlank() && it.length <= 24 } ?: return null
        val epochSec = parts[3].toLongOrNull() ?: return null
        val tag = parts[4].takeIf { it.length == TAG_HEX_LEN } ?: return null
        return RecoveryRequest(
            requestId = reqId,
            createdAtEpochSec = epochSec,
            authTagHex = tag.lowercase(Locale.US),
        )
    }

    fun verifyRequest(request: RecoveryRequest, secret: ByteArray): Boolean {
        val canonical = "$TYPE_REQ|${request.requestId}|${request.createdAtEpochSec}"
        val expected = computeTagHex(canonical, secret)
        return constantTimeEquals(expected, request.authTagHex.lowercase(Locale.US))
    }

    fun createSignedReply(
        requestId: String,
        locationState: ReplyLocationState,
        fix: LocationFix?,
        secret: ByteArray,
    ): String {
        val statusCode = when (locationState) {
            ReplyLocationState.FRESH -> "FRESH"
            ReplyLocationState.LAST_KNOWN -> "LAST"
            ReplyLocationState.UNAVAILABLE -> "UNAVAIL"
        }
        val payload = if (locationState != ReplyLocationState.UNAVAILABLE && fix != null) {
            val acc = fix.accuracyMeters?.takeIf { it > 0f && it.isFinite() }?.roundToInt()?.toString() ?: ""
            val fixSec = fix.fixTimeMillis / 1_000L
            String.format(Locale.US, "%.5f,%.5f,%s,%d", fix.latitude, fix.longitude, acc, fixSec)
        } else {
            ""
        }
        val canonical = "$TYPE_RES|$requestId|$statusCode|$payload"
        val tag = computeTagHex(canonical, secret)
        return "$PREFIX|$canonical|$tag"
    }

    fun parseReply(rawMessage: String): RecoveryReply? {
        val parts = rawMessage.trim().split("|")
        if (parts.size != 6 || parts[0] != PREFIX || parts[1] != TYPE_RES) return null
        val reqId = parts[2].takeIf { it.isNotBlank() && it.length <= 24 } ?: return null
        val state = when (parts[3]) {
            "FRESH" -> ReplyLocationState.FRESH
            "LAST" -> ReplyLocationState.LAST_KNOWN
            "UNAVAIL" -> ReplyLocationState.UNAVAILABLE
            else -> return null
        }
        val payload = parts[4]
        val tag = parts[5].takeIf { it.length == TAG_HEX_LEN } ?: return null
        val fix = if (state == ReplyLocationState.UNAVAILABLE) {
            null
        } else {
            val fields = payload.split(",")
            if (fields.size != 4) return null
            val lat = fields[0].toDoubleOrNull() ?: return null
            val lon = fields[1].toDoubleOrNull() ?: return null
            val acc = fields[2].toFloatOrNull()?.takeIf { it > 0f }
            val fixSec = fields[3].toLongOrNull() ?: return null
            LocationFix(
                latitude = lat,
                longitude = lon,
                fixTimeMillis = fixSec * 1_000L,
                accuracyMeters = acc,
            )
        }
        return RecoveryReply(
            requestId = reqId,
            locationState = state,
            fix = fix,
            authTagHex = tag.lowercase(Locale.US),
        )
    }

    fun verifyReply(reply: RecoveryReply, secret: ByteArray): Boolean {
        val statusCode = when (reply.locationState) {
            ReplyLocationState.FRESH -> "FRESH"
            ReplyLocationState.LAST_KNOWN -> "LAST"
            ReplyLocationState.UNAVAILABLE -> "UNAVAIL"
        }
        val payload = if (reply.locationState != ReplyLocationState.UNAVAILABLE && reply.fix != null) {
            val acc = reply.fix.accuracyMeters?.takeIf { it > 0f && it.isFinite() }?.roundToInt()?.toString() ?: ""
            val fixSec = reply.fix.fixTimeMillis / 1_000L
            String.format(Locale.US, "%.5f,%.5f,%s,%d", reply.fix.latitude, reply.fix.longitude, acc, fixSec)
        } else {
            ""
        }
        val canonical = "$TYPE_RES|${reply.requestId}|$statusCode|$payload"
        val expected = computeTagHex(canonical, secret)
        return constantTimeEquals(expected, reply.authTagHex.lowercase(Locale.US))
    }

    private fun computeTagHex(canonical: String, secret: ByteArray): String {
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(SecretKeySpec(secret, HMAC_ALGO))
        val digest = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
        return digest.take(TAG_HEX_LEN / 2).joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }
}
