package com.offlinesmstracking.sos.domain

data class PrimarySosContact(
    val phoneNumber: String,
    val displayName: String? = null,
    val updatedAtMillis: Long,
)

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val fixTimeMillis: Long,
    val accuracyMeters: Float? = null,
)

sealed interface LocationResolution {
    data class Fresh(val fix: LocationFix) : LocationResolution
    data class LastKnown(val fix: LocationFix) : LocationResolution
    data object Unavailable : LocationResolution
}

enum class MessageKind {
    SOS,
    TEST,
}

data class PreparedSosMessage(
    val recipient: String,
    val kind: MessageKind,
    val body: String,
    val locationResolution: LocationResolution?,
    val preparedAtMillis: Long,
)

sealed interface SosStatus {
    data object Idle : SosStatus
    data object ConfirmingAccessible : SosStatus
    data class CountingDown(val secondsRemaining: Int) : SosStatus
    data object FinalizingLocation : SosStatus
    data class SmsSent(
        val message: PreparedSosMessage,
    ) : SosStatus
    data class MessagePrepared(
        val message: PreparedSosMessage,
        val deliveryStatusUnknown: Boolean = true,
    ) : SosStatus
    data class ComposerUnavailable(
        val recipient: String,
        val body: String,
    ) : SosStatus
    data object Cancelled : SosStatus
}

data class SosUiState(
    val savedContact: PrimarySosContact? = null,
    val contactError: String? = null,
    val status: SosStatus = SosStatus.Idle,
) {
    val hasValidContact: Boolean
        get() = savedContact != null
}
