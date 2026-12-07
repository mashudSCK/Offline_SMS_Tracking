package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.platform.SmsComposerHandoff
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.platform.SosStorage
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestProcessor
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.ReplyLocationState
import com.offlinesmstracking.sos.recovery.domain.RequesterSessionController
import com.offlinesmstracking.sos.recovery.domain.RequesterWaitState
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.RecoveryHistoryLog
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryRequestProcessorTest {

    private class FakeAuthStore(
        private var currentConfig: RecoveryConfig = RecoveryConfig(
            enabled = true,
            whitelist = listOf(WhitelistedContact("+639171112222", "Mom")),
            hasPin = true,
            updatedAtMillis = 1L,
        ),
        private var pinValue: String? = "4829",
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = currentConfig
        override fun getPin(): String? = pinValue
        override fun setEnabled(enabled: Boolean, nowMillis: Long) { currentConfig = currentConfig.copy(enabled = enabled) }
        override fun savePin(pin: String, nowMillis: Long) { pinValue = pin; currentConfig = currentConfig.copy(hasPin = true) }
        override fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long) {
            currentConfig = currentConfig.copy(whitelist = currentConfig.whitelist + contact)
        }
        override fun removeWhitelistContact(phoneNumber: String, nowMillis: Long) {
            currentConfig = currentConfig.copy(whitelist = currentConfig.whitelist.filterNot { it.phoneNumber == phoneNumber })
        }
        override fun disableAndClearAll(nowMillis: Long) {
            pinValue = null
            currentConfig = RecoveryConfig(enabled = false)
        }
    }

    private class AlwaysReserveStore : ReplayReservationStore {
        override fun tryReserveSender(senderKey: String, nowMillis: Long, rateLimitCooldownMillis: Long): ReplayReservationResult {
            return ReplayReservationResult.RESERVED
        }
    }

    private class FakeSosStorage(private var savedFix: LocationFix? = null) : SosStorage {
        override fun getContact(): PrimarySosContact? = null
        override fun saveContact(contact: PrimarySosContact) = Unit
        override fun getLastKnownFix(): LocationFix? = savedFix
        override fun saveLastKnownFix(fix: LocationFix) { savedFix = fix }
    }

    private class FakeLocationFetcher(
        private val permissionGranted: Boolean = true,
        private val freshFix: LocationFix? = null,
        private val onRequest: () -> Unit = {},
    ) : LocationFetcher {
        var calls = 0
        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationEnabled(): Boolean = true
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? {
            calls++
            onRequest()
            return freshFix
        }
    }

    private class FakeSmsDispatcher(private val granted: Boolean = true) : SmsDispatcher {
        val sent = mutableListOf<Pair<String, String>>()
        override fun hasSendSmsPermission(): Boolean = granted
        override fun sendTextSms(destinationAddress: String, message: String): Boolean {
            if (!granted) return false
            sent.add(destinationAddress to message)
            return true
        }
    }

    private class FakeComposer : SmsComposerHandoff {
        val opened = mutableListOf<Pair<String, String>>()
        override fun openComposer(recipient: String, body: String): Boolean {
            opened.add(recipient to body)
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
    fun repliesWithFreshLastKnownAndUnavailableToWhitelistedSender() = runTest {
        val nowMillis = Instant.parse("2026-12-07T02:45:00Z").toEpochMilli()
        val oldFixMillis = Instant.parse("2026-12-07T01:30:00Z").toEpochMilli()
        val sender = FakeSmsDispatcher()

        val freshFix = LocationFix(14.59951, 120.98422, fixTimeMillis = nowMillis - 5_000L, accuracyMeters = 10f)
        val pFresh = RecoveryRequestProcessor(
            validator = RecoveryRequestValidator(FakeAuthStore(), AlwaysReserveStore(), clockMillis = { nowMillis }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(), FakeLocationFetcher(freshFix = freshFix), clockMillis = { nowMillis }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowMillis },
            zoneId = ZoneOffset.ofHours(8),
        )
        pFresh.handleIncomingRequest("+639171112222", "LOCATE 4829")
        assertTrue(sender.sent.last().second.contains("FINDMYPHONE: Location: 14.59951, 120.98422"))

        val savedFix = LocationFix(14.59951, 120.98422, fixTimeMillis = oldFixMillis, accuracyMeters = 15f)
        val pLast = RecoveryRequestProcessor(
            validator = RecoveryRequestValidator(FakeAuthStore(), AlwaysReserveStore(), clockMillis = { nowMillis }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(savedFix), FakeLocationFetcher(freshFix = null), clockMillis = { nowMillis }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowMillis },
            zoneId = ZoneOffset.ofHours(8),
        )
        pLast.handleIncomingRequest("+639171112222", "LOCATE 4829")
        assertTrue(sender.sent.last().second.contains("Last known location:"))
        assertTrue(sender.sent.last().second.contains("2026-12-07 09:30 +08:00"))

        val pUnavail = RecoveryRequestProcessor(
            validator = RecoveryRequestValidator(FakeAuthStore(), AlwaysReserveStore(), clockMillis = { nowMillis }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(null), FakeLocationFetcher(permissionGranted = false), clockMillis = { nowMillis }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { nowMillis },
            zoneId = ZoneOffset.ofHours(8),
        )
        pUnavail.handleIncomingRequest("+639171112222", "LOCATE 4829")
        assertEquals("FINDMYPHONE: Location unavailable.", sender.sent.last().second)
    }

    @Test
    fun preSendDisableRecheckBlocksReplyAndRejectedRequestSkipsLocation() = runTest {
        val authStore = FakeAuthStore()
        val sender = FakeSmsDispatcher()
        val fetcher = FakeLocationFetcher(
            freshFix = LocationFix(14.5, 120.9, 1_000L, 10f),
            onRequest = { authStore.disableAndClearAll(2_000L) },
        )
        val processor = RecoveryRequestProcessor(
            validator = RecoveryRequestValidator(authStore, AlwaysReserveStore(), clockMillis = { 1_000L }),
            locationResolver = LocationFallbackResolver(FakeSosStorage(), fetcher, clockMillis = { 1_000L }),
            smsDispatcher = sender,
            historyLog = FakeHistory(),
            clockMillis = { 1_000L },
        )

        processor.handleIncomingRequest("+639171112222", "LOCATE 4829")
        assertEquals(0, sender.sent.size)

        val callsBefore = fetcher.calls
        processor.handleIncomingRequest("+639171112222", "LOCATE 4829")
        assertEquals(callsBefore, fetcher.calls)
        assertEquals(0, sender.sent.size)
    }

    @Test
    fun requesterSendsLocateCommandShowsNoReplyYetAndReceivesReply() = runTest {
        val sender = FakeSmsDispatcher(granted = true)
        val composer = FakeComposer()
        val controller = RequesterSessionController(
            scope = this,
            smsDispatcher = sender,
            smsComposer = composer,
            clockMillis = { 1_000_000L },
            waitWindowSeconds = 90,
        )

        assertTrue(controller.sendLocateRequest("+639175556666", "4829"))
        assertEquals(1, sender.sent.size)
        assertEquals("LOCATE 4829", sender.sent.first().second)
        assertTrue(controller.waitState.value is RequesterWaitState.Waiting)

        advanceTimeBy(91_000L)
        advanceUntilIdle()
        assertTrue(controller.waitState.value is RequesterWaitState.NoReplyYet)

        assertTrue(controller.onIncomingReply("09175556666", "FINDMYPHONE: Location unavailable."))
        val received = controller.waitState.value as RequesterWaitState.ReplyReceived
        assertEquals(ReplyLocationState.UNAVAILABLE, received.reply.state)
    }
}
