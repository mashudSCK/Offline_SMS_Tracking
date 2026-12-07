package com.offlinesmstracking.sos.recovery.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinesmstracking.sos.domain.ContactValidationResult
import com.offlinesmstracking.sos.domain.ContactValidator
import com.offlinesmstracking.sos.platform.AndroidSmsComposer
import com.offlinesmstracking.sos.platform.AndroidSmsSender
import com.offlinesmstracking.sos.recovery.domain.HistoryStage
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RequesterSessionController
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryKeystoreStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryReplyBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecoveryUiState(
    val config: RecoveryConfig = RecoveryConfig(),
    val errorMessage: String? = null,
    val statusNotice: String? = null,
    val history: List<RecoveryHistoryEntry> = emptyList(),
    val requesterState: RequesterWaitState = RequesterWaitState.Idle,
)

class RecoveryViewModel(application: Application) : AndroidViewModel(application) {

    private val authStore = RecoveryKeystoreStore(application)
    private val historyStore = RecoveryHistoryStore(application)
    private val smsSender = AndroidSmsSender(application)
    private val smsComposer = AndroidSmsComposer(application)
    private val requester = RequesterSessionController(
        scope = viewModelScope,
        smsDispatcher = smsSender,
        smsComposer = smsComposer,
    )

    private val _uiState = MutableStateFlow(
        RecoveryUiState(
            config = authStore.getConfig(),
            history = historyStore.getEntries(),
        ),
    )
    val uiState: StateFlow<RecoveryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            requester.waitState.collect { wait ->
                _uiState.update { it.copy(requesterState = wait) }
            }
        }
        viewModelScope.launch {
            RecoveryReplyBus.incomingReplies.collect { incoming ->
                requester.onIncomingReply(incoming.senderNumber, incoming.rawBody)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        authStore.setEnabled(enabled, now)
        if (!enabled) {
            historyStore.append(
                RecoveryHistoryEntry(
                    timestampMillis = now,
                    accepted = false,
                    stage = HistoryStage.DISABLED,
                    reason = "OwnerDisabled",
                    replyDispatched = false,
                ),
            )
        }
        refreshState(notice = if (enabled) "Find My Phone enabled." else "Find My Phone disabled.")
    }

    fun savePin(rawPin: String) {
        val clean = rawPin.trim()
        if (clean.length < 4) {
            _uiState.update { it.copy(errorMessage = "Secret PIN must be at least 4 characters.") }
            return
        }
        if (clean.any { it.isWhitespace() }) {
            _uiState.update { it.copy(errorMessage = "Secret PIN cannot contain spaces.") }
            return
        }
        authStore.savePin(clean, System.currentTimeMillis())
        refreshState(notice = "Secret PIN saved securely in Android Keystore.")
    }

    fun addWhitelistContact(rawPhone: String, rawLabel: String?) {
        when (val validation = ContactValidator.validate(rawPhone)) {
            is ContactValidationResult.Invalid -> {
                _uiState.update { it.copy(errorMessage = validation.reason) }
            }
            is ContactValidationResult.Valid -> {
                authStore.addWhitelistContact(
                    contact = WhitelistedContact(
                        phoneNumber = validation.normalizedNumber,
                        label = rawLabel?.trim()?.takeIf { it.isNotEmpty() },
                    ),
                    nowMillis = System.currentTimeMillis(),
                )
                refreshState(notice = "Trusted number added to whitelist.")
            }
        }
    }

    fun removeWhitelistContact(phoneNumber: String) {
        authStore.removeWhitelistContact(phoneNumber, System.currentTimeMillis())
        refreshState(notice = "Number removed from whitelist.")
    }

    fun disableAndClearAll() {
        val now = System.currentTimeMillis()
        authStore.disableAndClearAll(now)
        historyStore.append(
            RecoveryHistoryEntry(
                timestampMillis = now,
                accepted = false,
                stage = HistoryStage.DISABLED,
                reason = "OwnerClearedWhitelistAndPin",
                replyDispatched = false,
            ),
        )
        refreshState(notice = "Find My Phone disabled and whitelist/PIN cleared.")
    }

    fun locateLostPhone(rawTargetNumber: String, rawPin: String) {
        val validation = ContactValidator.validate(rawTargetNumber)
        if (validation is ContactValidationResult.Invalid) {
            _uiState.update { it.copy(errorMessage = validation.reason) }
            return
        }
        val target = (validation as ContactValidationResult.Valid).normalizedNumber
        val cleanPin = rawPin.trim()
        if (cleanPin.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Enter the lost phone's secret PIN.") }
            return
        }

        val started = requester.sendLocateRequest(target, cleanPin)
        if (!started) {
            _uiState.update {
                it.copy(errorMessage = "Could not send LOCATE SMS. Grant SMS permission or check your messaging app.")
            }
        } else {
            _uiState.update { it.copy(errorMessage = null, statusNotice = null) }
        }
    }

    fun refreshHistory() {
        refreshState(notice = null)
    }

    private fun refreshState(notice: String?) {
        _uiState.update {
            it.copy(
                config = authStore.getConfig(),
                history = historyStore.getEntries(),
                errorMessage = null,
                statusNotice = notice,
            )
        }
    }
}
