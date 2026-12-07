package com.offlinesmstracking.sos

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.offlinesmstracking.sos.ui.SosScreen
import com.offlinesmstracking.sos.ui.SosViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SosViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // Proceed with SOS countdown whether permission was granted or denied
        viewModel.startSos()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val uiState by viewModel.uiState.collectAsState()
                AppContent(
                    uiState = uiState,
                    onSaveContact = viewModel::saveContact,
                    onPrepareTestMessage = viewModel::prepareTestMessage,
                    onInitiateSos = ::initiateSosWithLocationPermission,
                    onOpenAccessibleConfirm = viewModel::openAccessibleConfirm,
                    onDismissAccessibleConfirm = viewModel::dismissAccessibleConfirm,
                    onConfirmAccessibleSos = ::initiateSosWithLocationPermission,
                    onCancelSos = viewModel::cancelSos,
                    onDismissStatus = viewModel::dismissStatus,
                )
            }
        }
    }

    private fun initiateSosWithLocationPermission() {
        if (viewModel.hasLocationPermission()) {
            viewModel.startSos()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }
}
