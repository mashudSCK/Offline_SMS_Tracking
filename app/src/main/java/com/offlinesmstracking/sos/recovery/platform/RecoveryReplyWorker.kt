package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.platform.AndroidLocationFetcher
import com.offlinesmstracking.sos.platform.AndroidSmsSender
import com.offlinesmstracking.sos.platform.SosPreferences
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestProcessor
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator

class RecoveryReplyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sender = inputData.getString(KEY_SENDER) ?: return Result.failure()
        val body = inputData.getString(KEY_BODY) ?: return Result.failure()

        val authStore = RecoveryKeystoreStore(applicationContext)
        val replayStore = RecoveryReplayStore(applicationContext)
        val historyStore = RecoveryHistoryStore(applicationContext)
        val sosStorage = SosPreferences(applicationContext)
        val locationFetcher = AndroidLocationFetcher(applicationContext)
        val smsSender = AndroidSmsSender(applicationContext)

        val validator = RecoveryRequestValidator(authStore, replayStore)
        val locationResolver = LocationFallbackResolver(sosStorage, locationFetcher)
        val processor = RecoveryRequestProcessor(
            authStore = authStore,
            validator = validator,
            locationResolver = locationResolver,
            smsDispatcher = smsSender,
            historyLog = historyStore,
            onHistoryUpdated = { LocationHistoryBus.notifyUpdated() },
        )

        processor.handleIncomingRequest(sender, body)
        return Result.success()
    }

    companion object {
        const val KEY_SENDER = "sender"
        const val KEY_BODY = "body"
    }
}
