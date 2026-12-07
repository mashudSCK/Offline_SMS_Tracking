package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import com.offlinesmstracking.sos.recovery.domain.HistoryStage
import com.offlinesmstracking.sos.recovery.domain.RecoveryHistoryEntry
import org.json.JSONArray
import org.json.JSONObject

interface RecoveryHistoryLog {
    fun append(entry: RecoveryHistoryEntry)
    fun getEntries(): List<RecoveryHistoryEntry>
    fun clear()
}

/**
 * Stores strictly redacted local request diagnostics:
 * timestamp, requestId, accepted, stage, reason, replyDispatched.
 * Never persists full phone numbers, precise coordinates, or pairing secrets.
 */
class RecoveryHistoryStore(
    private val prefs: SharedPreferences,
) : RecoveryHistoryLog {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun append(entry: RecoveryHistoryEntry) {
        val current = getEntries().toMutableList()
        current.add(0, entry)
        val trimmed = current.take(MAX_ENTRIES)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("ts", item.timestampMillis)
                    put("reqId", item.requestId ?: JSONObject.NULL)
                    put("accepted", item.accepted)
                    put("stage", item.stage.name)
                    put("reason", item.reason)
                    put("replyDispatched", item.replyDispatched)
                },
            )
        }
        prefs.edit().putString(KEY_HISTORY_JSON, array.toString()).commit()
    }

    @Synchronized
    override fun getEntries(): List<RecoveryHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val reqId = if (obj.isNull("reqId")) null else obj.optString("reqId").takeIf { it.isNotBlank() }
                    val stage = runCatching { HistoryStage.valueOf(obj.getString("stage")) }
                        .getOrDefault(HistoryStage.REJECTED)
                    add(
                        RecoveryHistoryEntry(
                            timestampMillis = obj.getLong("ts"),
                            requestId = reqId,
                            accepted = obj.getBoolean("accepted"),
                            stage = stage,
                            reason = obj.getString("reason"),
                            replyDispatched = obj.getBoolean("replyDispatched"),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    override fun clear() {
        prefs.edit().remove(KEY_HISTORY_JSON).commit()
    }

    companion object {
        private const val PREFS_NAME = "recovery_history_prefs"
        private const val KEY_HISTORY_JSON = "history_entries"
        private const val MAX_ENTRIES = 50
    }
}
