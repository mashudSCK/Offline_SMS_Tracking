package com.offlinesmstracking.sos.recovery.domain

data class WhitelistedContact(
    val phoneNumber: String,
    val label: String? = null,
)

enum class SmsResponseFormat {
    RAW_GPS,
    GOOGLE_MAPS_LINK,
}

data class RecoveryConfig(
    val whitelist: List<WhitelistedContact> = emptyList(),
    val responseFormat: SmsResponseFormat = SmsResponseFormat.RAW_GPS,
    val updatedAtMillis: Long? = null,
)

data class ParsedCoordinates(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Int = 0,
    val rawMessage: String,
)

enum class LocationDirection {
    SENT,
    RECEIVED,
}

data class LocationHistoryEntry(
    val id: String,
    val phoneNumber: String,
    val contactName: String?,
    val direction: LocationDirection,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Int,
    val timestampMillis: Long,
)

enum class RejectionReason {
    NOT_CHECK_COMMAND,
    NOT_WHITELISTED,
    RATE_LIMITED,
}

sealed interface ValidationOutcome {
    data class Accepted(
        val senderNumber: String,
        val contactName: String?,
    ) : ValidationOutcome

    data class Rejected(
        val reason: RejectionReason,
    ) : ValidationOutcome
}
