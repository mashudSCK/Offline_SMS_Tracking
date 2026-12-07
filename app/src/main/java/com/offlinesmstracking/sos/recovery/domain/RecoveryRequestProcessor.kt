package com.offlinesmstracking.sos.recovery.domain

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.SmsComposerHandoff
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId

class RecoveryRequestProcessor(
    private val validator: RecoveryRequestValidator,
    private val locationResolver: LocationFallbackResolver,
    private val smsDispatcher: SmsDispatcher,
    private val historyLog: RecoveryHistoryLog,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val maxLocationWaitMillis: Long = DEFAULT_MAX_LOCATION_WAIT_MILLIS,
) {

    suspend fun handleIncomingRequest(senderNumber: String, rawBody: String): Boolean {
        when (val outcome = validator.validateAndReserve(senderNumber, rawBody)) {
            is ValidationOutcome.Rejected -> {
                if (outcome.reason != RejectionReason.NOT_LOCATE_COMMAND) {
                    historyLog.append(
                        RecoveryHistoryEntry(
                            timestampMillis = clockMillis(),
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
                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
                        accepted = true,
                        stage = HistoryStage.BG_EXECUTED,
                        reason = "WhitelistedAndAuthenticated",
                        replyDispatched = false,
                    ),
                )

                val resolution = locationResolver.resolve(timeoutMillis = maxLocationWaitMillis)
                val reasonLabel = when (resolution) {
                    is LocationResolution.Fresh -> "FreshFix"
                    is LocationResolution.LastKnown -> "LastKnownFallback"
                    LocationResolution.Unavailable -> "LocationUnavailable"
                }

                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
                        accepted = true,
                        stage = HistoryStage.LOCATION_RESOLVED,
                        reason = reasonLabel,
                        replyDispatched = false,
                    ),
                )

                // Pre-send recheck: ensure recovery is still enabled and sender is still whitelisted
                if (!validator.isStillAuthorized(outcome.senderNumber)) {
                    historyLog.append(
                        RecoveryHistoryEntry(
                            timestampMillis = clockMillis(),
                            accepted = false,
                            stage = HistoryStage.REJECTED,
                            reason = "PreSendRecheckFailed",
                            replyDispatched = false,
                        ),
                    )
                    return false
                }

                val replyBody = RecoveryProtocol.formatReply(resolution, zoneId)
                val sent = smsDispatcher.sendTextSms(outcome.senderNumber, replyBody)
                historyLog.append(
                    RecoveryHistoryEntry(
                        timestampMillis = clockMillis(),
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
    private val smsDispatcher: SmsDispatcher,
    private val smsComposer: SmsComposerHandoff,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val waitWindowSeconds: Int = DEFAULT_WAIT_WINDOW_SECONDS,
) {
    private val _waitState = MutableStateFlow<RequesterWaitState>(RequesterWaitState.Idle)
    val waitState: StateFlow<RequesterWaitState> = _waitState.asStateFlow()

    private var activeTargetNumber: String? = null
    private var waitJob: Job? = null

    fun sendLocateRequest(targetNumber: String, pin: String): Boolean {
        val cleanPin = pin.trim()
        if (targetNumber.isBlank() || cleanPin.isEmpty()) return false

        val commandBody = RecoveryProtocol.formatLocateCommand(cleanPin)
        val hasPerm = smsDispatcher.hasSendSmsPermission()
        DebugLogger.d("RequesterController", "sendLocateRequest: hasSendSmsPermission=$hasPerm")
        val sentAuto = hasPerm && smsDispatcher.sendTextSms(targetNumber, commandBody)
        if (!sentAuto) {
            DebugLogger.w("RequesterController", "sendLocateRequest: auto SMS failed/denied, trying composer")
        } else {
            DebugLogger.d("RequesterController", "sendLocateRequest: auto SMS dispatched")
        }
        val dispatched = sentAuto || smsComposer.openComposer(targetNumber, commandBody)
        if (!dispatched) return false

        activeTargetNumber = targetNumber
        waitJob?.cancel()
        _waitState.value = RequesterWaitState.Waiting(targetNumber, waitWindowSeconds, sentAuto)
        waitJob = scope.launch {
            for (remaining in waitWindowSeconds downTo 1) {
                _waitState.value = RequesterWaitState.Waiting(targetNumber, remaining, sentAuto)
                delay(1_000L)
            }
            if (activeTargetNumber == targetNumber && _waitState.value is RequesterWaitState.Waiting) {
                _waitState.value = RequesterWaitState.NoReplyYet(targetNumber)
            }
        }
        return true
    }

    fun onIncomingReply(senderNumber: String, rawMessage: String): Boolean {
        val expectedTarget = activeTargetNumber ?: return false
        if (!RecoveryProtocol.numbersMatch(senderNumber, expectedTarget)) return false
        val parsed = RecoveryProtocol.parseReply(rawMessage) ?: return false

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
