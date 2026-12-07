package com.offlinesmstracking.sos

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.DeviceDiagnostics
import com.offlinesmstracking.sos.platform.DiagnosticsCollector
import com.offlinesmstracking.sos.recovery.ui.RecoveryScreen
import com.offlinesmstracking.sos.recovery.ui.RecoveryViewModel
import com.offlinesmstracking.sos.ui.ConsoleScreen
import com.offlinesmstracking.sos.ui.SosScreen
import com.offlinesmstracking.sos.ui.SosViewModel

class MainActivity : ComponentActivity() {

    private val sosViewModel: SosViewModel by viewModels()
    private val recoveryViewModel: RecoveryViewModel by viewModels()

    private var pendingSosAction: (() -> Unit)? = null
    private val diagnosticsState = mutableStateOf<DeviceDiagnostics?>(null)

    private val sosPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        logPermissionResults("SOS", results)
        refreshDiagnostics()
        // Proceed whether granted or denied (falls back to Location unavailable / SMS composer)
        val action = pendingSosAction
        pendingSosAction = null
        action?.invoke()
    }

    private val recoveryPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        logPermissionResults("Recovery", results)
        refreshDiagnostics()
    }

    private val smsOnlyPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val rationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.SEND_SMS,
        )
        DebugLogger.d(TAG, "SEND_SMS direct request result: granted=$granted, shouldShowRationale=$rationale")
        refreshDiagnostics()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshDiagnostics()
        diagnosticsState.value?.let { diag ->
            DebugLogger.d(TAG, "App started: SDK=${diag.sdkInt}, installer=${diag.installerPackage}, sendSms=${diag.sendSmsGranted}, appOp=${diag.sendSmsAppOpMode}, subId=${diag.defaultSmsSubId}")
        }

        setContent {
            MaterialTheme {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                val sosUiState by sosViewModel.uiState.collectAsState()
                val recoveryUiState by recoveryViewModel.uiState.collectAsState()
                val logLines by DebugLogger.lines.collectAsState()
                val diagnostics = diagnosticsState.value ?: DiagnosticsCollector.collect(this)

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
                        Tab(
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                refreshDiagnostics()
                            },
                            text = { Text("Console") },
                        )
                    }

                    when (selectedTab) {
                        0 -> {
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
                                hasSendSmsPermission = diagnostics.sendSmsGranted,
                                onRequestSmsPermission = ::requestSmsPermissionDirectly,
                                onOpenAppInfo = ::openAppInfoSettings,
                            )
                        }
                        1 -> {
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
                        else -> {
                            ConsoleScreen(
                                diagnostics = diagnostics,
                                logLines = logLines,
                                onRefreshDiagnostics = {
                                    refreshDiagnostics()
                                    diagnosticsState.value?.let { d ->
                                        DebugLogger.d(TAG, "Refreshed diagnostics: sendSms=${d.sendSmsGranted}, appOp=${d.sendSmsAppOpMode}, subId=${d.defaultSmsSubId}")
                                    }
                                },
                                onRequestSmsPermission = ::requestSmsPermissionDirectly,
                                onOpenAppInfo = ::openAppInfoSettings,
                                onClearLogs = DebugLogger::clear,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDiagnostics()
    }

    private fun refreshDiagnostics() {
        diagnosticsState.value = DiagnosticsCollector.collect(this)
    }

    private fun requestSmsPermissionDirectly() {
        val rationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.SEND_SMS,
        )
        DebugLogger.d(TAG, "Launching SEND_SMS permission prompt (shouldShowRationale=$rationale)")
        smsOnlyPermissionLauncher.launch(Manifest.permission.SEND_SMS)
    }

    private fun openAppInfoSettings() {
        DebugLogger.d(TAG, "Opening Android App Info settings for package=$packageName")
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }

    private fun requestSosPermissionsThen(action: () -> Unit) {
        val hasLoc = sosViewModel.hasLocationPermission()
        val hasSms = sosViewModel.hasSendSmsPermission()
        DebugLogger.d(TAG, "requestSosPermissionsThen: hasLoc=$hasLoc, hasSendSms=$hasSms")
        if (hasLoc && hasSms) {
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

    private fun logPermissionResults(flow: String, results: Map<String, Boolean>) {
        val summary = results.entries.joinToString(", ") { (k, v) ->
            "${k.substringAfterLast('.')}=$v"
        }
        DebugLogger.d(TAG, "$flow permission results: $summary")
        if (results[Manifest.permission.SEND_SMS] == false) {
            val rationale = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.SEND_SMS,
            )
            DebugLogger.w(
                TAG,
                "SEND_SMS denied (shouldShowRationale=$rationale). If sideloaded on Android 13+, enable 'Allow restricted settings' in App Info.",
            )
        }
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
