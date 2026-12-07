package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import com.offlinesmstracking.sos.recovery.domain.LocationDirection
import com.offlinesmstracking.sos.recovery.domain.LocationHistoryEntry
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import org.json.JSONArray
import org.json.JSONObject

interface LocationHistoryLog {
    fun append(entry: LocationHistoryEntry)
    fun getEntries(): List<LocationHistoryEntry>
    fun getLatestForContact(
        phoneNumber: String,
        direction: LocationDirection? = LocationDirection.RECEIVED,
    ): LocationHistoryEntry?
    fun clear()
}

class RecoveryHistoryStore(
    private val prefs: SharedPreferences,
) : LocationHistoryLog {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun append(entry: LocationHistoryEntry) {
        val current = getEntries().toMutableList()
        current.add(0, entry)
        val trimmed = current.take(MAX_ENTRIES)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("phone", item.phoneNumber)
                    put("name", item.contactName ?: JSONObject.NULL)
                    put("dir", item.direction.name)
                    put("lat", item.latitude)
                    put("lng", item.longitude)
                    put("acc", item.accuracyMeters)
                    put("ts", item.timestampMillis)
                },
            )
        }
        prefs.edit().putString(KEY_HISTORY_JSON, array.toString()).commit()
    }

    @Synchronized
    override fun getEntries(): List<LocationHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    if (!obj.has("lat") || !obj.has("lng")) continue
                    val dir = runCatching { LocationDirection.valueOf(obj.getString("dir")) }
                        .getOrDefault(LocationDirection.RECEIVED)
                    val name = if (obj.isNull("name")) null else obj.optString("name").takeIf { it.isNotBlank() }
                    add(
                        LocationHistoryEntry(
                            id = obj.optString("id").ifBlank { "${obj.optLong("ts")}_$i" },
                            phoneNumber = obj.optString("phone"),
                            contactName = name,
                            direction = dir,
                            latitude = obj.getDouble("lat"),
                            longitude = obj.getDouble("lng"),
                            accuracyMeters = obj.optInt("acc", 0),
                            timestampMillis = obj.getLong("ts"),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    override fun getLatestForContact(
        phoneNumber: String,
        direction: LocationDirection?,
    ): LocationHistoryEntry? {
        return getEntries().firstOrNull { entry ->
            RecoveryProtocol.numbersMatch(entry.phoneNumber, phoneNumber) &&
                (direction == null || entry.direction == direction)
        }
    }

    @Synchronized
    override fun clear() {
        prefs.edit().remove(KEY_HISTORY_JSON).commit()
    }

    companion object {
        private const val PREFS_NAME = "location_history_prefs"
        private const val KEY_HISTORY_JSON = "location_history_entries"
        private const val MAX_ENTRIES = 200
    }
}
