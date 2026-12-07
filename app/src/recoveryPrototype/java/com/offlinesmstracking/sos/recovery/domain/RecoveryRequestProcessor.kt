package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryLog
import com.offlinesmstracking.sos.recovery.platform.RecoverySmsDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RecoveryRequestProcessor(
    private val authStore: RecoveryAuthStore,
    private val validator: RecoveryRequestValidator,
    private val locationResolver: LocationFallbackResolver,
    private val smsDispatcher: RecoverySmsDispatcher,
    private val historyLog: RecoveryHistoryLog,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val maxLocationWaitMillis: Long = DEFAULT_MAX_LOCATION_WAIT_MILLIS,
) {

    suspend fun handleIncomingRequest(senderNumber: String, rawBody: String): Boolean {
        when (val outcome = validator.validateAndReserve(senderNumber, rawBody)) {
            is ValidationOutcome.Rejected -> {
                if (outcome.reason != RejectionReason.NOT_RECOVERY_MESSAGE) {
                    historyLog.append(
                        RecoveryHistoryEntry(
                            timestampMillis = clockMillis(),
                            requestId = outcome.requestId,
                            accepted = false,
                            stage = HistoryStage.REJECTED,
                            reason = outcome.reason.name,
                            replyDispatched = false,
                        ),
                    )
                }
                return false
            }
            is ValidationOutcome.Accepted -> {
                val req = outcome.request
                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
                        requestId = req.requestId,
                        accepted = true,
                        stage = HistoryStage.BG_EXECUTED,
                        reason = "Validated",
                        replyDispatched = false,
                    ),
                )

                val boundedWait = minOf(maxLocationWaitMillis, outcome.remainingExpiryMillis)
                val resolution = if (boundedWait > 0L) {
                    locationResolver.resolve(timeoutMillis = boundedWait)
                } else {
                    LocationResolution.Unavailable
                }

                val (replyState, fix, reasonLabel) = when (resolution) {
                    is LocationResolution.Fresh -> Triple(ReplyLocationState.FRESH, resolution.fix, "FreshFix")
                    is LocationResolution.LastKnown -> Triple(ReplyLocationState.LAST_KNOWN, resolution.fix, "LastKnownFallback")
                    LocationResolution.Unavailable -> Triple(ReplyLocationState.UNAVAILABLE, null, "LocationUnavailable")
                }

                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
                        requestId = req.requestId,
                        accepted = true,
                        stage = HistoryStage.LOCATION_RESOLVED,
                        reason = reasonLabel,
                        replyDispatched = false,
                    ),
                )

                // Recheck expiry and revocation immediately before sending
                if (!validator.isStillAuthorizedAndUnexpired(req)) {
                    historyLog.append(
                        RecoveryHistoryEntry(
                            timestampMillis = clockMillis(),
                            requestId = req.requestId,
                            accepted = false,
                            stage = HistoryStage.REJECTED,
                            reason = "PreSendRecheckFailed",
                            replyDispatched = false,
                        ),
                    )
                    return false
                }

                val config = authStore.getConfig()
                val secret = authStore.getPairingSecret() ?: return false
                val targetNumber = config.pairedPhoneNumber ?: return false

                val replyBody = RecoveryProtocol.createSignedReply(
                    requestId = req.requestId,
                    locationState = replyState,
                    fix = fix,
                    secret = secret,
                )
                val sent = smsDispatcher.sendTextSms(targetNumber, replyBody)
                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
                        requestId = req.requestId,
                        accepted = true,
                        stage = HistoryStage.REPLY_SENT,
                        reason = if (sent) reasonLabel else "SmsSendFailed",
                        replyDispatched = sent,
                    ),
                )
                return sent
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_LOCATION_WAIT_MILLIS: Long = 20_000L
    }
}

class RequesterSessionController(
    private val scope: CoroutineScope,
    private val authStore: RecoveryAuthStore,
    private val smsDispatcher: RecoverySmsDispatcher,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val waitWindowSeconds: Int = DEFAULT_WAIT_WINDOW_SECONDS,
) {
    private val _waitState = MutableStateFlow<RequesterWaitState>(RequesterWaitState.Idle)
    val waitState: StateFlow<RequesterWaitState> = _waitState.asStateFlow()

    private var activeRequestId: String? = null
    private var waitJob: Job? = null

    fun sendLocationRequest(): String? {
        val config = authStore.getConfig()
        val secret = authStore.getPairingSecret()
        val target = config.pairedPhoneNumber
        if (!config.isPairedAndEnabled || secret == null || target.isNullOrBlank()) {
            return null
        }

        val reqId = RecoveryProtocol.generateRequestId()
        val body = RecoveryProtocol.createSignedRequest(
            requestId = reqId,
            createdAtEpochSec = clockMillis() / 1_000L,
            secret = secret,
        )
        if (!smsDispatcher.sendTextSms(target, body)) {
            return null
        }

        activeRequestId = reqId
        waitJob?.cancel()
        _waitState.value = RequesterWaitState.Waiting(reqId, waitWindowSeconds)
        waitJob = scope.launch {
            for (remaining in waitWindowSeconds downTo 1) {
                _waitState.value = RequesterWaitState.Waiting(reqId, remaining)
                delay(1_000L)
            }
            if (activeRequestId == reqId && _waitState.value is RequesterWaitState.Waiting) {
                _waitState.value = RequesterWaitState.NoReplyYet(reqId)
            }
        }
        return reqId
    }

    fun onIncomingReply(rawMessage: String): Boolean {
        val parsed = RecoveryProtocol.parseReply(rawMessage) ?: return false
        val expectedReqId = activeRequestId ?: return false
        if (parsed.requestId != expectedReqId) return false
        val secret = authStore.getPairingSecret() ?: return false
        if (!RecoveryProtocol.verifyReply(parsed, secret)) return false

        waitJob?.cancel()
        _waitState.value = RequesterWaitState.ReplyReceived(
            reply = parsed,
            receivedAtMillis = clockMillis(),
        )
        return true
    }

    companion object {
        const val DEFAULT_WAIT_WINDOW_SECONDS: Int = 90
    }
}
