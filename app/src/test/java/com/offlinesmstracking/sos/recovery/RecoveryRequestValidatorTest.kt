package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.RejectionReason
import com.offlinesmstracking.sos.recovery.domain.ValidationOutcome
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import com.offlinesmstracking.sos.recovery.platform.RecoveryAuthStore
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationResult
import com.offlinesmstracking.sos.recovery.platform.ReplayReservationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryRequestValidatorTest {

    private class FakeAuthStore(
        private var currentConfig: RecoveryConfig,
        private var pinValue: String?,
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = currentConfig
        override fun getPin(): String? = pinValue
        override fun setEnabled(enabled: Boolean, nowMillis: Long) {
            currentConfig = currentConfig.copy(enabled = enabled, updatedAtMillis = nowMillis)
        }
        override fun savePin(pin: String, nowMillis: Long) {
            pinValue = pin
            currentConfig = currentConfig.copy(hasPin = true, updatedAtMillis = nowMillis)
        }
        override fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long) {
            currentConfig = currentConfig.copy(whitelist = currentConfig.whitelist + contact)
        }
        override fun removeWhitelistContact(phoneNumber: String, nowMillis: Long) {
            currentConfig = currentConfig.copy(whitelist = currentConfig.whitelist.filterNot { it.phoneNumber == phoneNumber })
        }
        override fun disableAndClearAll(nowMillis: Long) {
            pinValue = null
            currentConfig = RecoveryConfig(enabled = false, whitelist = emptyList(), hasPin = false, updatedAtMillis = nowMillis)
        }
    }

    private class AtomicReplayStore : ReplayReservationStore {
        private val timestamps = mutableMapOf<String, Long>()
        @Synchronized
        override fun tryReserveSender(
            senderKey: String,
            nowMillis: Long,
            rateLimitCooldownMillis: Long,
        ): ReplayReservationResult {
            val prev = timestamps[senderKey]
            if (prev != null && (nowMillis - prev) < rateLimitCooldownMillis) {
                return ReplayReservationResult.RATE_LIMITED
            }
            timestamps[senderKey] = nowMillis
            return ReplayReservationResult.RESERVED
        }
    }

    private fun configuredStore(): FakeAuthStore = FakeAuthStore(
        currentConfig = RecoveryConfig(
            enabled = true,
            whitelist = listOf(
                WhitelistedContact("+63 917-111-2222", "Mom"),
                WhitelistedContact("09183334444", "Backup"),
            ),
            hasPin = true,
            updatedAtMillis = 1L,
        ),
        pinValue = "9876",
    )

    @Test
    fun acceptsAnyWhitelistedNumberWithCorrectPin() {
        val validator = RecoveryRequestValidator(configuredStore(), AtomicReplayStore(), clockMillis = { 100_000L })

        val r1 = validator.validateAndReserve("09171112222", "LOCATE 9876")
        val r2 = validator.validateAndReserve("+639183334444", "locate 9876")

        assertTrue(r1 is ValidationOutcome.Accepted)
        assertTrue(r2 is ValidationOutcome.Accepted)
    }

    @Test
    fun rejectsNonWhitelistedWrongPinAndDisabledState() {
        val store = configuredStore()
        val validator = RecoveryRequestValidator(store, AtomicReplayStore(), clockMillis = { 100_000L })

        val nonWhitelisted = validator.validateAndReserve("+639990000000", "LOCATE 9876")
        assertEquals(RejectionReason.NOT_WHITELISTED, (nonWhitelisted as ValidationOutcome.Rejected).reason)

        val wrongPin = validator.validateAndReserve("+639171112222", "LOCATE 0000")
        assertEquals(RejectionReason.INVALID_PIN, (wrongPin as ValidationOutcome.Rejected).reason)

        store.disableAndClearAll(101_000L)
        val disabled = validator.validateAndReserve("+639171112222", "LOCATE 9876")
        assertEquals(RejectionReason.DISABLED_OR_NO_PIN, (disabled as ValidationOutcome.Rejected).reason)
    }

    @Test
    fun enforcesRateLimitAndAllowsOnlyOneConcurrentDuplicate() = runTest {
        val validator = RecoveryRequestValidator(
            authStore = configuredStore(),
            replayStore = AtomicReplayStore(),
            clockMillis = { 500_000L },
        )

        val outcomes = (1..8).map {
            async(Dispatchers.Default) {
                validator.validateAndReserve("+639171112222", "LOCATE 9876")
            }
        }.awaitAll()

        assertEquals(1, outcomes.count { it is ValidationOutcome.Accepted })
        assertEquals(7, outcomes.count { it is ValidationOutcome.Rejected && it.reason == RejectionReason.RATE_LIMITED })
    }
}
