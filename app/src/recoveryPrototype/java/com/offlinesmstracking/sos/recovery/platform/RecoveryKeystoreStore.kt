package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.offlinesmstracking.sos.recovery.domain.RecoveryConfig
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface RecoveryAuthStore {
    fun getConfig(): RecoveryConfig
    fun getPairingSecret(): ByteArray?
    fun savePairing(
        pairedPhoneNumber: String,
        pairedDeviceLabel: String?,
        secret: ByteArray,
        pairedAtMillis: Long,
    )
    fun revoke(revokedAtMillis: Long)
}

class RecoveryKeystoreStore(
    private val prefs: SharedPreferences,
) : RecoveryAuthStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    override fun getConfig(): RecoveryConfig {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val phone = prefs.getString(KEY_PAIRED_PHONE, null)?.takeIf { it.isNotBlank() }
        val label = prefs.getString(KEY_PAIRED_LABEL, null)?.takeIf { it.isNotBlank() }
        val pairedAt = if (prefs.contains(KEY_PAIRED_AT)) prefs.getLong(KEY_PAIRED_AT, 0L) else null
        val revokedAt = if (prefs.contains(KEY_REVOKED_AT)) prefs.getLong(KEY_REVOKED_AT, 0L) else null
        return RecoveryConfig(
            enabled = enabled && phone != null,
            pairedPhoneNumber = phone,
            pairedDeviceLabel = label,
            pairedAtMillis = pairedAt,
            revokedAtMillis = revokedAt,
        )
    }

    override fun getPairingSecret(): ByteArray? {
        val cipherB64 = prefs.getString(KEY_SECRET_CIPHER, null) ?: return null
        val ivB64 = prefs.getString(KEY_SECRET_IV, null) ?: return null
        return try {
            val cipherBytes = Base64.decode(cipherB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            null
        }
    }

    override fun savePairing(
        pairedPhoneNumber: String,
        pairedDeviceLabel: String?,
        secret: ByteArray,
        pairedAtMillis: Long,
    ) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val encrypted = cipher.doFinal(secret)
        val iv = cipher.iv
        prefs.edit()
            .putBoolean(KEY_ENABLED, true)
            .putString(KEY_PAIRED_PHONE, pairedPhoneNumber)
            .putString(KEY_PAIRED_LABEL, pairedDeviceLabel)
            .putLong(KEY_PAIRED_AT, pairedAtMillis)
            .remove(KEY_REVOKED_AT)
            .putString(KEY_SECRET_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_SECRET_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .commit()
    }

    override fun revoke(revokedAtMillis: Long) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_PAIRED_PHONE)
            .remove(KEY_PAIRED_LABEL)
            .remove(KEY_SECRET_CIPHER)
            .remove(KEY_SECRET_IV)
            .putLong(KEY_REVOKED_AT, revokedAtMillis)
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
        private const val KEY_ALIAS = "offline_sms_recovery_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val KEY_ENABLED = "recovery_enabled"
        private const val KEY_PAIRED_PHONE = "recovery_paired_phone"
        private const val KEY_PAIRED_LABEL = "recovery_paired_label"
        private const val KEY_PAIRED_AT = "recovery_paired_at"
        private const val KEY_REVOKED_AT = "recovery_revoked_at"
        private const val KEY_SECRET_CIPHER = "recovery_secret_cipher"
        private const val KEY_SECRET_IV = "recovery_secret_iv"

        fun generateRandomSecret(): ByteArray {
            return ByteArray(32).also { SecureRandom().nextBytes(it) }
        }
    }
}
