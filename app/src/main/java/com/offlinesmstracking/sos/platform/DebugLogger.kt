package com.offlinesmstracking.sos.platform

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe in-app + logcat logger so sideloaded users without ADB/USB
 * can inspect, copy, and share diagnostic logs directly from the Console tab.
 */
object DebugLogger {
    private const val TAG = "OfflineSmsSos"
    private const val MAX_ENTRIES = 500

    private val lock = Any()
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    @Volatile
    private var prefs: android.content.SharedPreferences? = null

    private const val PREFS_NAME = "debug_console_prefs"
    private const val KEY_LINES = "console_lines"
    private const val MAX_PERSISTED = 200

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(lock) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            val saved = sp.getString(KEY_LINES, null)
            if (!saved.isNullOrBlank() && entries.isEmpty()) {
                saved.split("\n").filter { it.isNotBlank() }.takeLast(MAX_ENTRIES).forEach {
                    entries.addLast(it)
                }
                _lines.value = entries.toList()
            }
        }
    }

    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    fun event(message: String) {
        appendEvent(message)
    }

    fun d(component: String, message: String) {
        append("D", component, message, null)
    }

    fun w(component: String, message: String) {
        append("W", component, message, null)
    }

    fun e(component: String, message: String, throwable: Throwable? = null) {
        append("E", component, message, throwable)
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            _lines.value = emptyList()
            prefs?.edit()?.remove(KEY_LINES)?.apply()
        }
    }

    fun recordCrashSync(threadName: String, throwable: Throwable) {
        val topFrame = throwable.stackTrace.firstOrNull()?.toString() ?: "no-frame"
        val timestamp = timeFormat.get()?.format(Date()) ?: "--:--:--"
        val line = "[$timestamp] CRASH($threadName): ${throwable::class.java.simpleName}: ${throwable.message} @ $topFrame"
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) entries.removeFirst()
            entries.addLast(line)
            _lines.value = entries.toList()
            prefs?.edit()?.putString(KEY_LINES, entries.takeLast(MAX_PERSISTED).joinToString("\n"))?.commit()
        }
    }

    fun dumpAsText(header: String? = null): String {
        val snapshot = synchronized(lock) { entries.toList() }
        return buildString {
            if (!header.isNullOrBlank()) {
                appendLine(header.trimEnd())
                appendLine("---")
            }
            if (snapshot.isEmpty()) {
                append("(no log entries yet)")
            } else {
                snapshot.forEach { appendLine(it) }
            }
        }
    }

    private fun appendEvent(message: String) {
        val timestamp = timeFormat.get()?.format(Date()) ?: "--:--:--"
        val line = "[$timestamp] $message"
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast(line)
            _lines.value = entries.toList()
            prefs?.edit()?.putString(KEY_LINES, entries.takeLast(MAX_PERSISTED).joinToString("\n"))?.apply()
        }
        try {
            Log.d(TAG, message)
        } catch (_: Throwable) {
            // Safe no-op in JVM unit tests
        }
    }

    private fun append(level: String, component: String, message: String, throwable: Throwable?) {
        val timestamp = timeFormat.get()?.format(Date()) ?: "--:--:--"
        val suffix = if (throwable != null) {
            " | ${throwable::class.java.simpleName}: ${throwable.message}"
        } else {
            ""
        }
        val line = "[$timestamp] $message$suffix"

        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast(line)
            _lines.value = entries.toList()
            prefs?.edit()?.putString(KEY_LINES, entries.takeLast(MAX_PERSISTED).joinToString("\n"))?.apply()
        }

        try {
            when (level) {
                "E" -> Log.e(TAG, "[$component] $message", throwable)
                "W" -> Log.w(TAG, "[$component] $message")
                else -> Log.d(TAG, "[$component] $message")
            }
        } catch (_: Throwable) {
            // Safe no-op in JVM unit tests
        }
    }
}

data class DeviceDiagnostics(
    val sdkInt: Int,
    val release: String,
    val manufacturer: String,
    val model: String,
    val installerPackage: String,
    val sendSmsGranted: Boolean,
    val receiveSmsGranted: Boolean,
    val fineLocationGranted: Boolean,
    val coarseLocationGranted: Boolean,
    val backgroundLocationGranted: Boolean,
    val sendSmsAppOpMode: String,
    val defaultSmsSubId: Int,
) {
    fun toSummaryBlock(): String = buildString {
        appendLine("Device: $manufacturer $model (Android $release, SDK $sdkInt)")
        appendLine("Installer: $installerPackage")
        appendLine("SEND_SMS: ${if (sendSmsGranted) "GRANTED" else "DENIED"} (AppOp: $sendSmsAppOpMode)")
        appendLine("RECEIVE_SMS: ${if (receiveSmsGranted) "GRANTED" else "DENIED"}")
        appendLine("LOCATION: fine=${if (fineLocationGranted) "GRANTED" else "DENIED"}, coarse=${if (coarseLocationGranted) "GRANTED" else "DENIED"}, bg=${if (backgroundLocationGranted) "GRANTED" else "DENIED"}")
        append("Default SMS SubID: $defaultSmsSubId")
    }
}

object DiagnosticsCollector {
    fun collect(context: Context): DeviceDiagnostics {
        val sendSmsGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS,
        ) == PackageManager.PERMISSION_GRANTED
        val receiveSmsGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS,
        ) == PackageManager.PERMISSION_GRANTED
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val backgroundGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            fineGranted || coarseGranted
        }

        val installer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName ?: "sideload/unknown"
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName) ?: "sideload/unknown"
            }
        } catch (t: Throwable) {
            "error(${t::class.java.simpleName})"
        }

        val appOpMode = try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val mode = if (appOps != null) {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_SEND_SMS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                -1
            }
            when (mode) {
                AppOpsManager.MODE_ALLOWED -> "ALLOWED"
                AppOpsManager.MODE_IGNORED -> "IGNORED"
                AppOpsManager.MODE_ERRORED -> "ERRORED"
                AppOpsManager.MODE_DEFAULT -> "DEFAULT"
                else -> "UNKNOWN($mode)"
            }
        } catch (t: Throwable) {
            "error(${t::class.java.simpleName})"
        }

        val defaultSubId = try {
            SmsManager.getDefaultSmsSubscriptionId()
        } catch (_: Throwable) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }

        return DeviceDiagnostics(
            sdkInt = Build.VERSION.SDK_INT,
            release = Build.VERSION.RELEASE ?: "unknown",
            manufacturer = Build.MANUFACTURER ?: "unknown",
            model = Build.MODEL ?: "unknown",
            installerPackage = installer,
            sendSmsGranted = sendSmsGranted,
            receiveSmsGranted = receiveSmsGranted,
            fineLocationGranted = fineGranted,
            coarseLocationGranted = coarseGranted,
            backgroundLocationGranted = backgroundGranted,
            sendSmsAppOpMode = appOpMode,
            defaultSmsSubId = defaultSubId,
        )
    }
}
