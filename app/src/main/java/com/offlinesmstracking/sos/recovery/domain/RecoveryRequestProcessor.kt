package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.recovery.platform.LocationHistoryLog
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import java.util.UUID
import kotlin.math.roundToInt

class RecoveryRequestProcessor(
    private val authStore: RecoveryAuthStore,
    private val validator: RecoveryRequestValidator,
    private val locationResolver: LocationFallbackResolver,
    private val smsDispatcher: SmsDispatcher,
    private val historyLog: LocationHistoryLog,
    private val onHistoryUpdated: () -> Unit = {},
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val maxLocationWaitMillis: Long = DEFAULT_MAX_LOCATION_WAIT_MILLIS,
) {

    suspend fun handleIncomingRequest(
        senderNumber: String,
        rawBody: String,
        subscriptionId: Int? = null,
    ): Boolean {
        when (val outcome = validator.validateAndReserve(senderNumber, rawBody)) {
            is ValidationOutcome.Rejected -> {
                val detail = when (outcome.reason) {
                    RejectionReason.NOT_CHECK_COMMAND -> "Ignored SMS from $senderNumber: command was not check"
                    RejectionReason.NOT_WHITELISTED -> "Ignored check from $senderNumber: sender not in whitelist"
                    RejectionReason.RATE_LIMITED -> "Ignored check from $senderNumber: rate limited"
                }
                DebugLogger.event(detail)
                return false
            }
            is ValidationOutcome.Accepted -> {
                DebugLogger.event("Accepted check from ${outcome.contactName ?: outcome.senderNumber}; resolving GPS...")
                val resolution = locationResolver.resolve(timeoutMillis = maxLocationWaitMillis)

                if (!validator.isStillAuthorized(outcome.senderNumber)) {
                    DebugLogger.event("Cancelled reply to ${outcome.senderNumber}: removed from whitelist")
                    return false
                }

                val format = authStore.getConfig().responseFormat
                val replyBody = RecoveryProtocol.formatReply(resolution, format)
                val sent = smsDispatcher.sendTextSms(outcome.senderNumber, replyBody, subscriptionId)

                val resolvedFix: LocationFix? = when (resolution) {
                    is LocationResolution.Fresh -> resolution.fix
                    is LocationResolution.LastKnown -> resolution.fix
                    LocationResolution.Unavailable -> null
                }

                if (sent && resolvedFix != null) {
                    val accuracy = resolvedFix.accuracyMeters
                        ?.takeIf { it.isFinite() && it >= 0f }
                        ?.roundToInt()
                        ?: 0
                    historyLog.append(
                        LocationHistoryEntry(
                            id = UUID.randomUUID().toString(),
                            phoneNumber = outcome.senderNumber,
                            contactName = outcome.contactName,
                            direction = LocationDirection.SENT,
                            latitude = resolvedFix.latitude,
                            longitude = resolvedFix.longitude,
                            accuracyMeters = accuracy,
                            timestampMillis = clockMillis(),
                        ),
                    )
                    onHistoryUpdated()
                    DebugLogger.event("Sent location to ${outcome.contactName ?: outcome.senderNumber}: $replyBody")
                } else if (sent) {
                    DebugLogger.event("Sent fallback reply to ${outcome.senderNumber}: $replyBody")
                } else {
                    DebugLogger.event("Failed to send location reply to ${outcome.senderNumber}")
                }
                return sent
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_LOCATION_WAIT_MILLIS: Long = 8_000L
    }
}
