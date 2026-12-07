package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

enum class ReplayReservationResult {
    RESERVED,
    DUPLICATE_REPLAY,
    RATE_LIMITED,
}

interface ReplayReservationStore {
    fun tryReserve(
        requestId: String,
        nowMillis: Long,
        retentionMillis: Long,
        rateLimitCooldownMillis: Long,
    ): ReplayReservationResult
}

/**
 * Atomic, process-restart-safe replay and rate-limit reservation store.
 * Uses synchronized lock + synchronous SharedPreferences.commit() so concurrent duplicates
 * or immediate process restarts cannot trigger a second reply.
 */
class RecoveryReplayStore(
    private val prefs: SharedPreferences,
) : ReplayReservationStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun tryReserve(
        requestId: String,
        nowMillis: Long,
        retentionMillis: Long,
        rateLimitCooldownMillis: Long,
    ): ReplayReservationResult {
        val seen = loadSeenIds().filterValues { seenAt -> (nowMillis - seenAt) <= retentionMillis }.toMutableMap()
        if (seen.containsKey(requestId)) {
            return ReplayReservationResult.DUPLICATE_REPLAY
        }

        val lastReplyAt = prefs.getLong(KEY_LAST_ACCEPTED_AT, 0L)
        if (lastReplyAt > 0L && (nowMillis - lastReplyAt) < rateLimitCooldownMillis) {
            return ReplayReservationResult.RATE_LIMITED
        }

        seen[requestId] = nowMillis
        val json = JSONObject()
        seen.forEach { (id, ts) -> json.put(id, ts) }
        prefs.edit()
            .putString(KEY_SEEN_IDS_JSON, json.toString())
            .putLong(KEY_LAST_ACCEPTED_AT, nowMillis)
            .commit()

        return ReplayReservationResult.RESERVED
    }

    private fun loadSeenIds(): Map<String, Long> {
        val raw = prefs.getString(KEY_SEEN_IDS_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.getLong(key))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val PREFS_NAME = "recovery_replay_prefs"
        private const val KEY_SEEN_IDS_JSON = "seen_request_ids"
        private const val KEY_LAST_ACCEPTED_AT = "last_accepted_at"
    }
}
