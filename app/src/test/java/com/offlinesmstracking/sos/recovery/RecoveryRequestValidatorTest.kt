package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.RejectionReason
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import com.offlinesmstracking.sos.recovery.domain.ValidationOutcome
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryRequestValidatorTest {

    private class FakeAuthStore(
        private var config: RecoveryConfig = RecoveryConfig(),
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = config
        override fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long) {
            config = config.copy(whitelist = config.whitelist + contact, updatedAtMillis = nowMillis)
        }
        override fun removeWhitelistContact(phoneNumber: String, nowMillis: Long) {
            config = config.copy(
                whitelist = config.whitelist.filterNot { RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber) },
                updatedAtMillis = nowMillis,
            )
        }
        override fun setResponseFormat(format: SmsResponseFormat, nowMillis: Long) {
            config = config.copy(responseFormat = format, updatedAtMillis = nowMillis)
        }
        override fun findContactByNumber(phoneNumber: String): WhitelistedContact? {
            return config.whitelist.firstOrNull { RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber) }
        }
    }

    private class FakeReplayStore : ReplayReservationStore {
        private val lastSent = mutableMapOf<String, Long>()
        override fun tryReserveSender(
            senderKey: String,
            nowMillis: Long,
            rateLimitCooldownMillis: Long,
        ): ReplayReservationResult {
            val prev = lastSent[senderKey]
            if (prev != null && (nowMillis - prev) < rateLimitCooldownMillis) {
                return ReplayReservationResult.RATE_LIMITED
            }
            lastSent[senderKey] = nowMillis
            return ReplayReservationResult.RESERVED
        }
    }

    @Test
    fun `rejects non-check SMS`() {
        val auth = FakeAuthStore(
            RecoveryConfig(whitelist = listOf(WhitelistedContact("09640839946", "Mashud TNT"))),
        )
        val validator = RecoveryRequestValidator(auth, FakeReplayStore())
        val outcome = validator.validateAndReserve("+639640839946", "Kasulod na kamo?")
        assertEquals(ValidationOutcome.Rejected(RejectionReason.NOT_CHECK_COMMAND), outcome)
    }

    @Test
    fun `rejects check from non-whitelisted sender`() {
        val auth = FakeAuthStore(
            RecoveryConfig(whitelist = listOf(WhitelistedContact("09640839946", "Mashud TNT"))),
        )
        val validator = RecoveryRequestValidator(auth, FakeReplayStore())
        val outcome = validator.validateAndReserve("+639999999999", "Check")
        assertEquals(ValidationOutcome.Rejected(RejectionReason.NOT_WHITELISTED), outcome)
    }

    @Test
    fun `accepts check from whitelisted sender and enforces rate limit`() {
        var now = 100_000L
        val auth = FakeAuthStore(
            RecoveryConfig(whitelist = listOf(WhitelistedContact("09640839946", "Mashud TNT"))),
        )
        val validator = RecoveryRequestValidator(
            authStore = auth,
            replayStore = FakeReplayStore(),
            clockMillis = { now },
            rateLimitCooldownMillis = 15_000L,
        )

        val first = validator.validateAndReserve("+639640839946", "Check")
        assertTrue(first is ValidationOutcome.Accepted)
        assertEquals("Mashud TNT", (first as ValidationOutcome.Accepted).contactName)

        now += 5_000L
        val second = validator.validateAndReserve("+639640839946", "check")
        assertEquals(ValidationOutcome.Rejected(RejectionReason.RATE_LIMITED), second)

        now += 15_000L
        val third = validator.validateAndReserve("+639640839946", "CHECK")
        assertTrue(third is ValidationOutcome.Accepted)
    }
}
