package com.offlinesmstracking.sos.recovery.domain

data class WhitelistedContact(
    val phoneNumber: String,
    val label: String? = null,
)

data class RecoveryConfig(
    val enabled: Boolean = false,
    val whitelist: List<WhitelistedContact> = emptyList(),
    val hasPin: Boolean = false,
    val updatedAtMillis: Long? = null,
) {
    val isReadyToRespond: Boolean
        get() = enabled && hasPin && whitelist.isNotEmpty()
}

data class LocateCommand(
    val pin: String,
)

enum class ReplyLocationState {
    FRESH,
    LAST_KNOWN,
    UNAVAILABLE,
}

data class ParsedLocationReply(
    val state: ReplyLocationState,
    val rawMessage: String,
)

enum class RejectionReason {
    NOT_LOCATE_COMMAND,
    DISABLED_OR_NO_PIN,
    NOT_WHITELISTED,
    INVALID_PIN,
    RATE_LIMITED,
}

sealed interface ValidationOutcome {
    data class Accepted(
        val senderNumber: String,
    ) : ValidationOutcome

    data class Rejected(
        val reason: RejectionReason,
    ) : ValidationOutcome
}

enum class HistoryStage {
    SMS_RECEIVED,
    BG_EXECUTED,
    LOCATION_RESOLVED,
    REPLY_SENT,
    REJECTED,
    DISABLED,
}

data class RecoveryHistoryEntry(
    val timestampMillis: Long,
    val accepted: Boolean,
    val stage: HistoryStage,
    val reason: String,
    val replyDispatched: Boolean,
)

sealed interface RequesterWaitState {
    data object Idle : RequesterWaitState
    data class Waiting(
        val targetNumber: String,
        val secondsRemaining: Int,
        val sentAutomatically: Boolean,
    ) : RequesterWaitState
    data class ReplyReceived(
        val reply: ParsedLocationReply,
        val receivedAtMillis: Long,
    ) : RequesterWaitState
    data class NoReplyYet(
        val targetNumber: String,
    ) : RequesterWaitState
}
