package com.offlinesmstracking.sos.recovery.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinesmstracking.sos.domain.ContactValidationResult
import com.offlinesmstracking.sos.domain.ContactValidator
import com.offlinesmstracking.sos.recovery.domain.HistoryStage
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RequesterSessionController
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryKeystoreStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryReplyBus
import com.offlinesmstracking.sos.recovery.platform.RecoverySmsSender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecoveryUiState(
    val config: RecoveryConfig = RecoveryConfig(),
    val generatedPairingCode: String? = null,
    val errorMessage: String? = null,
    val history: List<RecoveryHistoryEntry> = emptyList(),
    val requesterState: RequesterWaitState = RequesterWaitState.Idle,
)

class RecoveryViewModel(application: Application) : AndroidViewModel(application) {

    private val authStore = RecoveryKeystoreStore(application)
    private val historyStore = RecoveryHistoryStore(application)
    private val smsSender = RecoverySmsSender(application)
    private val requester = RequesterSessionController(
        scope = viewModelScope,
        authStore = authStore,
        smsDispatcher = smsSender,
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
            RecoveryReplyBus.incomingReplies.collect { rawReply ->
                requester.onIncomingReply(rawReply)
            }
        }
    }

    fun generateNewPairingCode() {
        val code = RecoveryProtocol.encodePairingCode(RecoveryKeystoreStore.generateRandomSecret())
        _uiState.update { it.copy(generatedPairingCode = code, errorMessage = null) }
    }

    fun pairDevice(rawPhoneNumber: String, rawLabel: String?, rawPairingCode: String) {
        val validation = ContactValidator.validate(rawPhoneNumber)
        if (validation is ContactValidationResult.Invalid) {
            _uiState.update { it.copy(errorMessage = validation.reason) }
            return
        }
        val normalized = (validation as ContactValidationResult.Valid).normalizedNumber
        val secret = RecoveryProtocol.decodePairingCode(rawPairingCode)
        if (secret == null) {
            _uiState.update {
                it.copy(errorMessage = "Enter a valid 64-character pairing code (generate one on the owner phone first).")
            }
            return
        }

        authStore.savePairing(
            pairedPhoneNumber = normalized,
            pairedDeviceLabel = rawLabel?.trim()?.takeIf { it.isNotEmpty() },
            secret = secret,
            pairedAtMillis = System.currentTimeMillis(),
        )
        refreshState()
    }

    fun revokeAccess() {
        val now = System.currentTimeMillis()
        authStore.revoke(now)
        historyStore.append(
            RecoveryHistoryEntry(
                timestampMillis = now,
                requestId = null,
                accepted = false,
                stage = HistoryStage.REVOKED,
                reason = "OwnerRevoked",
                replyDispatched = false,
            ),
        )
        _uiState.update { it.copy(generatedPairingCode = null, errorMessage = null) }
        refreshState()
    }

    fun sendLocationRequest() {
        val reqId = requester.sendLocationRequest()
        if (reqId == null) {
            _uiState.update {
                it.copy(errorMessage = "Could not send request. Confirm pairing is enabled and SEND_SMS permission is granted.")
            }
        } else {
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

    fun refreshHistory() {
        refreshState()
    }

    private fun refreshState() {
        _uiState.update {
            it.copy(
                config = authStore.getConfig(),
                history = historyStore.getEntries(),
                errorMessage = null,
            )
        }
    }
}
