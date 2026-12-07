package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.LocationResolution
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.ReplyLocationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class RecoveryProtocolTest {

    private val manilaZone = ZoneOffset.ofHours(8)

    @Test
    fun parsesLocateCommandCaseInsensitivelyAndIgnoresOrdinarySms() {
        assertEquals("4829", RecoveryProtocol.parseLocateCommand("LOCATE 4829")?.pin)
        assertEquals("mySecret99", RecoveryProtocol.parseLocateCommand("  locate   mySecret99  ")?.pin)
        assertNull(RecoveryProtocol.parseLocateCommand("LOCATE"))
        assertNull(RecoveryProtocol.parseLocateCommand("LOCATE   "))
        assertNull(RecoveryProtocol.parseLocateCommand("Where are you?"))
    }

    @Test
    fun formatsAndParsesHumanReadableRepliesForAllThreeOutcomes() {
        val fixTime = Instant.parse("2026-12-07T02:45:00Z").toEpochMilli()
        val fix = LocationFix(14.59951, 120.98422, fixTimeMillis = fixTime, accuracyMeters = 12f)

        val freshText = RecoveryProtocol.formatReply(LocationResolution.Fresh(fix), manilaZone)
        assertTrue(freshText.startsWith("FINDMYPHONE: Location: 14.59951, 120.98422 (±12m) at 2026-12-07 10:45 +08:00"))
        assertEquals(ReplyLocationState.FRESH, RecoveryProtocol.parseReply(freshText)?.state)

        val lastText = RecoveryProtocol.formatReply(LocationResolution.LastKnown(fix), manilaZone)
        assertTrue(lastText.contains("Last known location:"))
        assertTrue(lastText.contains("2026-12-07 10:45 +08:00"))
        assertEquals(ReplyLocationState.LAST_KNOWN, RecoveryProtocol.parseReply(lastText)?.state)

        val unavailText = RecoveryProtocol.formatReply(LocationResolution.Unavailable, manilaZone)
        assertEquals("FINDMYPHONE: Location unavailable.", unavailText)
        assertEquals(ReplyLocationState.UNAVAILABLE, RecoveryProtocol.parseReply(unavailText)?.state)

        assertNotNull(RecoveryProtocol.parseReply(freshText))
        assertNull(RecoveryProtocol.parseReply("SOS: I need help. Location unavailable."))
    }
}
