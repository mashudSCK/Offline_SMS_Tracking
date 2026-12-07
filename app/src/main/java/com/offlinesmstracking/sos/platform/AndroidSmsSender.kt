package com.offlinesmstracking.sos.platform

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicInteger

interface SmsDispatcher {
    fun hasSendSmsPermission(): Boolean
    fun sendTextSms(
        destinationAddress: String,
        message: String,
        subscriptionId: Int? = null,
    ): Boolean
}

class AndroidSmsSender(
    private val context: Context,
) : SmsDispatcher {

    private val appContext: Context = context.applicationContext

    override fun hasSendSmsPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.SEND_SMS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            DebugLogger.w(TAG, "hasSendSmsPermission() == false (SEND_SMS denied or restricted)")
        }
        return granted
    }

    @Suppress("DEPRECATION")
    override fun sendTextSms(
        destinationAddress: String,
        message: String,
        subscriptionId: Int?,
    ): Boolean {
        if (!hasSendSmsPermission()) {
            DebugLogger.w(TAG, "sendTextSms aborted: SEND_SMS permission not granted")
            return false
        }

        ensureSentReceiverRegistered(appContext)

        val smsManager = resolveSmsManager(subscriptionId)
        if (smsManager == null) {
            DebugLogger.e(TAG, "sendTextSms failed: SmsManager is null")
            return false
        }

        return try {
            val parts = smsManager.divideMessage(message)
            val requestId = nextRequestCode.incrementAndGet()
            DebugLogger.d(
                TAG,
                "Dispatching SMS via SmsManager (parts=${parts.size}, len=${message.length}, reqId=$requestId, subId=${getSubIdSafe(smsManager)})",
            )
            if (parts.size > 1) {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                for (i in parts.indices) {
                    sentIntents.add(createSentPendingIntent(appContext, requestId * 100 + i, i + 1, parts.size))
                }
                smsManager.sendMultipartTextMessage(destinationAddress, null, parts, sentIntents, null)
            } else {
                val sentIntent = createSentPendingIntent(appContext, requestId, 1, 1)
                smsManager.sendTextMessage(destinationAddress, null, message, sentIntent, null)
            }
            DebugLogger.d(TAG, "SmsManager accepted SMS request (reqId=$requestId); awaiting radio sentIntent")
            true
        } catch (t: Throwable) {
            DebugLogger.e(TAG, "SmsManager threw while sending SMS", t)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(preferredSubId: Int? = null): SmsManager? {
        val validPreferred = preferredSubId?.takeIf {
            it != SubscriptionManager.INVALID_SUBSCRIPTION_ID && it >= 0
        }
        val targetSubId = validPreferred ?: try {
            SmsManager.getDefaultSmsSubscriptionId()
        } catch (_: Throwable) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = appContext.getSystemService(SmsManager::class.java)
            if (base != null &&
                targetSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID &&
                base.subscriptionId != targetSubId
            ) {
                DebugLogger.d(
                    TAG,
                    "Switching SmsManager from subId=${base.subscriptionId} to targetSubId=$targetSubId",
                )
                base.createForSubscriptionId(targetSubId)
            } else {
                base ?: SmsManager.getDefault()
            }
        } else {
            if (targetSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(targetSubId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun getSubIdSafe(smsManager: SmsManager): Int {
        return try {
            smsManager.subscriptionId
        } catch (_: Throwable) {
            -1
        }
    }

    private fun createSentPendingIntent(
        ctx: Context,
        requestCode: Int,
        partIndex: Int,
        partTotal: Int,
    ): PendingIntent {
        val intent = Intent(actionSent(ctx)).apply {
            setPackage(ctx.packageName)
            putExtra(EXTRA_PART_INDEX, partIndex)
            putExtra(EXTRA_PART_TOTAL, partTotal)
        }
        return PendingIntent.getBroadcast(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        private const val TAG = "AndroidSmsSender"
        private const val EXTRA_PART_INDEX = "part_index"
        private const val EXTRA_PART_TOTAL = "part_total"
        private val nextRequestCode = AtomicInteger(1000)

        @Volatile
        private var receiverRegistered = false

        private fun actionSent(context: Context): String = "${context.packageName}.SMS_SENT_STATUS"

        private fun ensureSentReceiverRegistered(appContext: Context) {
            if (receiverRegistered) return
            synchronized(this) {
                if (receiverRegistered) return
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 1)
                        val partTotal = intent.getIntExtra(EXTRA_PART_TOTAL, 1)
                        val errorCode = intent.getIntExtra("errorCode", -1)
                        val statusLabel = when (resultCode) {
                            Activity.RESULT_OK -> "RESULT_OK (carrier accepted SMS)"
                            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "RESULT_ERROR_GENERIC_FAILURE"
                            SmsManager.RESULT_ERROR_RADIO_OFF -> "RESULT_ERROR_RADIO_OFF"
                            SmsManager.RESULT_ERROR_NULL_PDU -> "RESULT_ERROR_NULL_PDU"
                            SmsManager.RESULT_ERROR_NO_SERVICE -> "RESULT_ERROR_NO_SERVICE"
                            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "RESULT_ERROR_LIMIT_EXCEEDED"
                            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "RESULT_ERROR_SHORT_CODE_NOT_ALLOWED"
                            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED"
                            else -> "RESULT_CODE_$resultCode"
                        }
                        if (resultCode == Activity.RESULT_OK) {
                            DebugLogger.d(TAG, "SMS sentIntent part $partIndex/$partTotal -> $statusLabel")
                        } else {
                            DebugLogger.e(
                                TAG,
                                "SMS sentIntent part $partIndex/$partTotal -> $statusLabel (errorCode=$errorCode)",
                            )
                        }
                    }
                }
                try {
                    ContextCompat.registerReceiver(
                        appContext,
                        receiver,
                        IntentFilter(actionSent(appContext)),
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    receiverRegistered = true
                    DebugLogger.d(TAG, "Registered SMS sentIntent BroadcastReceiver")
                } catch (t: Throwable) {
                    DebugLogger.e(TAG, "Failed to register sentIntent BroadcastReceiver", t)
                }
            }
        }
    }
}
