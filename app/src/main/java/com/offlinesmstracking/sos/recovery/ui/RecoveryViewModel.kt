package com.offlinesmstracking.sos.recovery.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinesmstracking.sos.domain.ContactValidationResult
import com.offlinesmstracking.sos.domain.ContactValidator
import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.platform.AndroidLocationFetcher
import com.offlinesmstracking.sos.platform.AndroidSmsComposer
import com.offlinesmstracking.sos.platform.AndroidSmsSender
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.SosPreferences
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.LocationHistoryBus
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryKeystoreStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

data class RecoveryUiState(
    val config: RecoveryConfig = RecoveryConfig(),
    val history: List<LocationHistoryEntry> = emptyList(),
    val selectedContact: WhitelistedContact? = null,
    val selectedContactLocation: LocationHistoryEntry? = null,
    val isFetchingCurrentLocation: Boolean = false,
    val currentLocationSummary: String? = null,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
)

class RecoveryViewModel(application: Application) : AndroidViewModel(application) {

    private val authStore = RecoveryKeystoreStore(application)
    private val historyStore = RecoveryHistoryStore(application)
    private val sosStorage = SosPreferences(application)
    private val locationFetcher = AndroidLocationFetcher(application)
    private val locationResolver = LocationFallbackResolver(sosStorage, locationFetcher)
    private val smsSender = AndroidSmsSender(application)
    private val smsComposer = AndroidSmsComposer(application)

