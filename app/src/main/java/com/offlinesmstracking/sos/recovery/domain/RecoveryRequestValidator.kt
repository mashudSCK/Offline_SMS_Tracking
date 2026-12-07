package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore

class RecoveryRequestValidator(
    private val authStore: RecoveryAuthStore,
    private val replayStore: ReplayReservationStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val rateLimitCooldownMillis: Long = DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS,
) {

    fun validateAndReserve(senderNumber: String, rawBody: String): ValidationOutcome {
        if (!RecoveryProtocol.isCheckCommand(rawBody)) {
            return ValidationOutcome.Rejected(RejectionReason.NOT_CHECK_COMMAND)
        }

        val matchedContact = authStore.findContactByNumber(senderNumber)
            ?: return ValidationOutcome.Rejected(RejectionReason.NOT_WHITELISTED)

        val senderKey = RecoveryProtocol.senderKey(senderNumber)
        val reservation = replayStore.tryReserveSender(
            senderKey = senderKey,
            nowMillis = clockMillis(),
            rateLimitCooldownMillis = rateLimitCooldownMillis,
        )
        if (reservation == ReplayReservationResult.RATE_LIMITED) {
            return ValidationOutcome.Rejected(RejectionReason.RATE_LIMITED)
        }

        return ValidationOutcome.Accepted(
            senderNumber = senderNumber,
            contactName = matchedContact.label,
        )
    }

    fun isStillAuthorized(senderNumber: String): Boolean {
        return authStore.findContactByNumber(senderNumber) != null
    }

    companion object {
        const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS: Long = 15_000L // 15 seconds anti-loop cooldown
    }
}
