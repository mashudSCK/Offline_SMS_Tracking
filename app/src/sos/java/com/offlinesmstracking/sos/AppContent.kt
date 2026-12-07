package com.offlinesmstracking.sos

import androidx.compose.runtime.Composable
import com.offlinesmstracking.sos.domain.SosUiState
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
}
