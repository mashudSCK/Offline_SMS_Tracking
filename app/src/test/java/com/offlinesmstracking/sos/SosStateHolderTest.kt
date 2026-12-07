package com.offlinesmstracking.sos

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.MessageKind
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.domain.SosStateHolder
import com.offlinesmstracking.sos.domain.SosStatus
import com.offlinesmstracking.sos.platform.SmsComposerHandoff
import com.offlinesmstracking.sos.platform.SmsDispatcher
import com.offlinesmstracking.sos.platform.SosStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SosStateHolderTest {

    private class FakeStorage(
        private var contact: PrimarySosContact? = null,
        private var savedFix: LocationFix? = null,
    ) : SosStorage {
        override fun getContact(): PrimarySosContact? = contact
        override fun saveContact(contact: PrimarySosContact) { this.contact = contact }
        override fun getLastKnownFix(): LocationFix? = savedFix
        override fun saveLastKnownFix(fix: LocationFix) { this.savedFix = fix }
    }

    private class FakeSmsDispatcher(
        private val permissionGranted: Boolean = true,
        private val shouldSucceed: Boolean = true,
    ) : SmsDispatcher {
        val sent = mutableListOf<Pair<String, String>>()
        override fun hasSendSmsPermission(): Boolean = permissionGranted
        override fun sendTextSms(destinationAddress: String, message: String, subscriptionId: Int?): Boolean {
            if (!permissionGranted) return false
            sent.add(destinationAddress to message)
            return shouldSucceed
        }
    }

    private class FakeComposer(
        private val shouldSucceed: Boolean = true,
    ) : SmsComposerHandoff {
        val opened = mutableListOf<Pair<String, String>>()
        override fun openComposer(recipient: String, body: String): Boolean {
            opened.add(recipient to body)
            return shouldSucceed
        }
    }

    private class ControllableLocationFetcher(
        private val permissionGranted: Boolean = true,
        private val locationEnabled: Boolean = true,
        private val deferred: CompletableDeferred<LocationFix?> = CompletableDeferred(null),
    ) : LocationFetcher {
        var wasCancelled = false
        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationEnabled(): Boolean = locationEnabled
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? {
            return try {
                deferred.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                wasCancelled = true
                throw e
            }
        }
    }

    @Test
    fun savesValidContactAndRejectsInvalidWithoutOverwriting() = runTest {
        val storage = FakeStorage()
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, ControllableLocationFetcher()),
            smsDispatcher = FakeSmsDispatcher(),
            smsComposer = FakeComposer(),
            zoneId = ZoneOffset.UTC,
        )

        assertNull(holder.uiState.value.savedContact)

        holder.saveContact("+63 917-123-4567", "Mom")
        assertEquals("+63 917-123-4567", holder.uiState.value.savedContact?.phoneNumber)
        assertNull(holder.uiState.value.contactError)

        holder.saveContact("---", null)
        assertNotNull(holder.uiState.value.contactError)
        assertEquals("+63 917-123-4567", holder.uiState.value.savedContact?.phoneNumber)
    }

    @Test
    fun sendsTestMessageAutomaticallyWhenSendSmsGranted() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val dispatcher = FakeSmsDispatcher(permissionGranted = true, shouldSucceed = true)
        val composer = FakeComposer(shouldSucceed = true)
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, ControllableLocationFetcher()),
            smsDispatcher = dispatcher,
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.prepareTestMessage()

        assertEquals(1, dispatcher.sent.size)
        assertEquals(0, composer.opened.size)
        assertTrue(dispatcher.sent.first().second.startsWith("TEST:"))
        val status = holder.uiState.value.status
        assertTrue(status is SosStatus.SmsSent)
        assertEquals(MessageKind.TEST, (status as SosStatus.SmsSent).message.kind)
    }

    @Test
    fun fallsBackToComposerWhenSendSmsDeniedAndCopyCardWhenComposerUnavailable() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val deniedDispatcher = FakeSmsDispatcher(permissionGranted = false)
        val workingComposer = FakeComposer(shouldSucceed = true)
        val holderFallbackComposer = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, ControllableLocationFetcher()),
            smsDispatcher = deniedDispatcher,
            smsComposer = workingComposer,
            zoneId = ZoneOffset.UTC,
        )

        holderFallbackComposer.prepareTestMessage()
        assertEquals(0, deniedDispatcher.sent.size)
        assertEquals(1, workingComposer.opened.size)
        assertTrue(holderFallbackComposer.uiState.value.status is SosStatus.MessagePrepared)

        val brokenComposer = FakeComposer(shouldSucceed = false)
        val holderCopyCard = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, ControllableLocationFetcher()),
            smsDispatcher = deniedDispatcher,
            smsComposer = brokenComposer,
            zoneId = ZoneOffset.UTC,
        )
        holderCopyCard.prepareTestMessage()
        assertTrue(holderCopyCard.uiState.value.status is SosStatus.ComposerUnavailable)
    }

    @Test
    fun singleUseCountdownSendsSosAutomaticallyOnceEvenWithRepeatedTriggers() = runTest {
        val fix = LocationFix(14.59951, 120.98422, fixTimeMillis = 1_000_000L, accuracyMeters = 10f)
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val dispatcher = FakeSmsDispatcher(permissionGranted = true, shouldSucceed = true)
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher(deferred = CompletableDeferred(fix))
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher, clockMillis = { 1_005_000L }),
            smsDispatcher = dispatcher,
            smsComposer = composer,
            clockMillis = { 1_005_000L },
            zoneId = ZoneOffset.UTC,
        )

        holder.startSos()
        advanceTimeBy(1_000L)
        holder.startSos()
        advanceUntilIdle()

        assertEquals(1, dispatcher.sent.size)
        assertEquals(0, composer.opened.size)
        assertTrue(dispatcher.sent.first().second.startsWith("SOS:"))
        assertTrue(holder.uiState.value.status is SosStatus.SmsSent)
    }

    @Test
    fun cancelDuringCountdownCancelsLocationAndSendsZeroMessages() = runTest {
        val pendingFix = CompletableDeferred<LocationFix?>()
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val dispatcher = FakeSmsDispatcher(permissionGranted = true, shouldSucceed = true)
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher(deferred = pendingFix)
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsDispatcher = dispatcher,
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.startSos()
        advanceTimeBy(2_000L)
        holder.cancelSos()
        advanceUntilIdle()

        assertEquals(0, dispatcher.sent.size)
        assertEquals(0, composer.opened.size)
        assertTrue(fetcher.wasCancelled)
        assertEquals(SosStatus.Cancelled, holder.uiState.value.status)
    }

    @Test
    fun accessibleConfirmationStartsCancellableCountdown() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val dispatcher = FakeSmsDispatcher()
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, ControllableLocationFetcher()),
            smsDispatcher = dispatcher,
            smsComposer = FakeComposer(),
            zoneId = ZoneOffset.UTC,
        )

        holder.openAccessibleConfirm()
        assertEquals(SosStatus.ConfirmingAccessible, holder.uiState.value.status)

        holder.confirmAccessibleSos()
        advanceTimeBy(1_000L)
        assertTrue(holder.uiState.value.status is SosStatus.CountingDown)

        holder.cancelSos()
        advanceUntilIdle()
        assertEquals(0, dispatcher.sent.size)
        assertEquals(SosStatus.Cancelled, holder.uiState.value.status)
    }
}
