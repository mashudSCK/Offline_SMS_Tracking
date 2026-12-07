package com.offlinesmstracking.sos

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.offlinesmstracking.sos.recovery.ui.RecoveryScreen
import com.offlinesmstracking.sos.recovery.ui.RecoveryViewModel
import com.offlinesmstracking.sos.ui.SosScreen
import com.offlinesmstracking.sos.ui.SosViewModel

class MainActivity : ComponentActivity() {

    private val sosViewModel: SosViewModel by viewModels()
    private val recoveryViewModel: RecoveryViewModel by viewModels()

    private var pendingSosAction: (() -> Unit)? = null

    private val sosPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // Proceed whether granted or denied (falls back to Location unavailable / SMS composer)
        val action = pendingSosAction
        pendingSosAction = null
        action?.invoke()
    }

    private val recoveryPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                val sosUiState by sosViewModel.uiState.collectAsState()
                val recoveryUiState by recoveryViewModel.uiState.collectAsState()

                Column(modifier = Modifier.fillMaxSize()) {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("SOS") },
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                recoveryViewModel.refreshHistory()
                            },
                            text = { Text("Find My Phone") },
                        )
                    }

                    if (selectedTab == 0) {
                        SosScreen(
                            uiState = sosUiState,
                            onSaveContact = sosViewModel::saveContact,
                            onPrepareTestMessage = {
                                requestSosPermissionsThen { sosViewModel.prepareTestMessage() }
                            },
                            onInitiateSos = {
                                requestSosPermissionsThen { sosViewModel.startSos() }
                            },
                            onOpenAccessibleConfirm = sosViewModel::openAccessibleConfirm,
                            onDismissAccessibleConfirm = sosViewModel::dismissAccessibleConfirm,
                            onConfirmAccessibleSos = {
                                requestSosPermissionsThen { sosViewModel.startSos() }
                            },
                            onCancelSos = sosViewModel::cancelSos,
                            onDismissStatus = sosViewModel::dismissStatus,
                        )
                    } else {
                        RecoveryScreen(
                            uiState = recoveryUiState,
                            onToggleEnabled = { enabled ->
                                if (enabled) {
                                    recoveryPermissionsLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.RECEIVE_SMS,
                                            Manifest.permission.SEND_SMS,
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                }
                                recoveryViewModel.setEnabled(enabled)
                            },
                            onSavePin = recoveryViewModel::savePin,
                            onAddWhitelist = recoveryViewModel::addWhitelistContact,
                            onRemoveWhitelist = recoveryViewModel::removeWhitelistContact,
                            onDisableAndClearAll = recoveryViewModel::disableAndClearAll,
                            onLocateLostPhone = { target, pin ->
                                recoveryViewModel.locateLostPhone(target, pin)
                            },
                            onRefreshHistory = recoveryViewModel::refreshHistory,
                        )
                    }
                }
            }
        }
    }

    private fun requestSosPermissionsThen(action: () -> Unit) {
        if (sosViewModel.hasLocationPermission() && sosViewModel.hasSendSmsPermission()) {
            action()
        } else {
            pendingSosAction = action
            sosPermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.SEND_SMS,
                ),
            )
        }
    }
}
