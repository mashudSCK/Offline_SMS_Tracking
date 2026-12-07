package com.offlinesmstracking.sos

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.domain.SosMessageFormatter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class SosMessageFormatterTest {

    private val manilaZone = ZoneOffset.ofHours(8)

    @Test
    fun formatsFreshFixWithAccuracyAndOriginalTimestamp() {
        val fixTime = Instant.parse("2026-12-04T13:00:00Z").toEpochMilli()
        val fix = LocationFix(
            latitude = 14.599512,
            longitude = 120.984222,
            fixTimeMillis = fixTime,
            accuracyMeters = 12.4f,
        )

        val body = SosMessageFormatter.formatSos(LocationResolution.Fresh(fix), manilaZone)

        assertTrue(body.startsWith("SOS:"))
        assertTrue(body.contains("I need help"))
        assertTrue(body.contains("14.59951, 120.98422"))
        assertTrue(body.contains("(±12m)"))
        assertTrue(body.contains("2026-12-04 21:00 +08:00"))
        assertFalse(body.contains("Last known"))
    }

    @Test
    fun omitsAccuracyCleanlyWhenMissingOrNonPositive() {
        val fixTime = Instant.parse("2026-12-04T13:00:00Z").toEpochMilli()
        val withoutAccuracy = LocationFix(14.59951, 120.98422, fixTime, null)
        val zeroAccuracy = LocationFix(14.59951, 120.98422, fixTime, 0f)

        val bodyNull = SosMessageFormatter.formatSos(LocationResolution.Fresh(withoutAccuracy), manilaZone)
        val bodyZero = SosMessageFormatter.formatSos(LocationResolution.Fresh(zeroAccuracy), manilaZone)

        assertFalse(bodyNull.contains("±"))
        assertFalse(bodyNull.contains("null"))
        assertFalse(bodyZero.contains("±"))
    }

    @Test
    fun formatsLastKnownWithOriginalFixTimestamp() {
        val originalFixTime = Instant.parse("2026-12-04T11:30:00Z").toEpochMilli()
        val savedFix = LocationFix(
            latitude = 14.59951,
            longitude = 120.98422,
            fixTimeMillis = originalFixTime,
            accuracyMeters = 15f,
        )

        val body = SosMessageFormatter.formatSos(LocationResolution.LastKnown(savedFix), manilaZone)

        assertTrue(body.startsWith("SOS:"))
        assertTrue(body.contains("I need help"))
        assertTrue(body.contains("Last known"))
        assertTrue(body.contains("14.59951, 120.98422"))
        assertTrue(body.contains("(±15m)"))
        assertTrue(body.contains("2026-12-04 19:30 +08:00"))
    }

    @Test
    fun formatsLocationUnavailableFallback() {
        val body = SosMessageFormatter.formatSos(LocationResolution.Unavailable, manilaZone)

        assertTrue(body.startsWith("SOS:"))
        assertTrue(body.contains("I need help"))
        assertTrue(body.contains("Location unavailable."))
    }

    @Test
    fun formatsClearlyLabeledTestMessage() {
        val body = SosMessageFormatter.formatTest()

        assertTrue(body.startsWith("TEST:"))
        assertTrue(body.contains("No emergency"))
        assertFalse(body.startsWith("SOS:"))
    }
}
