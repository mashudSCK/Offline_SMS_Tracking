package com.offlinesmstracking.sos

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import com.offlinesmstracking.sos.recovery.ui.ContactDetailScreen
import com.offlinesmstracking.sos.recovery.ui.HistoryScreen
import com.offlinesmstracking.sos.recovery.ui.PermissionsScreen
import com.offlinesmstracking.sos.recovery.ui.RecoveryViewModel
import com.offlinesmstracking.sos.recovery.ui.WhitelistScreen
import com.offlinesmstracking.sos.ui.SosScreen
import com.offlinesmstracking.sos.ui.SosViewModel
import com.offlinesmstracking.sos.ui.theme.AppColors
import com.offlinesmstracking.sos.ui.theme.OfflineSmsTrackingTheme
import org.osmdroid.config.Configuration
import java.io.File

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
        val action = pendingSosAction
        pendingSosAction = null
        action?.invoke()
    }

    private val multiPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        logPermissionResults("Permissions", results)
        refreshDiagnostics()
    }

    private val singlePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        DebugLogger.event("Permission prompt result: granted=$granted")
        refreshDiagnostics()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLogger.init(applicationContext)
        installCrashLoggerOnce()
        configureOsmdroid()
        refreshDiagnostics()
        diagnosticsState.value?.let { diag ->
            DebugLogger.event(
                "App started (SDK ${diag.sdkInt}, SMS=${diag.sendSmsGranted && diag.receiveSmsGranted}, FineLoc=${diag.fineLocationGranted}, BgLoc=${diag.backgroundLocationGranted})",
            )
        }

        setContent {
            OfflineSmsTrackingTheme {
                var selectedTab by rememberSaveable { mutableIntStateOf(TAB_WHITELIST) }
                val sosUiState by sosViewModel.uiState.collectAsState()
                val recoveryUiState by recoveryViewModel.uiState.collectAsState()
                val logLines by DebugLogger.lines.collectAsState()
                val diagnostics = diagnosticsState.value ?: DiagnosticsCollector.collect(this)

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = AppColors.Background,
                    bottomBar = {
                        NavigationBar(
                            containerColor = AppColors.NavBarBackground,
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AppColors.PrimaryText,
                                selectedTextColor = AppColors.PrimaryText,
                                indicatorColor = AppColors.NavIndicator,
                                unselectedIconColor = AppColors.SecondaryText,
                                unselectedTextColor = AppColors.SecondaryText,
                            )

                            NavigationBarItem(
                                selected = selectedTab == TAB_SOS,
                                onClick = { selectedTab = TAB_SOS },
                                icon = { Icon(Icons.Default.Warning, contentDescription = "SOS") },
                                label = { Text("SOS") },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = selectedTab == TAB_WHITELIST,
                                onClick = {
                                    if (selectedTab == TAB_WHITELIST) {
                                        recoveryViewModel.clearSelectedContact()
                                    }
                                    selectedTab = TAB_WHITELIST
                                    recoveryViewModel.refreshAll()
                                },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Whitelist") },
                                label = { Text("Whitelist") },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = selectedTab == TAB_HISTORY,
                                onClick = {
                                    selectedTab = TAB_HISTORY
                                    recoveryViewModel.refreshAll()
                                },
                                icon = { Icon(Icons.Default.LocationOn, contentDescription = "History") },
                                label = { Text("History") },
                                colors = navColors,
                            )
                            NavigationBarItem(
                                selected = selectedTab == TAB_PERMISSIONS,
                                onClick = {
                                    selectedTab = TAB_PERMISSIONS
                                    refreshDiagnostics()
                                },
                                icon = { Icon(Icons.Default.Info, contentDescription = "Permissions") },
                                label = { Text("Permissions") },
                                colors = navColors,
                            )
                        }
                    },
                ) { innerPadding ->
                    val contentModifier = Modifier.padding(innerPadding)

                    when (selectedTab) {
                        TAB_SOS -> {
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
                                onRequestSmsPermission = ::requestSmsPermissions,
                                onOpenAppInfo = ::openAppInfoSettings,
                                modifier = contentModifier,
                            )
                        }

                        TAB_WHITELIST -> {
                            val selectedContact = recoveryUiState.selectedContact
                            if (selectedContact != null) {
                                ContactDetailScreen(
                                    contact = selectedContact,
                                    latestLocation = recoveryUiState.selectedContactLocation,
                                    statusNotice = recoveryUiState.statusNotice,
                                    errorMessage = recoveryUiState.errorMessage,
                                    onBack = recoveryViewModel::clearSelectedContact,
                                    onRequestLocation = {
                                        recoveryViewModel.requestLocationForContact(selectedContact)
                                    },
                                    onOpenStreetView = ::openGoogleStreetView,
                                    modifier = contentModifier,
                                )
                            } else {
                                WhitelistScreen(
                                    contacts = recoveryUiState.config.whitelist,
                                    errorMessage = recoveryUiState.errorMessage,
                                    onAddContact = recoveryViewModel::addWhitelistContact,
                                    onRemoveContact = recoveryViewModel::removeWhitelistContact,
                                    onSelectContact = recoveryViewModel::selectContact,
                                    onClearError = recoveryViewModel::clearNotices,
                                    modifier = contentModifier,
                                )
                            }
                        }

                        TAB_HISTORY -> {
                            HistoryScreen(
                                entries = recoveryUiState.history,
                                onSelectEntry = { entry ->
                                    recoveryViewModel.selectContactFromHistory(entry)
                                    selectedTab = TAB_WHITELIST
                                },
                                modifier = contentModifier,
                            )
                        }

                        else -> {
                            PermissionsScreen(
                                diagnostics = diagnostics,
                                responseFormat = recoveryUiState.config.responseFormat,
                                isFetchingCurrentLocation = recoveryUiState.isFetchingCurrentLocation,
                                currentLocationSummary = recoveryUiState.currentLocationSummary,
                                logLines = logLines,
                                onRequestSmsPermissions = ::requestSmsPermissions,
                                onRequestFineLocation = ::requestFineLocationPermission,
                                onRequestBackgroundLocation = ::requestBackgroundLocationPermission,
                                onOpenAppInfo = ::openAppInfoSettings,
                                onGetCurrentLocation = {
                                    if (!diagnostics.fineLocationGranted) {
                                        requestFineLocationPermission()
                                    } else {
                                        recoveryViewModel.fetchCurrentLocation()
                                    }
                                },
                                onSelectResponseFormat = recoveryViewModel::setResponseFormat,
                                onClearLogs = DebugLogger::clear,
                                modifier = contentModifier,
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
        recoveryViewModel.refreshAll()
    }

    private fun installCrashLoggerOnce() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                DebugLogger.recordCrashSync(thread.name, throwable)
            } catch (_: Throwable) {
                // ignore
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun configureOsmdroid() {
        val config = Configuration.getInstance()
        config.userAgentValue = packageName
        val tileCache = File(cacheDir, "osmdroid")
        config.osmdroidBasePath = tileCache
        config.osmdroidTileCache = File(tileCache, "tiles")
    }

    private fun refreshDiagnostics() {
        diagnosticsState.value = DiagnosticsCollector.collect(this)
    }

    private fun requestSmsPermissions() {
        multiPermissionsLauncher.launch(
            arrayOf(
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.SEND_SMS,
            ),
        )
    }

    private fun requestFineLocationPermission() {
        multiPermissionsLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun requestBackgroundLocationPermission() {
        val diag = DiagnosticsCollector.collect(this)
        if (!diag.fineLocationGranted) {
            requestFineLocationPermission()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            singlePermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    private fun openGoogleStreetView(latitude: Double, longitude: Double) {
        val streetViewUri = Uri.parse("google.streetview:cbll=$latitude,$longitude")
        val streetViewIntent = Intent(Intent.ACTION_VIEW, streetViewUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        val fallbackUri = Uri.parse(
            "https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=$latitude,$longitude",
        )
        val launched = runCatching {
            if (streetViewIntent.resolveActivity(packageManager) != null) {
                startActivity(streetViewIntent)
            } else {
                startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
            }
            true
        }.getOrDefault(false)

        if (!launched) {
            DebugLogger.event("Could not open Google Street View for $latitude, $longitude")
        }
    }

    private fun openAppInfoSettings() {
        DebugLogger.event("Opening Android App Info settings")
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }

    private fun requestSosPermissionsThen(action: () -> Unit) {
        val hasLoc = sosViewModel.hasLocationPermission()
        val hasSms = sosViewModel.hasSendSmsPermission()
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
        DebugLogger.event("$flow permissions: $summary")
        if (results[Manifest.permission.SEND_SMS] == false) {
            val rationale = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.SEND_SMS,
            )
            DebugLogger.event(
                "SEND_SMS denied (rationale=$rationale). On Android 13+ sideloads, enable 'Allow restricted settings' in App Info.",
            )
        }
    }

    companion object {
        private const val TAB_SOS = 0
        private const val TAB_WHITELIST = 1
        private const val TAB_HISTORY = 2
        private const val TAB_PERMISSIONS = 3

        @Volatile
        private var crashHandlerInstalled = false
    }
}
