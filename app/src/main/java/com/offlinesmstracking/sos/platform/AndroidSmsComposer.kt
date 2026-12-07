package com.offlinesmstracking.sos.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

interface SmsComposerHandoff {
    fun openComposer(recipient: String, body: String): Boolean
}

class AndroidSmsComposer(
    private val context: Context,
) : SmsComposerHandoff {

    override fun openComposer(recipient: String, body: String): Boolean {
        DebugLogger.w(TAG, "Falling back to external SMS composer (ACTION_SENDTO)")
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${Uri.encode(recipient)}")
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved == null) {
                DebugLogger.w(TAG, "No SMS composer app resolved for ACTION_SENDTO")
                false
            } else {
                DebugLogger.d(TAG, "Launching SMS composer: ${resolved.packageName}")
                context.startActivity(intent)
                true
            }
        } catch (e: ActivityNotFoundException) {
            DebugLogger.e(TAG, "SMS composer ActivityNotFoundException", e)
            false
        }
    }

    companion object {
        private const val TAG = "AndroidSmsComposer"
    }
}
