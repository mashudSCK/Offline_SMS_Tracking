package com.offlinesmstracking.sos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offlinesmstracking.sos.domain.SosUiState
import com.offlinesmstracking.sos.recovery.ui.RecoveryScreen
import com.offlinesmstracking.sos.recovery.ui.RecoveryViewModel
import com.offlinesmstracking.sos.ui.SosScreen

@Composable
fun AppContent(
    uiState: SosUiState,
    onSaveContact: (phoneNumber: String, displayName: String?) -> Unit,
    onPrepareTestMessage: () -> Unit,
    onInitiateSos: () -> Unit,
    onOpenAccessibleConfirm: () -> Unit,
    onDismissAccessibleConfirm: () -> Unit,
    onConfirmAccessibleSos: () -> Unit,
    onCancelSos: () -> Unit,
    onDismissStatus: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val recoveryViewModel: RecoveryViewModel = viewModel()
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
                text = { Text("Recovery") },
            )
        }
        if (selectedTab == 0) {
            SosScreen(
                uiState = uiState,
                onSaveContact = onSaveContact,
                onPrepareTestMessage = onPrepareTestMessage,
                onInitiateSos = onInitiateSos,
                onOpenAccessibleConfirm = onOpenAccessibleConfirm,
                onDismissAccessibleConfirm = onDismissAccessibleConfirm,
                onConfirmAccessibleSos = onConfirmAccessibleSos,
                onCancelSos = onCancelSos,
                onDismissStatus = onDismissStatus,
            )
        } else {
            RecoveryScreen(
                uiState = recoveryUiState,
                onGenerateCode = recoveryViewModel::generateNewPairingCode,
                onPairDevice = recoveryViewModel::pairDevice,
                onRevokeAccess = recoveryViewModel::revokeAccess,
                onSendRequest = recoveryViewModel::sendLocationRequest,
                onRefreshHistory = recoveryViewModel::refreshHistory,
            )
        }
    }
}
