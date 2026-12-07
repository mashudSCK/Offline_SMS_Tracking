package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryProtocolTest {

    @Test
    fun `isCheckCommand accepts case-insensitive check with whitespace`() {
        assertTrue(RecoveryProtocol.isCheckCommand("check"))
        assertTrue(RecoveryProtocol.isCheckCommand("Check"))
        assertTrue(RecoveryProtocol.isCheckCommand("  CHECK  "))
        assertFalse(RecoveryProtocol.isCheckCommand("check now"))
        assertFalse(RecoveryProtocol.isCheckCommand("hello"))
        assertFalse(RecoveryProtocol.isCheckCommand(""))
    }

    @Test
    fun `formatReply outputs raw lat lng matching reference SMS thread`() {
        val fix = LocationFix(
            latitude = 6.6196644,
            longitude = 124.5972584,
            fixTimeMillis = 1_700_000_000_000L,
            accuracyMeters = 12f,
        )
        val rawReply = RecoveryProtocol.formatReply(
            LocationResolution.Fresh(fix),
            SmsResponseFormat.RAW_GPS,
        )
        assertEquals("6.6196644, 124.5972584", rawReply)

        val mapsReply = RecoveryProtocol.formatReply(
            LocationResolution.Fresh(fix),
            SmsResponseFormat.GOOGLE_MAPS_LINK,
        )
        assertEquals("https://www.google.com/maps/search/?api=1&query=6.6196644,124.5972584", mapsReply)
    }

    @Test
    fun `formatReply returns fallback when location is unavailable`() {
        val reply = RecoveryProtocol.formatReply(
            LocationResolution.Unavailable,
            SmsResponseFormat.RAW_GPS,
        )
        assertEquals("Location unavailable.", reply)
    }

    @Test
    fun `parseCoordinates parses raw coordinates and Google Maps links`() {
        val raw = RecoveryProtocol.parseCoordinates("6.6196608, 124.5972662")
        assertNotNull(raw)
        assertEquals(6.6196608, raw!!.latitude, 0.0000001)
        assertEquals(124.5972662, raw.longitude, 0.0000001)

        val prefixed = RecoveryProtocol.parseCoordinates("GPS TRACKER: 6.61967, 124.59725")
        assertNotNull(prefixed)
        assertEquals(6.61967, prefixed!!.latitude, 0.00001)
        assertEquals(124.59725, prefixed.longitude, 0.00001)

        val mapsLink = RecoveryProtocol.parseCoordinates("https://maps.google.com/?q=6.6196608,124.5972662")
        assertNotNull(mapsLink)
        assertEquals(6.6196608, mapsLink!!.latitude, 0.0000001)
        assertEquals(124.5972662, mapsLink.longitude, 0.0000001)

        val refMapsLink = RecoveryProtocol.parseCoordinates("https://www.google.com/maps/search/?api=1&query=6.6196608,124.5972662")
        assertNotNull(refMapsLink)
        assertEquals(6.6196608, refMapsLink!!.latitude, 0.0000001)
        assertEquals(124.5972662, refMapsLink.longitude, 0.0000001)

        assertNull(RecoveryProtocol.parseCoordinates("Check"))
        assertNull(RecoveryProtocol.parseCoordinates("99.12345, 200.12345"))
    }

    @Test
    fun `numbersMatch matches local PH and E164 formats`() {
        assertTrue(RecoveryProtocol.numbersMatch("09640839946", "+639640839946"))
        assertTrue(RecoveryProtocol.numbersMatch("+63 964 083 9946", "0964-083-9946"))
        assertFalse(RecoveryProtocol.numbersMatch("09640839946", "09631240966"))
    }
}
