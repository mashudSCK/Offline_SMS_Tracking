package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

enum class ReplayReservationResult {
    RESERVED,
    RATE_LIMITED,
}

interface ReplayReservationStore {
    fun tryReserveSender(
        senderKey: String,
        nowMillis: Long,
        rateLimitCooldownMillis: Long,
    ): ReplayReservationResult
}

/**
 * Atomic, process-restart-safe per-sender rate-limit reservation store.
 * Uses synchronized lock + synchronous SharedPreferences.commit() so concurrent duplicate
 * SMS deliveries or immediate process restarts cannot trigger duplicate replies.
 */
class RecoveryReplayStore(
    private val prefs: SharedPreferences,
) : ReplayReservationStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun tryReserveSender(
        senderKey: String,
        nowMillis: Long,
        rateLimitCooldownMillis: Long,
    ): ReplayReservationResult {
        val map = loadTimestamps()
            .filterValues { ts -> (nowMillis - ts) < rateLimitCooldownMillis }
            .toMutableMap()

        val lastSent = map[senderKey]
        if (lastSent != null && (nowMillis - lastSent) < rateLimitCooldownMillis) {
            return ReplayReservationResult.RATE_LIMITED
        }

        map[senderKey] = nowMillis
        val json = JSONObject()
        map.forEach { (key, ts) -> json.put(key, ts) }
        prefs.edit().putString(KEY_SENDER_TIMESTAMPS, json.toString()).commit()
        return ReplayReservationResult.RESERVED
    }

    private fun loadTimestamps(): Map<String, Long> {
        val raw = prefs.getString(KEY_SENDER_TIMESTAMPS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.getLong(k))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val PREFS_NAME = "recovery_replay_prefs"
        private const val KEY_SENDER_TIMESTAMPS = "sender_last_reply_ms"
    }
}