    private val _uiState = MutableStateFlow(
        RecoveryUiState(
            config = authStore.getConfig(),
            history = historyStore.getEntries(),
        ),
    )
    val uiState: StateFlow<RecoveryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            LocationHistoryBus.updates.collect {
                refreshAll(notice = null)
            }
        }
    }

    fun addWhitelistContact(rawPhone: String, rawLabel: String?): Boolean {
        return when (val validation = ContactValidator.validate(rawPhone)) {
            is ContactValidationResult.Invalid -> {
                _uiState.update { it.copy(errorMessage = validation.reason) }
                false
            }
            is ContactValidationResult.Valid -> {
                authStore.addWhitelistContact(
                    contact = WhitelistedContact(
                        phoneNumber = validation.normalizedNumber,
                        label = rawLabel?.trim()?.takeIf { it.isNotEmpty() },
                    ),
                    nowMillis = System.currentTimeMillis(),
                )
                DebugLogger.event("Added allowed contact: ${rawLabel?.trim().orEmpty()} (${validation.normalizedNumber})")
                refreshAll(notice = "Contact added to Allowed Contacts.")
                true
            }
        }
    }

    fun removeWhitelistContact(phoneNumber: String) {
        authStore.removeWhitelistContact(phoneNumber, System.currentTimeMillis())
        DebugLogger.event("Removed allowed contact: $phoneNumber")
        _uiState.update { current ->
            val clearSelected = current.selectedContact != null &&
                RecoveryProtocol.numbersMatch(current.selectedContact.phoneNumber, phoneNumber)
            current.copy(
                selectedContact = if (clearSelected) null else current.selectedContact,
                selectedContactLocation = if (clearSelected) null else current.selectedContactLocation,
            )
        }
        refreshAll(notice = "Contact removed.")
    }

    fun selectContact(contact: WhitelistedContact) {
        val latest = historyStore.getLatestForContact(contact.phoneNumber, LocationDirection.RECEIVED)
            ?: historyStore.getLatestForContact(contact.phoneNumber, null)
        _uiState.update {
            it.copy(
                selectedContact = contact,
                selectedContactLocation = latest,
                errorMessage = null,
                statusNotice = null,
            )
        }
    }

    fun selectContactFromHistory(entry: LocationHistoryEntry) {
        val matched = authStore.findContactByNumber(entry.phoneNumber)
            ?: WhitelistedContact(phoneNumber = entry.phoneNumber, label = entry.contactName)
        _uiState.update {
            it.copy(
                selectedContact = matched,
                selectedContactLocation = entry,
                errorMessage = null,
                statusNotice = null,
            )
        }
    }

    fun clearSelectedContact() {
        _uiState.update {
            it.copy(
                selectedContact = null,
                selectedContactLocation = null,
                statusNotice = null,
                errorMessage = null,
            )
        }
    }

    fun requestLocationForContact(contact: WhitelistedContact) {
        val command = RecoveryProtocol.COMMAND_CHECK
        val hasPerm = smsSender.hasSendSmsPermission()
        val sentAuto = hasPerm && smsSender.sendTextSms(contact.phoneNumber, command)
        if (sentAuto) {
            DebugLogger.event("Sent '$command' SMS to ${contact.label ?: contact.phoneNumber}")
            _uiState.update {
                it.copy(
                    statusNotice = "Location request sent to ${contact.label ?: contact.phoneNumber}. Waiting for SMS reply...",
                    errorMessage = null,
                )
            }
        } else {
            val openedComposer = smsComposer.openComposer(contact.phoneNumber, command)
            if (openedComposer) {
                DebugLogger.event("Opened SMS composer with '$command' for ${contact.phoneNumber}")
                _uiState.update {
                    it.copy(
                        statusNotice = "Opened Messages app with '$command'. Tap Send to request location.",
                        errorMessage = null,
                    )
                }
            } else {
                DebugLogger.event("Failed to send '$command' to ${contact.phoneNumber}")
                _uiState.update {
                    it.copy(errorMessage = "Could not send location request. Grant SMS permission first.")
                }
            }
        }
    }

    fun setResponseFormat(format: SmsResponseFormat) {
        authStore.setResponseFormat(format, System.currentTimeMillis())
        DebugLogger.event("SMS response format set to ${format.name}")
        refreshAll(notice = null)
    }

    fun fetchCurrentLocation() {
        if (_uiState.value.isFetchingCurrentLocation) return
        _uiState.update { it.copy(isFetchingCurrentLocation = true, currentLocationSummary = null) }
        DebugLogger.event("Fetching current GPS location...")
        viewModelScope.launch {
            val resolution = locationResolver.resolve(timeoutMillis = 15_000L)
            val summary = when (resolution) {
                is LocationResolution.Fresh -> {
                    val acc = resolution.fix.accuracyMeters?.roundToInt() ?: 0
                    val coords = String.format(Locale.US, "%.7f, %.7f", resolution.fix.latitude, resolution.fix.longitude)
                    DebugLogger.event("Current GPS fix: $coords (±${acc}m)")
                    "Current Location: $coords (±${acc}m)"
                }
                is LocationResolution.LastKnown -> {
                    val acc = resolution.fix.accuracyMeters?.roundToInt() ?: 0
                    val coords = String.format(Locale.US, "%.7f, %.7f", resolution.fix.latitude, resolution.fix.longitude)
                    DebugLogger.event("Last known GPS fix: $coords (±${acc}m)")
                    "Last Known: $coords (±${acc}m)"
                }
                LocationResolution.Unavailable -> {
                    DebugLogger.event("Current GPS location unavailable")
                    "Location unavailable. Check GPS and permissions."
                }
            }
            _uiState.update {
                it.copy(
                    isFetchingCurrentLocation = false,
                    currentLocationSummary = summary,
                )
            }
        }
    }

    fun refreshAll(notice: String? = null) {
        val config = authStore.getConfig()
        val entries = historyStore.getEntries()
        _uiState.update { current ->
            val updatedSelectedLoc = current.selectedContact?.let { selected ->
                entries.firstOrNull {
                    RecoveryProtocol.numbersMatch(it.phoneNumber, selected.phoneNumber) &&
                        it.direction == LocationDirection.RECEIVED
                } ?: entries.firstOrNull {
                    RecoveryProtocol.numbersMatch(it.phoneNumber, selected.phoneNumber)
                }
            }
            current.copy(
                config = config,
                history = entries,
                selectedContactLocation = updatedSelectedLoc,
                errorMessage = null,
                statusNotice = notice ?: current.statusNotice,
            )
        }
    }

    fun clearNotices() {
        _uiState.update { it.copy(errorMessage = null, statusNotice = null) }
    }
}
