package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.platform.SosStorage
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestProcessor
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.LocationHistoryLog
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryRequestProcessorTest {

    private class FakeAuthStore(
        private var config: RecoveryConfig,
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = config
        override fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long) {
            config = config.copy(whitelist = config.whitelist + contact)
        }
        override fun removeWhitelistContact(phoneNumber: String, nowMillis: Long) {
            config = config.copy(whitelist = config.whitelist.filterNot { RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber) })
        }
        override fun setResponseFormat(format: SmsResponseFormat, nowMillis: Long) {
            config = config.copy(responseFormat = format)
        }
        override fun findContactByNumber(phoneNumber: String): WhitelistedContact? {
            return config.whitelist.firstOrNull { RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber) }
        }
    }

    private class FakeReplayStore : ReplayReservationStore {
        override fun tryReserveSender(senderKey: String, nowMillis: Long, rateLimitCooldownMillis: Long) =
            ReplayReservationResult.RESERVED
    }

    private class FakeStorage : SosStorage {
        private var fix: LocationFix? = null
        override fun getContact(): PrimarySosContact? = null
        override fun saveContact(contact: PrimarySosContact) = Unit
        override fun getLastKnownFix(): LocationFix? = fix
        override fun saveLastKnownFix(fix: LocationFix) { this.fix = fix }
    }

    private class FakeLocationFetcher(private val fresh: LocationFix?) : LocationFetcher {
        override fun hasLocationPermission(): Boolean = true
        override fun isLocationEnabled(): Boolean = true
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? = fresh
    }

    private class FakeSmsDispatcher : SmsDispatcher {
        val sentMessages = mutableListOf<Triple<String, String, Int?>>()
        override fun hasSendSmsPermission(): Boolean = true
        override fun sendTextSms(destinationAddress: String, message: String, subscriptionId: Int?): Boolean {
            sentMessages.add(Triple(destinationAddress, message, subscriptionId))
            return true
        }
    }

    private class FakeHistoryLog : LocationHistoryLog {
        val items = mutableListOf<LocationHistoryEntry>()
        override fun append(entry: LocationHistoryEntry) { items.add(0, entry) }
        override fun getEntries(): List<LocationHistoryEntry> = items.toList()
        override fun getLatestForContact(phoneNumber: String, direction: LocationDirection?): LocationHistoryEntry? =
            items.firstOrNull { RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber) }
        override fun clear() { items.clear() }
    }

    @Test
    fun `check command replies with raw coordinates and logs Sent entry`() = runTest {
        val auth = FakeAuthStore(
            RecoveryConfig(
                whitelist = listOf(WhitelistedContact("09631240966", "jers")),
                responseFormat = SmsResponseFormat.RAW_GPS,
            ),
        )
        val sms = FakeSmsDispatcher()
        val history = FakeHistoryLog()
        val fix = LocationFix(6.6196473, 124.5972474, 1_700_000_000_000L, 100f)

        val processor = RecoveryRequestProcessor(
            authStore = auth,
            validator = RecoveryRequestValidator(auth, FakeReplayStore()),
            locationResolver = LocationFallbackResolver(FakeStorage(), FakeLocationFetcher(fix)),
            smsDispatcher = sms,
            historyLog = history,
            clockMillis = { 1_700_000_005_000L },
        )

        val handled = processor.handleIncomingRequest("+639631240966", "Check", subscriptionId = 2)
        assertTrue(handled)
        assertEquals(1, sms.sentMessages.size)
        assertEquals("6.6196473, 124.5972474", sms.sentMessages.first().second)
        assertEquals(2, sms.sentMessages.first().third)
        assertEquals(1, history.items.size)
        assertEquals(LocationDirection.SENT, history.items.first().direction)
        assertEquals("jers", history.items.first().contactName)
        assertEquals(100, history.items.first().accuracyMeters)
    }

    @Test
    fun `check command respects Google Maps link response format`() = runTest {
        val auth = FakeAuthStore(
            RecoveryConfig(
                whitelist = listOf(WhitelistedContact("09640839946", "Mashud TNT")),
                responseFormat = SmsResponseFormat.GOOGLE_MAPS_LINK,
            ),
        )
        val sms = FakeSmsDispatcher()
        val history = FakeHistoryLog()
        val fix = LocationFix(6.6196700, 124.5972500, 1_700_000_000_000L, 15f)

        val processor = RecoveryRequestProcessor(
            authStore = auth,
            validator = RecoveryRequestValidator(auth, FakeReplayStore()),
            locationResolver = LocationFallbackResolver(FakeStorage(), FakeLocationFetcher(fix)),
            smsDispatcher = sms,
            historyLog = history,
        )

        assertTrue(processor.handleIncomingRequest("+639640839946", "check"))
        assertEquals("https://www.google.com/maps/search/?api=1&query=6.6196700,124.5972500", sms.sentMessages.first().second)
    }
}
