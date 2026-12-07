package com.offlinesmstracking.sos.recovery.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.UUID

object LocationHistoryBus {
    private val _updates = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val updates: SharedFlow<Unit> = _updates.asSharedFlow()

    fun notifyUpdated() {
        _updates.tryEmit(Unit)
    }
}

class RecoverySmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        DebugLogger.event("SMS broadcast received")

        val sender = messages.first().originatingAddress.orEmpty()
        val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()

        val authStore = RecoveryKeystoreStore(context)
        val matchedContact = authStore.findContactByNumber(sender)

        // 1. Incoming location reply (raw lat, lng or Google Maps link) from a whitelisted contact
        val parsedCoords = RecoveryProtocol.parseCoordinates(fullBody)
        if (parsedCoords != null && matchedContact != null) {
            val historyStore = RecoveryHistoryStore(context)
            historyStore.append(
                LocationHistoryEntry(
                    id = UUID.randomUUID().toString(),
                    phoneNumber = sender,
                    contactName = matchedContact.label,
                    direction = LocationDirection.RECEIVED,
                    latitude = parsedCoords.latitude,
                    longitude = parsedCoords.longitude,
                    accuracyMeters = parsedCoords.accuracyMeters,
                    timestampMillis = System.currentTimeMillis(),
                ),
            )
            DebugLogger.event(
                "Received location from ${matchedContact.label ?: sender}: ${parsedCoords.latitude}, ${parsedCoords.longitude}",
            )
            LocationHistoryBus.notifyUpdated()
            return
        }

        // 2. Incoming `check` location request command
        if (!RecoveryProtocol.isCheckCommand(fullBody)) {
            DebugLogger.event("Ignored SMS from $sender: command was not check")
            return
        }

        if (matchedContact == null) {
            DebugLogger.event("Ignored check from $sender: sender not in whitelist")
            return
        }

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
