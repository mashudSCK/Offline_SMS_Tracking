package com.offlinesmstracking.sos.platform

import android.content.Context
import android.content.SharedPreferences
import com.offlinesmstracking.sos.domain.LocationFix
import com.offlinesmstracking.sos.domain.PrimarySosContact

interface SosStorage {
    fun getContact(): PrimarySosContact?
    fun saveContact(contact: PrimarySosContact)
    fun getLastKnownFix(): LocationFix?
    fun saveLastKnownFix(fix: LocationFix)
}

class SosPreferences(
    private val prefs: SharedPreferences,
) : SosStorage {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    override fun getContact(): PrimarySosContact? {
        val phone = prefs.getString(KEY_CONTACT_PHONE, null)?.takeIf { it.isNotBlank() }
            ?: return null
        val name = prefs.getString(KEY_CONTACT_NAME, null)?.takeIf { it.isNotBlank() }
        val updatedAt = prefs.getLong(KEY_CONTACT_UPDATED_AT, 0L)
        return PrimarySosContact(
            phoneNumber = phone,
            displayName = name,
            updatedAtMillis = updatedAt,
        )
    }

    override fun saveContact(contact: PrimarySosContact) {
        prefs.edit()
            .putString(KEY_CONTACT_PHONE, contact.phoneNumber)
            .putString(KEY_CONTACT_NAME, contact.displayName)
            .putLong(KEY_CONTACT_UPDATED_AT, contact.updatedAtMillis)
            .apply()
    }

    override fun getLastKnownFix(): LocationFix? {
        if (!prefs.contains(KEY_FIX_LAT) || !prefs.contains(KEY_FIX_LON) || !prefs.contains(KEY_FIX_TIME)) {
            return null
        }
        val lat = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_FIX_LAT, 0L))
        val lon = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_FIX_LON, 0L))
        val time = prefs.getLong(KEY_FIX_TIME, 0L)
        val accuracy = if (prefs.contains(KEY_FIX_ACCURACY)) {
            prefs.getFloat(KEY_FIX_ACCURACY, -1f).takeIf { it > 0f }
        } else {
            null
        }
        return LocationFix(
            latitude = lat,
            longitude = lon,
            fixTimeMillis = time,
            accuracyMeters = accuracy,
        )
    }

    override fun saveLastKnownFix(fix: LocationFix) {
        val editor = prefs.edit()
            .putLong(KEY_FIX_LAT, java.lang.Double.doubleToRawLongBits(fix.latitude))
            .putLong(KEY_FIX_LON, java.lang.Double.doubleToRawLongBits(fix.longitude))
            .putLong(KEY_FIX_TIME, fix.fixTimeMillis)
        val acc = fix.accuracyMeters?.takeIf { it > 0f }
        if (acc != null) {
            editor.putFloat(KEY_FIX_ACCURACY, acc)
        } else {
            editor.remove(KEY_FIX_ACCURACY)
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "offline_sms_sos_prefs"
        private const val KEY_CONTACT_PHONE = "contact_phone"
        private const val KEY_CONTACT_NAME = "contact_name"
        private const val KEY_CONTACT_UPDATED_AT = "contact_updated_at"
        private const val KEY_FIX_LAT = "fix_lat"
        private const val KEY_FIX_LON = "fix_lon"
        private const val KEY_FIX_TIME = "fix_time"
        private const val KEY_FIX_ACCURACY = "fix_accuracy"
    }
}
