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
        val command = RecoveryProtocol.parseLocateCommand(rawBody)
            ?: return ValidationOutcome.Rejected(RejectionReason.NOT_LOCATE_COMMAND)

        val config = authStore.getConfig()
        val storedPin = authStore.getPin()
        if (!config.isReadyToRespond || storedPin.isNullOrBlank()) {
            return ValidationOutcome.Rejected(RejectionReason.DISABLED_OR_NO_PIN)
        }

        val isWhitelisted = config.whitelist.any { contact ->
            RecoveryProtocol.numbersMatch(senderNumber, contact.phoneNumber)
        }
        if (!isWhitelisted) {
            return ValidationOutcome.Rejected(RejectionReason.NOT_WHITELISTED)
        }

        if (!RecoveryProtocol.constantTimeEquals(command.pin, storedPin)) {
            return ValidationOutcome.Rejected(RejectionReason.INVALID_PIN)
        }

        val senderKey = RecoveryProtocol.senderKey(senderNumber)
        val reservation = replayStore.tryReserveSender(
            senderKey = senderKey,
            nowMillis = clockMillis(),
            rateLimitCooldownMillis = rateLimitCooldownMillis,
        )
        if (reservation == ReplayReservationResult.RATE_LIMITED) {
            return ValidationOutcome.Rejected(RejectionReason.RATE_LIMITED)
        }

        return ValidationOutcome.Accepted(senderNumber = senderNumber)
    }

    fun isStillAuthorized(senderNumber: String): Boolean {
        val config = authStore.getConfig()
        if (!config.isReadyToRespond || authStore.getPin().isNullOrBlank()) return false
        return config.whitelist.any { RecoveryProtocol.numbersMatch(senderNumber, it.phoneNumber) }
    }

    companion object {
        const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS: Long = 120_000L // 2 minutes per whitelisted sender
    }
}
