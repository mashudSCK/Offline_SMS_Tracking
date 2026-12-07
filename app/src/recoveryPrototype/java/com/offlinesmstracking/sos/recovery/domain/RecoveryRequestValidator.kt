package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore

class RecoveryRequestValidator(
    private val authStore: RecoveryAuthStore,
    private val replayStore: ReplayReservationStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val requestExpirySec: Long = DEFAULT_REQUEST_EXPIRY_SEC,
    private val clockSkewSec: Long = DEFAULT_CLOCK_SKEW_SEC,
    private val rateLimitCooldownMillis: Long = DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS,
) {

    fun validateAndReserve(senderNumber: String, rawBody: String): ValidationOutcome {
        val parsed = RecoveryProtocol.parseRequest(rawBody)
            ?: return ValidationOutcome.Rejected(null, RejectionReason.NOT_RECOVERY_MESSAGE)

        val config = authStore.getConfig()
        val secret = authStore.getPairingSecret()
        if (!config.isPairedAndEnabled || secret == null) {
            return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.DISABLED_OR_REVOKED)
        }

        if (!numbersMatch(senderNumber, config.pairedPhoneNumber.orEmpty())) {
            return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.UNPAIRED_SENDER)
        }

        if (!RecoveryProtocol.verifyRequest(parsed, secret)) {
            return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.TAMPERED_AUTH)
        }

        val nowMillis = clockMillis()
        val nowSec = nowMillis / 1_000L
        val ageSec = nowSec - parsed.createdAtEpochSec
        if (ageSec > requestExpirySec || ageSec < -clockSkewSec) {
            return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.EXPIRED)
        }

        val retentionMillis = (requestExpirySec + clockSkewSec) * 1_000L
        when (replayStore.tryReserve(parsed.requestId, nowMillis, retentionMillis, rateLimitCooldownMillis)) {
            ReplayReservationResult.DUPLICATE_REPLAY -> {
                return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.REPLAY_DUPLICATE)
            }
            ReplayReservationResult.RATE_LIMITED -> {
                return ValidationOutcome.Rejected(parsed.requestId, RejectionReason.RATE_LIMITED)
            }
            ReplayReservationResult.RESERVED -> Unit
        }

        val remainingExpiryMillis = ((requestExpirySec - ageSec.coerceAtLeast(0L)) * 1_000L).coerceAtLeast(0L)
        return ValidationOutcome.Accepted(
            request = parsed,
            remainingExpiryMillis = remainingExpiryMillis,
        )
    }

    fun isStillAuthorizedAndUnexpired(request: RecoveryRequest): Boolean {
        val config = authStore.getConfig()
        val secret = authStore.getPairingSecret()
        if (!config.isPairedAndEnabled || secret == null) return false
        val nowSec = clockMillis() / 1_000L
        val ageSec = nowSec - request.createdAtEpochSec
        return ageSec <= requestExpirySec && ageSec >= -clockSkewSec
    }

    companion object {
        const val DEFAULT_REQUEST_EXPIRY_SEC: Long = 300L // 5 minutes
        const val DEFAULT_CLOCK_SKEW_SEC: Long = 120L // ±2 minutes offline skew
        const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS: Long = 300_000L // 1 reply per 5 minutes

        internal fun numbersMatch(a: String, b: String): Boolean {
            val digitsA = a.filter { it.isDigit() }
            val digitsB = b.filter { it.isDigit() }
            if (digitsA.isEmpty() || digitsB.isEmpty()) return false
            if (digitsA == digitsB) return true
            // Handle local 09xx vs international +639xx trailing 10-digit equivalence
            return digitsA.length >= 10 && digitsB.length >= 10 &&
                digitsA.takeLast(10) == digitsB.takeLast(10)
        }
    }
}
