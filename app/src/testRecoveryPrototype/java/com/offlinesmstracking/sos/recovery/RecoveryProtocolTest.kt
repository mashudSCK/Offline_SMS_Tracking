package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.ReplyLocationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryProtocolTest {

    private val secret = ByteArray(32) { (it + 1).toByte() }
    private val wrongSecret = ByteArray(32) { (it + 99).toByte() }

    @Test
    fun formatsParsesAndVerifiesValidRequest() {
        val sms = RecoveryProtocol.createSignedRequest(
            requestId = "a1b2c3d4",
            createdAtEpochSec = 1_796_536_000L,
            secret = secret,
        )

        assertTrue("Expected single-segment SMS length <= 160, got ${sms.length}", sms.length <= 160)
        val parsed = RecoveryProtocol.parseRequest(sms)
        assertNotNull(parsed)
        assertEquals("a1b2c3d4", parsed!!.requestId)
        assertEquals(1_796_536_000L, parsed.createdAtEpochSec)
        assertTrue(RecoveryProtocol.verifyRequest(parsed, secret))
        assertFalse(RecoveryProtocol.verifyRequest(parsed, wrongSecret))
    }

    @Test
    fun rejectsTamperedRequestPayload() {
        val sms = RecoveryProtocol.createSignedRequest("req001", 1_796_536_000L, secret)
        val tampered = sms.replace("req001", "req002")
        val parsed = RecoveryProtocol.parseRequest(tampered)
        assertNotNull(parsed)
        assertFalse(RecoveryProtocol.verifyRequest(parsed!!, secret))
    }

    @Test
    fun ignoresOrdinarySmsMessages() {
        assertNull(RecoveryProtocol.parseRequest("Hey, are you home yet?"))
        assertNull(RecoveryProtocol.parseReply("SOS: I need help. Location unavailable."))
    }

    @Test
    fun formatsParsesAndVerifiesFreshLastKnownAndUnavailableReplies() {
        val fix = LocationFix(14.59951, 120.98422, fixTimeMillis = 1_796_536_012_000L, accuracyMeters = 12f)

        val freshSms = RecoveryProtocol.createSignedReply("req1", ReplyLocationState.FRESH, fix, secret)
        val freshReply = RecoveryProtocol.parseReply(freshSms)
        assertNotNull(freshReply)
        assertTrue(RecoveryProtocol.verifyReply(freshReply!!, secret))
        assertEquals(ReplyLocationState.FRESH, freshReply.locationState)
        assertEquals(1_796_536_012_000L, freshReply.fix?.fixTimeMillis)
        assertTrue(freshSms.length <= 160)

        val lastSms = RecoveryProtocol.createSignedReply("req2", ReplyLocationState.LAST_KNOWN, fix, secret)
        val lastReply = RecoveryProtocol.parseReply(lastSms)
        assertNotNull(lastReply)
        assertTrue(RecoveryProtocol.verifyReply(lastReply!!, secret))
        assertEquals(ReplyLocationState.LAST_KNOWN, lastReply.locationState)
        assertEquals(1_796_536_012_000L, lastReply.fix?.fixTimeMillis)

        val unavailSms = RecoveryProtocol.createSignedReply("req3", ReplyLocationState.UNAVAILABLE, null, secret)
        val unavailReply = RecoveryProtocol.parseReply(unavailSms)
        assertNotNull(unavailReply)
        assertTrue(RecoveryProtocol.verifyReply(unavailReply!!, secret))
        assertEquals(ReplyLocationState.UNAVAILABLE, unavailReply.locationState)
        assertNull(unavailReply.fix)

        // Tampered reply fails authentication
        val tamperedReply = RecoveryProtocol.parseReply(freshSms.replace("14.59951", "15.00000"))
        assertNotNull(tamperedReply)
        assertFalse(RecoveryProtocol.verifyReply(tamperedReply!!, secret))
    }
}
