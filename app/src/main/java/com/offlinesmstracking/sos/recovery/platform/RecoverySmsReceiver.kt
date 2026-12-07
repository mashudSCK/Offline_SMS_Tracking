package com.offlinesmstracking.sos.recovery.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.offlinesmstracking.sos.recovery.domain.HistoryStage
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class IncomingRecoveryReply(
    val senderNumber: String,
    val rawBody: String,
)

object RecoveryReplyBus {
    private val _incomingReplies = MutableSharedFlow<IncomingRecoveryReply>(extraBufferCapacity = 8)
    val incomingReplies: SharedFlow<IncomingRecoveryReply> = _incomingReplies.asSharedFlow()

    fun emitReply(senderNumber: String, rawBody: String) {
        _incomingReplies.tryEmit(IncomingRecoveryReply(senderNumber, rawBody))
    }
}

class RecoverySmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.first().originatingAddress.orEmpty()
        val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()

        if (RecoveryProtocol.parseReply(fullBody) != null) {
            RecoveryReplyBus.emitReply(sender, fullBody)
            return
        }

        if (RecoveryProtocol.parseLocateCommand(fullBody) == null) return

        RecoveryHistoryStore(context).append(
            RecoveryHistoryEntry(
                timestampMillis = System.currentTimeMillis(),
                accepted = false,
                stage = HistoryStage.SMS_RECEIVED,
                reason = "EnqueuedWorker",
                replyDispatched = false,
            ),
        )

        val work = OneTimeWorkRequestBuilder<RecoveryReplyWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                Data.Builder()
                    .putString(RecoveryReplyWorker.KEY_SENDER, sender)
                    .putString(RecoveryReplyWorker.KEY_BODY, fullBody)
                    .build(),
            )
            .build()

        WorkManager.getInstance(context).enqueue(work)
    }
}
