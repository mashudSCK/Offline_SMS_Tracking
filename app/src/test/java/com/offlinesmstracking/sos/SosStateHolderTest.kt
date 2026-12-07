package com.offlinesmstracking.sos

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.MessageKind
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.domain.SosStateHolder
import com.offlinesmstracking.sos.domain.SosStatus
import com.offlinesmstracking.sos.platform.SmsComposerHandoff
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
        override fun saveContact(contact: PrimarySosContact) {
            this.contact = contact
        }
        override fun getLastKnownFix(): LocationFix? = savedFix
        override fun saveLastKnownFix(fix: LocationFix) {
            this.savedFix = fix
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
        var started = false
        var wasCancelled = false
        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationEnabled(): Boolean = locationEnabled
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? {
            started = true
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
        val composer = FakeComposer()
        val fetcher = ControllableLocationFetcher()
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsComposer = composer,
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
    fun prepareTestMessageUsesSameComposerAndReportsPrepared() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher()
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.prepareTestMessage()

        assertEquals(
            "Expected 1 composer open, status=${holder.uiState.value.status}",
            1,
            composer.opened.size,
        )
        assertEquals("+63 917-123-4567", composer.opened.first().first)
        assertTrue(composer.opened.first().second.startsWith("TEST:"))
        val status = holder.uiState.value.status
        assertTrue(status is SosStatus.MessagePrepared)
        assertEquals(MessageKind.TEST, (status as SosStatus.MessagePrepared).message.kind)
        assertTrue(status.deliveryStatusUnknown)
    }

    @Test
    fun singleUseCountdownOpensComposerOnceEvenWithRepeatedTriggers() = runTest {
        val fix = LocationFix(14.59951, 120.98422, fixTimeMillis = 1_000_000L, accuracyMeters = 10f)
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher(deferred = CompletableDeferred(fix))
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher, clockMillis = { 1_005_000L }),
            smsComposer = composer,
            clockMillis = { 1_005_000L },
            zoneId = ZoneOffset.UTC,
        )

        holder.startSos()
        advanceTimeBy(1_000L)
        // Repeated trigger during active countdown must be ignored
        holder.startSos()
        advanceUntilIdle()

        assertEquals(
            "Expected 1 composer open, status=${holder.uiState.value.status}",
            1,
            composer.opened.size,
        )
        assertTrue(composer.opened.first().second.startsWith("SOS:"))
        assertTrue(holder.uiState.value.status is SosStatus.MessagePrepared)
    }

    @Test
    fun cancelDuringCountdownCancelsLocationAndOpensZeroDrafts() = runTest {
        val pendingFix = CompletableDeferred<LocationFix?>()
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher(deferred = pendingFix)
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.startSos()
        advanceTimeBy(2_000L)
        holder.cancelSos()
        advanceUntilIdle()

        assertEquals(0, composer.opened.size)
        assertTrue(
            "Expected fetcher cancelled, status=${holder.uiState.value.status}, started=${fetcher.started}",
            fetcher.wasCancelled,
        )
        assertEquals(SosStatus.Cancelled, holder.uiState.value.status)
    }

    @Test
    fun accessibleConfirmationStartsCancellableCountdown() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val composer = FakeComposer(shouldSucceed = true)
        val fetcher = ControllableLocationFetcher(deferred = CompletableDeferred(null))
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.openAccessibleConfirm()
        assertEquals(SosStatus.ConfirmingAccessible, holder.uiState.value.status)

        holder.confirmAccessibleSos()
        advanceTimeBy(1_000L)
        assertTrue(holder.uiState.value.status is SosStatus.CountingDown)

        holder.cancelSos()
        advanceUntilIdle()
        assertEquals(0, composer.opened.size)
        assertEquals(SosStatus.Cancelled, holder.uiState.value.status)
    }

    @Test
    fun missingComposerShowsCopyableFallback() = runTest {
        val storage = FakeStorage(PrimarySosContact("+63 917-123-4567", null, 1L))
        val composer = FakeComposer(shouldSucceed = false)
        val fetcher = ControllableLocationFetcher(deferred = CompletableDeferred(null))
        val holder = SosStateHolder(
            scope = this,
            storage = storage,
            locationResolver = LocationFallbackResolver(storage, fetcher),
            smsComposer = composer,
            zoneId = ZoneOffset.UTC,
        )

        holder.prepareTestMessage()

        val status = holder.uiState.value.status
        assertTrue(status is SosStatus.ComposerUnavailable)
        assertEquals("+63 917-123-4567", (status as SosStatus.ComposerUnavailable).recipient)
        assertTrue(status.body.startsWith("TEST:"))
    }
}
