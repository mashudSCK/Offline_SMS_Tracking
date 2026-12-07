package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.SmsResponseFormat
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import org.json.JSONArray
import org.json.JSONObject

interface RecoveryAuthStore {
    fun getConfig(): RecoveryConfig
    fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long)
    fun removeWhitelistContact(phoneNumber: String, nowMillis: Long)
    fun setResponseFormat(format: SmsResponseFormat, nowMillis: Long)
    fun findContactByNumber(phoneNumber: String): WhitelistedContact?
}

class RecoveryKeystoreStore(
    private val prefs: SharedPreferences,
) : RecoveryAuthStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun getConfig(): RecoveryConfig {
        val formatName = prefs.getString(KEY_RESPONSE_FORMAT, SmsResponseFormat.RAW_GPS.name)
        val format = runCatching {
            SmsResponseFormat.valueOf(formatName ?: SmsResponseFormat.RAW_GPS.name)
        }.getOrDefault(SmsResponseFormat.RAW_GPS)
        val updatedAt = if (prefs.contains(KEY_UPDATED_AT)) prefs.getLong(KEY_UPDATED_AT, 0L) else null
        return RecoveryConfig(
            whitelist = loadWhitelist(),
            responseFormat = format,
            updatedAtMillis = updatedAt,
        )
    }

    @Synchronized
    override fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long) {
        val current = loadWhitelist().filterNot {
            RecoveryProtocol.numbersMatch(it.phoneNumber, contact.phoneNumber)
        }.toMutableList()
        current.add(contact)
        saveWhitelist(current, nowMillis)
    }

    @Synchronized
    override fun removeWhitelistContact(phoneNumber: String, nowMillis: Long) {
        val updated = loadWhitelist().filterNot {
            RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber)
        }
        saveWhitelist(updated, nowMillis)
    }

    @Synchronized
    override fun setResponseFormat(format: SmsResponseFormat, nowMillis: Long) {
        prefs.edit()
            .putString(KEY_RESPONSE_FORMAT, format.name)
            .putLong(KEY_UPDATED_AT, nowMillis)
            .commit()
    }

    @Synchronized
    override fun findContactByNumber(phoneNumber: String): WhitelistedContact? {
        return loadWhitelist().firstOrNull {
            RecoveryProtocol.numbersMatch(it.phoneNumber, phoneNumber)
        }
    }

    private fun loadWhitelist(): List<WhitelistedContact> {
        val raw = prefs.getString(KEY_WHITELIST_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val phone = obj.optString("phone").takeIf { it.isNotBlank() } ?: continue
                    val label = if (obj.isNull("label")) null else obj.optString("label").takeIf { it.isNotBlank() }
                    add(WhitelistedContact(phoneNumber = phone, label = label))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveWhitelist(list: List<WhitelistedContact>, nowMillis: Long) {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("phone", item.phoneNumber)
                    put("label", item.label ?: JSONObject.NULL)
                },
            )
        }
        prefs.edit()
            .putString(KEY_WHITELIST_JSON, array.toString())
            .putLong(KEY_UPDATED_AT, nowMillis)
            .commit()
    }

    companion object {
        private const val PREFS_NAME = "recovery_keystore_prefs"
        private const val KEY_WHITELIST_JSON = "recovery_whitelist_json"
        private const val KEY_RESPONSE_FORMAT = "sms_response_format"
        private const val KEY_UPDATED_AT = "recovery_updated_at"
    }
}
