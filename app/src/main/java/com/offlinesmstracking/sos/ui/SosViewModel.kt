package com.offlinesmstracking.sos.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.SosStateHolder
import com.offlinesmstracking.sos.domain.SosUiState
import com.offlinesmstracking.sos.platform.AndroidLocationFetcher
import com.offlinesmstracking.sos.platform.AndroidSmsComposer
import com.offlinesmstracking.sos.platform.AndroidSmsSender
import com.offlinesmstracking.sos.platform.SosPreferences
import kotlinx.coroutines.flow.StateFlow

class SosViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = SosPreferences(application)
    private val locationFetcher = AndroidLocationFetcher(application)
    private val smsSender = AndroidSmsSender(application)
    private val smsComposer = AndroidSmsComposer(application)
    private val locationResolver = LocationFallbackResolver(storage, locationFetcher)

    private val stateHolder = SosStateHolder(
        scope = viewModelScope,
        storage = storage,
        locationResolver = locationResolver,
        smsDispatcher = smsSender,
        smsComposer = smsComposer,
    )

    val uiState: StateFlow<SosUiState> = stateHolder.uiState

    fun hasLocationPermission(): Boolean = locationFetcher.hasLocationPermission()

    fun hasSendSmsPermission(): Boolean = smsSender.hasSendSmsPermission()

    fun saveContact(rawPhoneNumber: String, rawDisplayName: String? = null) {
        stateHolder.saveContact(rawPhoneNumber, rawDisplayName)
    }

    fun prepareTestMessage() {
        stateHolder.prepareTestMessage()
    }

    fun openAccessibleConfirm() {
        stateHolder.openAccessibleConfirm()
    }

    fun dismissAccessibleConfirm() {
        stateHolder.dismissAccessibleConfirm()
    }

    fun startSos() {
        stateHolder.startSos()
    }

    fun cancelSos() {
        stateHolder.cancelSos()
    }

    fun dismissStatus() {
        stateHolder.dismissStatus()
    }
}
