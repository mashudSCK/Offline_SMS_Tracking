package com.offlinesmstracking.sos

import com.offlinesmstracking.sos.domain.LocationFallbackResolver
import com.offlinesmstracking.sos.domain.LocationFetcher
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.domain.PrimarySosContact
import com.offlinesmstracking.sos.platform.SosStorage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationFallbackResolverTest {

    private class FakeStorage(
        private var savedFix: LocationFix? = null,
    ) : SosStorage {
        override fun getContact(): PrimarySosContact? = null
        override fun saveContact(contact: PrimarySosContact) = Unit
        override fun getLastKnownFix(): LocationFix? = savedFix
        override fun saveLastKnownFix(fix: LocationFix) {
            savedFix = fix
        }
    }

    private class FakeLocationFetcher(
        private val permissionGranted: Boolean,
        private val locationEnabled: Boolean,
        private val freshResult: LocationFix?,
    ) : LocationFetcher {
        var requestCount = 0
        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationEnabled(): Boolean = locationEnabled
        override suspend fun requestFreshFix(timeoutMillis: Long): LocationFix? {
            requestCount++
            return freshResult
        }
    }

    @Test
    fun returnsFreshFixAndPersistsItWhenWithinFreshnessThreshold() = runTest {
        val now = 1_000_000L
        val freshFix = LocationFix(14.5, 120.9, fixTimeMillis = now - 10_000L, accuracyMeters = 10f)
        val storage = FakeStorage()
        val fetcher = FakeLocationFetcher(permissionGranted = true, locationEnabled = true, freshResult = freshFix)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { now })

        val result = resolver.resolve()

        assertEquals(LocationResolution.Fresh(freshFix), result)
        assertEquals(freshFix, storage.getLastKnownFix())
    }

    @Test
    fun labelsStaleReturnedFixAsLastKnownWithOriginalTimestamp() = runTest {
        val now = 1_000_000L
        val staleFix = LocationFix(14.5, 120.9, fixTimeMillis = now - 120_000L, accuracyMeters = 20f)
        val storage = FakeStorage()
        val fetcher = FakeLocationFetcher(permissionGranted = true, locationEnabled = true, freshResult = staleFix)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { now })

        val result = resolver.resolve()

        assertEquals(LocationResolution.LastKnown(staleFix), result)
        assertEquals(staleFix.fixTimeMillis, (result as LocationResolution.LastKnown).fix.fixTimeMillis)
    }

    @Test
    fun fallsBackToSavedLastKnownFixOnTimeout() = runTest {
        val now = 1_000_000L
        val savedFix = LocationFix(14.5, 120.9, fixTimeMillis = 500_000L, accuracyMeters = 15f)
        val storage = FakeStorage(savedFix)
        val fetcher = FakeLocationFetcher(permissionGranted = true, locationEnabled = true, freshResult = null)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { now })

        val result = resolver.resolve()

        assertEquals(LocationResolution.LastKnown(savedFix), result)
        assertEquals(500_000L, (result as LocationResolution.LastKnown).fix.fixTimeMillis)
    }

    @Test
    fun skipsWaitAndUsesLastKnownWhenLocationDisabled() = runTest {
        val savedFix = LocationFix(14.5, 120.9, fixTimeMillis = 400_000L, accuracyMeters = 18f)
        val storage = FakeStorage(savedFix)
        val fetcher = FakeLocationFetcher(permissionGranted = true, locationEnabled = false, freshResult = null)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { 1_000_000L })

        val result = resolver.resolve()

        assertEquals(LocationResolution.LastKnown(savedFix), result)
        assertEquals(0, fetcher.requestCount)
    }

    @Test
    fun returnsUnavailableWhenPermissionDeniedEvenIfFixWasSaved() = runTest {
        val savedFix = LocationFix(14.5, 120.9, fixTimeMillis = 400_000L, accuracyMeters = 18f)
        val storage = FakeStorage(savedFix)
        val fetcher = FakeLocationFetcher(permissionGranted = false, locationEnabled = true, freshResult = null)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { 1_000_000L })

        val result = resolver.resolve()

        assertEquals(LocationResolution.Unavailable, result)
        assertEquals(0, fetcher.requestCount)
    }

    @Test
    fun returnsUnavailableWhenTimeoutAndNoSavedFix() = runTest {
        val storage = FakeStorage(null)
        val fetcher = FakeLocationFetcher(permissionGranted = true, locationEnabled = true, freshResult = null)
        val resolver = LocationFallbackResolver(storage, fetcher, clockMillis = { 1_000_000L })

        val result = resolver.resolve()

        assertEquals(LocationResolution.Unavailable, result)
    }
}
