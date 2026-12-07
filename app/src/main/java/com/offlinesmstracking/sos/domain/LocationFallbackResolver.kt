package com.offlinesmstracking.sos.domain

import com.offlinesmstracking.sos.platform.SosStorage
import kotlinx.coroutines.withTimeoutOrNull

interface LocationFetcher {
    fun hasLocationPermission(): Boolean
    fun isLocationEnabled(): Boolean
    suspend fun requestFreshFix(timeoutMillis: Long): LocationFix?
}

class LocationFallbackResolver(
    private val storage: SosStorage,
    private val fetcher: LocationFetcher,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val freshnessThresholdMillis: Long = DEFAULT_FRESHNESS_THRESHOLD_MILLIS,
) {

    suspend fun resolve(timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS): LocationResolution {
        if (!fetcher.hasLocationPermission()) {
            return LocationResolution.Unavailable
        }

        if (fetcher.isLocationEnabled()) {
            val candidate = withTimeoutOrNull(timeoutMillis) {
                fetcher.requestFreshFix(timeoutMillis)
            }
            if (candidate != null) {
                storage.saveLastKnownFix(candidate)
                val ageMillis = clockMillis() - candidate.fixTimeMillis
                return if (ageMillis <= freshnessThresholdMillis) {
                    LocationResolution.Fresh(candidate)
                } else {
                    LocationResolution.LastKnown(candidate)
                }
            }
        }

        val savedFix = storage.getLastKnownFix()
        return if (savedFix != null) {
            LocationResolution.LastKnown(savedFix)
        } else {
            LocationResolution.Unavailable
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS: Long = 8_000L
        const val DEFAULT_FRESHNESS_THRESHOLD_MILLIS: Long = 60_000L
    }
}
