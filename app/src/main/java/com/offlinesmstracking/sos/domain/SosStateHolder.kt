package com.offlinesmstracking.sos.domain

import com.offlinesmstracking.sos.platform.SmsComposerHandoff
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.platform.SosStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

class SosStateHolder(
    private val scope: CoroutineScope,
    private val storage: SosStorage,
    private val locationResolver: LocationFallbackResolver,
    private val smsDispatcher: SmsDispatcher,
    private val smsComposer: SmsComposerHandoff,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val countdownSeconds: Int = DEFAULT_COUNTDOWN_SECONDS,
    private val locationTimeoutMillis: Long = LocationFallbackResolver.DEFAULT_TIMEOUT_MILLIS,
) {
    private val _uiState = MutableStateFlow(
        SosUiState(savedContact = storage.getContact()),
    )
    val uiState: StateFlow<SosUiState> = _uiState.asStateFlow()

    private var activeAttemptJob: Job? = null
    private var attemptId: Long = 0L

    fun saveContact(rawPhoneNumber: String, rawDisplayName: String? = null) {
        when (val validation = ContactValidator.validate(rawPhoneNumber)) {
            is ContactValidationResult.Invalid -> {
                _uiState.update { it.copy(contactError = validation.reason) }
            }
            is ContactValidationResult.Valid -> {
                val contact = PrimarySosContact(
                    phoneNumber = validation.normalizedNumber,
                    displayName = rawDisplayName?.trim()?.takeIf { it.isNotEmpty() },
                    updatedAtMillis = clockMillis(),
                )
                storage.saveContact(contact)
                _uiState.update {
                    it.copy(
                        savedContact = contact,
                        contactError = null,
                    )
                }
            }
        }
    }

    fun prepareTestMessage() {
        val contact = _uiState.value.savedContact
        if (contact == null) {
            _uiState.update { it.copy(contactError = "Save a valid primary SOS number first.") }
            return
        }
        val body = SosMessageFormatter.formatTest()
        dispatchOrFallback(
            recipient = contact.phoneNumber,
            kind = MessageKind.TEST,
            body = body,
            resolution = null,
        )
    }

    fun openAccessibleConfirm() {
        if (_uiState.value.savedContact == null) {
            _uiState.update { it.copy(contactError = "Save a valid primary SOS number first.") }
            return
        }
        if (activeAttemptJob?.isActive == true) return
        _uiState.update { it.copy(status = SosStatus.ConfirmingAccessible) }
    }

    fun dismissAccessibleConfirm() {
        if (_uiState.value.status == SosStatus.ConfirmingAccessible) {
            _uiState.update { it.copy(status = SosStatus.Idle) }
        }
    }

    fun confirmAccessibleSos() {
        startSos()
    }

    fun startSos() {
        val contact = _uiState.value.savedContact
        if (contact == null) {
            _uiState.update { it.copy(contactError = "Save a valid primary SOS number first.") }
            return
        }
        if (activeAttemptJob?.isActive == true) return

        val currentAttemptId = ++attemptId
        activeAttemptJob = scope.launch {
            val locationDeferred = async {
                locationResolver.resolve(timeoutMillis = locationTimeoutMillis)
            }

            for (remaining in countdownSeconds downTo 1) {
                _uiState.update { it.copy(status = SosStatus.CountingDown(remaining)) }
                delay(1_000L)
            }

            if (currentAttemptId != attemptId) {
                locationDeferred.cancel()
                return@launch
            }

            _uiState.update { it.copy(status = SosStatus.FinalizingLocation) }
            val resolution = locationDeferred.await()

            if (currentAttemptId != attemptId) return@launch

            val body = SosMessageFormatter.formatSos(resolution, zoneId)
            dispatchOrFallback(
                recipient = contact.phoneNumber,
                kind = MessageKind.SOS,
                body = body,
                resolution = resolution,
            )
        }
    }

    fun cancelSos() {
        attemptId++
        activeAttemptJob?.cancel()
        activeAttemptJob = null
        _uiState.update { it.copy(status = SosStatus.Cancelled) }
    }

    fun dismissStatus() {
        if (activeAttemptJob?.isActive == true) return
        _uiState.update { it.copy(status = SosStatus.Idle) }
    }

    private fun dispatchOrFallback(
        recipient: String,
        kind: MessageKind,
        body: String,
        resolution: LocationResolution?,
    ) {
        val prepared = PreparedSosMessage(
            recipient = recipient,
            kind = kind,
            body = body,
            locationResolution = resolution,
            preparedAtMillis = clockMillis(),
        )

        // Primary path: automatic SMS sending via SmsManager (no manual composer tap)
        if (smsDispatcher.hasSendSmsPermission() && smsDispatcher.sendTextSms(recipient, body)) {
            _uiState.update { it.copy(status = SosStatus.SmsSent(message = prepared)) }
            return
        }

        // Fallback 1: default SMS composer when SEND_SMS is denied or unavailable
        if (smsComposer.openComposer(recipient, body)) {
            _uiState.update {
                it.copy(status = SosStatus.MessagePrepared(message = prepared, deliveryStatusUnknown = true))
            }
            return
        }

        // Fallback 2: copyable message card
        _uiState.update {
            it.copy(status = SosStatus.ComposerUnavailable(recipient = recipient, body = body))
        }
    }

    companion object {
        const val DEFAULT_COUNTDOWN_SECONDS: Int = 5
    }
}
