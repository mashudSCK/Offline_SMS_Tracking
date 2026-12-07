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

object RecoveryReplyBus {
    private val _incomingReplies = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val incomingReplies: SharedFlow<String> = _incomingReplies.asSharedFlow()

    fun emitReply(rawBody: String) {
        _incomingReplies.tryEmit(rawBody)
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
            RecoveryReplyBus.emitReply(fullBody)
            return
        }

        val parsedReq = RecoveryProtocol.parseRequest(fullBody) ?: return

        RecoveryHistoryStore(context).append(
            RecoveryHistoryEntry(
                timestampMillis = System.currentTimeMillis(),
                requestId = parsedReq.requestId,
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
