package com.offlinesmstracking.sos.recovery

import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.RecoveryRequestValidator
import com.offlinesmstracking.sos.recovery.domain.RejectionReason
import com.offlinesmstracking.sos.recovery.domain.ValidationOutcome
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

    private val secret = ByteArray(32) { (it + 7).toByte() }
    private val pairedNumber = "+63 917-123-4567"

    private class FakeAuthStore(
        private var currentConfig: RecoveryConfig,
        private var secretBytes: ByteArray?,
    ) : RecoveryAuthStore {
        override fun getConfig(): RecoveryConfig = currentConfig
        override fun getPairingSecret(): ByteArray? = secretBytes
        override fun savePairing(pairedPhoneNumber: String, pairedDeviceLabel: String?, secret: ByteArray, pairedAtMillis: Long) {
            currentConfig = RecoveryConfig(true, pairedPhoneNumber, pairedDeviceLabel, pairedAtMillis, null)
            secretBytes = secret
        }
        override fun revoke(revokedAtMillis: Long) {
            currentConfig = RecoveryConfig(false, null, null, null, revokedAtMillis)
            secretBytes = null
        }
    }

    private class AtomicInMemoryReplayStore(
        private val persistedIds: MutableMap<String, Long> = mutableMapOf(),
        private var lastAcceptedAt: Long = 0L,
    ) : ReplayReservationStore {
        @Synchronized
        override fun tryReserve(
            requestId: String,
            nowMillis: Long,
            retentionMillis: Long,
            rateLimitCooldownMillis: Long,
        ): ReplayReservationResult {
            persistedIds.entries.removeIf { (_, ts) -> (nowMillis - ts) > retentionMillis }
            if (persistedIds.containsKey(requestId)) return ReplayReservationResult.DUPLICATE_REPLAY
            if (lastAcceptedAt > 0L && (nowMillis - lastAcceptedAt) < rateLimitCooldownMillis) {
                return ReplayReservationResult.RATE_LIMITED
            }
            persistedIds[requestId] = nowMillis
            lastAcceptedAt = nowMillis
            return ReplayReservationResult.RESERVED
        }
    }

    private fun enabledStore(): FakeAuthStore = FakeAuthStore(
        currentConfig = RecoveryConfig(enabled = true, pairedPhoneNumber = pairedNumber, pairedDeviceLabel = "Phone B", pairedAtMillis = 1L),
        secretBytes = secret,
    )

    @Test
    fun acceptsValidUnexpiredRequestFromPairedSender() {
        val nowSec = 1_796_536_050L
        val sms = RecoveryProtocol.createSignedRequest("req-ok", nowSec - 10L, secret)
        val validator = RecoveryRequestValidator(enabledStore(), AtomicInMemoryReplayStore(), clockMillis = { nowSec * 1_000L })

        val outcome = validator.validateAndReserve("+639171234567", sms)

        assertTrue(outcome is ValidationOutcome.Accepted)
        assertEquals("req-ok", (outcome as ValidationOutcome.Accepted).request.requestId)
    }

    @Test
    fun rejectsUnpairedTamperedExpiredAndRevokedRequests() {
        val nowSec = 1_796_536_500L
        val authStore = enabledStore()
        val validator = RecoveryRequestValidator(authStore, AtomicInMemoryReplayStore(), clockMillis = { nowSec * 1_000L })

        val validSms = RecoveryProtocol.createSignedRequest("req-1", nowSec - 5L, secret)
        val unpaired = validator.validateAndReserve("+639990000000", validSms)
        assertEquals(RejectionReason.UNPAIRED_SENDER, (unpaired as ValidationOutcome.Rejected).reason)

        val tampered = validator.validateAndReserve(pairedNumber, validSms.replace("req-1", "req-X"))
        assertEquals(RejectionReason.TAMPERED_AUTH, (tampered as ValidationOutcome.Rejected).reason)

        val expiredSms = RecoveryProtocol.createSignedRequest("req-old", nowSec - 301L, secret)
        val expired = validator.validateAndReserve(pairedNumber, expiredSms)
        assertEquals(RejectionReason.EXPIRED, (expired as ValidationOutcome.Rejected).reason)

        authStore.revoke(nowSec * 1_000L)
        val afterRevoke = validator.validateAndReserve(pairedNumber, validSms)
        assertEquals(RejectionReason.DISABLED_OR_REVOKED, (afterRevoke as ValidationOutcome.Rejected).reason)
    }

    @Test
    fun rejectsReplayAfterSimulatedRestartAndEnforcesRateLimit() {
        val nowSec = 1_796_536_500L
        val sharedPersistedIds = mutableMapOf<String, Long>()
        val store1 = AtomicInMemoryReplayStore(sharedPersistedIds)
        val sms1 = RecoveryProtocol.createSignedRequest("req-dup", nowSec - 5L, secret)
        val validator1 = RecoveryRequestValidator(enabledStore(), store1, clockMillis = { nowSec * 1_000L })

        assertTrue(validator1.validateAndReserve(pairedNumber, sms1) is ValidationOutcome.Accepted)

        // Simulate process restart with new validator reading same persisted replay store
        val store2 = AtomicInMemoryReplayStore(sharedPersistedIds, lastAcceptedAt = nowSec * 1_000L)
        val validator2 = RecoveryRequestValidator(enabledStore(), store2, clockMillis = { (nowSec + 10L) * 1_000L })
        val replay = validator2.validateAndReserve(pairedNumber, sms1)
        assertEquals(RejectionReason.REPLAY_DUPLICATE, (replay as ValidationOutcome.Rejected).reason)

        // Distinct request ID within 5-minute cooldown is rate-limited
        val sms2 = RecoveryProtocol.createSignedRequest("req-fast", nowSec + 5L, secret)
        val rateLimited = validator2.validateAndReserve(pairedNumber, sms2)
        assertEquals(RejectionReason.RATE_LIMITED, (rateLimited as ValidationOutcome.Rejected).reason)
    }

    @Test
    fun concurrentDuplicateRequestsAllowExactlyOneAcceptance() = runTest {
        val nowSec = 1_796_536_500L
        val sms = RecoveryProtocol.createSignedRequest("req-race", nowSec - 2L, secret)
        val validator = RecoveryRequestValidator(enabledStore(), AtomicInMemoryReplayStore(), clockMillis = { nowSec * 1_000L })

        val results = (1..8).map {
            async(Dispatchers.Default) {
                validator.validateAndReserve(pairedNumber, sms)
            }
        }.awaitAll()

        val acceptedCount = results.count { it is ValidationOutcome.Accepted }
        val rejectedCount = results.count { it is ValidationOutcome.Rejected && it.reason == RejectionReason.REPLAY_DUPLICATE }
        assertEquals(1, acceptedCount)
        assertEquals(7, rejectedCount)
    }
}
