package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import com.offlinesmstracking.sos.recovery.domain.RecoveryProtocol
import com.offlinesmstracking.sos.recovery.domain.WhitelistedContact
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface RecoveryAuthStore {
    fun getConfig(): RecoveryConfig
    fun getPin(): String?
    fun setEnabled(enabled: Boolean, nowMillis: Long)
    fun savePin(pin: String, nowMillis: Long)
    fun addWhitelistContact(contact: WhitelistedContact, nowMillis: Long)
    fun removeWhitelistContact(phoneNumber: String, nowMillis: Long)
    fun disableAndClearAll(nowMillis: Long)
}

class RecoveryKeystoreStore(
    private val prefs: SharedPreferences,
) : RecoveryAuthStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    override fun getConfig(): RecoveryConfig {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val hasPin = prefs.contains(KEY_PIN_CIPHER) && prefs.contains(KEY_PIN_IV)
        val updatedAt = if (prefs.contains(KEY_UPDATED_AT)) prefs.getLong(KEY_UPDATED_AT, 0L) else null
        return RecoveryConfig(
            enabled = enabled,
            whitelist = loadWhitelist(),
            hasPin = hasPin,
            updatedAtMillis = updatedAt,
        )
    }

    @Synchronized
    override fun getPin(): String? {
        val cipherB64 = prefs.getString(KEY_PIN_CIPHER, null) ?: return null
        val ivB64 = prefs.getString(KEY_PIN_IV, null) ?: return null
        return try {
            val cipherBytes = Base64.decode(cipherB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    override fun setEnabled(enabled: Boolean, nowMillis: Long) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putLong(KEY_UPDATED_AT, nowMillis)
            .commit()
    }

    @Synchronized
    override fun savePin(pin: String, nowMillis: Long) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val encrypted = cipher.doFinal(pin.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        prefs.edit()
            .putString(KEY_PIN_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_PIN_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putLong(KEY_UPDATED_AT, nowMillis)
            .commit()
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
    override fun disableAndClearAll(nowMillis: Long) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_WHITELIST_JSON)
            .remove(KEY_PIN_CIPHER)
            .remove(KEY_PIN_IV)
            .putLong(KEY_UPDATED_AT, nowMillis)
            .commit()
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

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "recovery_keystore_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "offline_sms_recovery_pin_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val KEY_ENABLED = "recovery_enabled"
        private const val KEY_WHITELIST_JSON = "recovery_whitelist_json"
        private const val KEY_PIN_CIPHER = "recovery_pin_cipher"
        private const val KEY_PIN_IV = "recovery_pin_iv"
        private const val KEY_UPDATED_AT = "recovery_updated_at"
    }
}
