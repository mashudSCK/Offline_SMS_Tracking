package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFix

data class RecoveryConfig(
    val enabled: Boolean = false,
    val pairedPhoneNumber: String? = null,
    val pairedDeviceLabel: String? = null,
    val pairedAtMillis: Long? = null,
    val revokedAtMillis: Long? = null,
) {
    val isPairedAndEnabled: Boolean
        get() = enabled && !pairedPhoneNumber.isNullOrBlank()
}

data class RecoveryRequest(
    val requestId: String,
    val createdAtEpochSec: Long,
    val authTagHex: String,
)

enum class ReplyLocationState {
    FRESH,
    LAST_KNOWN,
    UNAVAILABLE,
}

data class RecoveryReply(
    val requestId: String,
    val locationState: ReplyLocationState,
    val fix: LocationFix? = null,
    val authTagHex: String,
)

enum class RejectionReason {
    NOT_RECOVERY_MESSAGE,
    DISABLED_OR_REVOKED,
    UNPAIRED_SENDER,
    TAMPERED_AUTH,
    EXPIRED,
    REPLAY_DUPLICATE,
    RATE_LIMITED,
}

sealed interface ValidationOutcome {
    data class Accepted(
        val request: RecoveryRequest,
        val remainingExpiryMillis: Long,
    ) : ValidationOutcome

    data class Rejected(
        val requestId: String?,
        val reason: RejectionReason,
    ) : ValidationOutcome
}

enum class HistoryStage {
    SMS_RECEIVED,
    BG_EXECUTED,
    LOCATION_RESOLVED,
    REPLY_SENT,
    REJECTED,
    REVOKED,
}

data class RecoveryHistoryEntry(
    val timestampMillis: Long,
    val requestId: String?,
    val accepted: Boolean,
    val stage: HistoryStage,
    val reason: String,
    val replyDispatched: Boolean,
)

sealed interface RequesterWaitState {
    data object Idle : RequesterWaitState
    data class Waiting(
        val requestId: String,
        val secondsRemaining: Int,
    ) : RequesterWaitState
    data class ReplyReceived(
        val reply: RecoveryReply,
        val receivedAtMillis: Long,
    ) : RequesterWaitState
    data class NoReplyYet(
        val requestId: String,
    ) : RequesterWaitState
}
