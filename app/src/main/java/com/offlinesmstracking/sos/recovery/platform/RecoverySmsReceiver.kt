package com.offlinesmstracking.sos.recovery.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.platform.AndroidLocationFetcher
import com.offlinesmstracking.sos.platform.AndroidSmsSender
import com.offlinesmstracking.sos.platform.DebugLogger
import com.offlinesmstracking.sos.platform.SosPreferences
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestProcessor
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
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
        DebugLogger.init(context)
        try {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (messages.isNullOrEmpty()) return

            DebugLogger.event("SMS broadcast received")

            val sender = messages.first().originatingAddress.orEmpty()
            val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()
            val incomingSubId = extractSubscriptionId(intent)

            val appContext = context.applicationContext
            val authStore = RecoveryKeystoreStore(appContext)
            val matchedContact = authStore.findContactByNumber(sender)

            // 1. Incoming location reply (raw lat, lng or Google Maps link) from a whitelisted contact
            val parsedCoords = RecoveryProtocol.parseCoordinates(fullBody)
            if (parsedCoords != null && matchedContact != null) {
                val historyStore = RecoveryHistoryStore(appContext)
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

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val replayStore = RecoveryReplayStore(appContext)
                    val historyStore = RecoveryHistoryStore(appContext)
                    val sosStorage = SosPreferences(appContext)
                    val locationFetcher = AndroidLocationFetcher(appContext)
                    val smsSender = AndroidSmsSender(appContext)

                    val validator = RecoveryRequestValidator(authStore, replayStore)
                    val locationResolver = LocationFallbackResolver(sosStorage, locationFetcher)
                    val processor = RecoveryRequestProcessor(
                        authStore = authStore,
                        validator = validator,
                        locationResolver = locationResolver,
                        smsDispatcher = smsSender,
                        historyLog = historyStore,
                        onHistoryUpdated = { LocationHistoryBus.notifyUpdated() },
                        maxLocationWaitMillis = RecoveryRequestProcessor.DEFAULT_MAX_LOCATION_WAIT_MILLIS,
                    )
                    processor.handleIncomingRequest(sender, fullBody, incomingSubId)
                } catch (t: Throwable) {
                    DebugLogger.e("RecoverySmsReceiver", "Error processing check SMS", t)
                } finally {
                    pendingResult.finish()
                }
            }
        } catch (t: Throwable) {
            DebugLogger.e("RecoverySmsReceiver", "Error handling incoming SMS", t)
        }
    }

    private fun extractSubscriptionId(intent: Intent): Int? {
        val extras = intent.extras ?: return null
        val keys = listOf("subscription", "android.telephony.extra.SUBSCRIPTION_INDEX", "sub_id")
        for (key in keys) {
            if (!extras.containsKey(key)) continue
            val value = when (val raw = extras.get(key)) {
                is Int -> raw
                is Long -> raw.toInt()
                else -> -1
            }
            if (value >= 0) return value
        }
        return null
    }
}
