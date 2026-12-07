package com.offlinesmstracking.sos.recovery.platform

import android.content.Context
import android.os.Build
import android.telephony.SmsManager

interface RecoverySmsDispatcher {
    fun sendTextSms(destinationAddress: String, message: String): Boolean
}

class RecoverySmsSender(
    private val context: Context,
) : RecoverySmsDispatcher {

    @Suppress("DEPRECATION")
    override fun sendTextSms(destinationAddress: String, message: String): Boolean {
        val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        } ?: return false

        return try {
            smsManager.sendTextMessage(destinationAddress, null, message, null, null)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
