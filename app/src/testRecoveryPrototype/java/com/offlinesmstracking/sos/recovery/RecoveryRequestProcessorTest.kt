package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.platform.SosStorage
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestProcessor
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.ReplyLocationState
import com.offlinesmstracking.sos.recovery.domain.RequesterSessionController
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryLog
import com.offlinesmstracking.sos.recovery.platform.RecoverySmsDispatcher
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryRequestProcessorTest {

    private val secret = ByteArray(32) { (it + 3).toByte() }
    private val pairedNumber = "+639171234567"

    private class FakeAuthStore(
        private var currentConfig: RecoveryConfig = RecoveryConfig(true, "+639171234567", "Phone B", 1L, null),
        private var secretBytes: ByteArray? = ByteArray(32) { (it + 3).toByte() },
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = currentConfig
        override fun getPairingSecret(): ByteArray? = secretBytes
        override fun savePairing(pairedPhoneNumber: String, pairedDeviceLabel: String?, secret: ByteArray, pairedAtMillis: Long) {
            currentConfig = RecoveryConfig(true, pairedPhoneNumber, pairedDeviceLabel, pairedAtMillis, null)
            secretBytes = secret
        }
        override fun revoke(revokedAtMillis: Long) {
            currentConfig = RecoveryConfig(false, null, null, null, revokedAtMillis)
            secretBytes = null
        }
    }

    private class FakeReplayStore : ReplayReservationStore {
        private val seen = mutableSetOf<String>()
        override fun tryReserve(requestId: String, nowMillis: Long, retentionMillis: Long, rateLimitCooldownMillis: Long): ReplayReservationResult {
            return if (seen.add(requestId)) ReplayReservationResult.RESERVED else ReplayReservationResult.DUPLICATE_REPLAY
        }
    }

    private class FakeSosStorage(var savedFix: LocationFix? = null) : SosStorage {
        override fun getContact(): PrimarySosContact? = null
        override fun saveContact(contact: PrimarySosContact) = Unit
        override fun getLastKnownFix(): LocationFix? = savedFix
        override fun saveLastKnownFix(fix: LocationFix) { savedFix = fix }
    }

    private class FakeLocationFetcher(
        private val permissionGranted: Boolean = true,
        private val locationEnabled: Boolean = true,
        private val freshFix: LocationFix? = null,
        private val onRequest: () -> Unit = {},
    ) : LocationFetcher {
        var calls = 0
        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationEnabled(): Boolean = locationEnabled
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? {
            calls++
            onRequest()
            return freshFix
        }
    }

    private class FakeSmsSender : RecoverySmsDispatcher {
        val sent = mutableListOf<Pair<String, String>>()
        override fun sendTextSms(destinationAddress: String, message: String): Boolean {
            sent.add(destinationAddress to message)
            return true
        }
    }

    private class FakeHistory : RecoveryHistoryLog {
        private val items = mutableListOf<RecoveryHistoryEntry>()
        override fun append(entry: RecoveryHistoryEntry) { items.add(0, entry) }
        override fun getEntries(): List<RecoveryHistoryEntry> = items.toList()
        override fun clear() { items.clear() }
    }

    @Test
    fun sendsCorrelatedAuthenticatedFreshReply() = runTest {
        val nowSec = 1_796_536_500L
        val freshFix = LocationFix(14.59951, 120.98422, fixTimeMillis = (nowSec - 5L) * 1_000L, accuracyMeters = 10f)
        val authStore = FakeAuthStore()
        val sosStorage = FakeSosStorage()
        val fetcher = FakeLocationFetcher(freshFix = freshFix)
        val sender = FakeSmsSender()
        val history = FakeHistory()
        val processor = RecoveryRequestProcessor(
            authStore = authStore,
            validator = RecoveryRequestValidator(authStore, FakeReplayStore(), clockMillis = { nowSec * 1_000L }),
            locationResolver = LocationFallbackResolver(sosStorage, fetcher, clockMillis = { nowSec * 1_000L }),
            smsDispatcher = sender,
            historyLog = history,
            clockMillis = { nowSec * 1_000L },
        )

        val sms = RecoveryProtocol.createSignedRequest("req-fresh", nowSec - 2L, secret)
        processor.handleIncomingRequest(pairedNumber, sms)

        assertEquals(1, sender.sent.size)
        val parsed = RecoveryProtocol.parseReply(sender.sent.first().second)
        assertNotNull(parsed)
        assertTrue(RecoveryProtocol.verifyReply(parsed!!, secret))
        assertEquals("req-fresh", parsed.requestId)
        assertEquals(ReplyLocationState.FRESH, parsed.locationState)
    }

    @Test
    fun sendsLastKnownWithOriginalTimestampAndUnavailableWhenNoFix() = runTest {
        val nowSec = 1_796_536_500L
        val originalFixTime = (nowSec - 3_600L) * 1_000L
        val savedFix = LocationFix(14.59951, 120.98422, fixTimeMillis = originalFixTime, accuracyMeters = 15f)
        val authStore = FakeAuthStore()
        val sender = FakeSmsSender()

        val processorLastKnown = RecoveryRequestProcessor(
            authStore = authStore,
            validator = RecoveryRequestValidator(authStore, FakeReplayStore(), clockMillis = { nowSec * 1_000L }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(savedFix), FakeLocationFetcher(freshFix = null), clockMillis = { nowSec * 1_000L }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowSec * 1_000L },
        )
        processorLastKnown.handleIncomingRequest(pairedNumber, RecoveryProtocol.createSignedRequest("req-last", nowSec - 2L, secret))

        val lastReply = RecoveryProtocol.parseReply(sender.sent.last().second)!!
        assertEquals(ReplyLocationState.LAST_KNOWN, lastReply.locationState)
        assertEquals(originalFixTime, lastReply.fix?.fixTimeMillis)

        val processorUnavailable = RecoveryRequestProcessor(
            authStore = authStore,
            validator = RecoveryRequestValidator(authStore, FakeReplayStore(), clockMillis = { nowSec * 1_000L }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(null), FakeLocationFetcher(permissionGranted = false), clockMillis = { nowSec * 1_000L }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowSec * 1_000L },
        )
        processorUnavailable.handleIncomingRequest(pairedNumber, RecoveryProtocol.createSignedRequest("req-none", nowSec - 2L, secret))

        val unavailReply = RecoveryProtocol.parseReply(sender.sent.last().second)!!
        assertEquals(ReplyLocationState.UNAVAILABLE, unavailReply.locationState)
    }

    @Test
    fun rechecksRevocationBeforeSendingAndSkipsLocationOnRejectedRequest() = runTest {
        val nowSec = 1_796_536_500L
        val authStore = FakeAuthStore()
        val sender = FakeSmsSender()
        val fetcher = FakeLocationFetcher(
            freshFix = LocationFix(14.5, 120.9, nowSec * 1_000L, 10f),
            onRequest = { authStore.revoke(nowSec * 1_000L) },
        )
        val processor = RecoveryRequestProcessor(
            authStore = authStore,
            validator = RecoveryRequestValidator(authStore, FakeReplayStore(), clockMillis = { nowSec * 1_000L }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(), fetcher, clockMillis = { nowSec * 1_000L }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowSec * 1_000L },
        )

        // Revoked during location lookup -> pre-send recheck blocks SMS reply
        processor.handleIncomingRequest(pairedNumber, RecoveryProtocol.createSignedRequest("req-rev", nowSec - 2L, secret))
        assertEquals(0, sender.sent.size)

        // Rejected request never calls location fetcher again
        val callsBefore = fetcher.calls
        processor.handleIncomingRequest(pairedNumber, RecoveryProtocol.createSignedRequest("req-after", nowSec - 2L, secret))
        assertEquals(callsBefore, fetcher.calls)
        assertEquals(0, sender.sent.size)
    }

    @Test
    fun requesterShowsNoReplyYetAfterWaitWindowAndVerifiesCorrelatedReply() = runTest {
        val authStore = FakeAuthStore()
        val sender = FakeSmsSender()
        val controller = RequesterSessionController(
            scope = this,
            authStore = authStore,
            smsDispatcher = sender,
            clockMillis = { 1_796_536_500_000L },
            waitWindowSeconds = 90,
        )

        val reqId = controller.sendLocationRequest()
        assertNotNull(reqId)
        assertEquals(1, sender.sent.size)
        assertTrue(controller.waitState.value is RequesterWaitState.Waiting)

        // Tampered reply is ignored
        val forged = RecoveryProtocol.createSignedReply(reqId!!, ReplyLocationState.UNAVAILABLE, null, ByteArray(32) { 9 })
        controller.onIncomingReply(forged)
        assertTrue(controller.waitState.value is RequesterWaitState.Waiting)

        // Wait window expires -> "No reply yet"
        advanceTimeBy(91_000L)
        advanceUntilIdle()
        assertTrue(controller.waitState.value is RequesterWaitState.NoReplyYet)

        // Late authenticated correlated reply is still accepted and displayed
        val validReply = RecoveryProtocol.createSignedReply(reqId, ReplyLocationState.UNAVAILABLE, null, secret)
        controller.onIncomingReply(validReply)
        assertTrue(controller.waitState.value is RequesterWaitState.ReplyReceived)
    }
}
