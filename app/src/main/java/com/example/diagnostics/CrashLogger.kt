package com.example.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local persistent crash and error logger for Agent Jenny.
 * Captures uncaught exceptions and handled runtime errors with device metadata so users
 * can inspect or copy the exact stack trace from the app without ADB.
 */
object CrashLogger {
    private const val LOG_FILE_NAME = "agent_jenny_error_log.txt"
    private const val LAST_CRASH_FILE_NAME = "agent_jenny_last_crash.txt"
    private const val PREFS_NAME = "agent_jenny_diagnostics"
    private const val KEY_HAS_UNSEEN_CRASH = "has_unseen_crash"
    private const val MAX_LOG_BYTES = 48_000L
    private const val MAX_ERROR_MESSAGE_CHARS = 2_000

    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed = false

    fun install(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (installed) return
        synchronized(lock) {
            if (installed) return
            installed = true
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    recordFatalCrash(ctx, thread, throwable)
                } catch (ignored: Throwable) {
                    // Never throw inside the uncaught exception handler.
                } finally {
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
        }
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) {
                Log.e(tag, message, throwable)
            } else {
                Log.e(tag, message)
            }
            val ctx = appContext ?: return
            val entry = buildString {
                appendLine("=== ERROR · ${nowIso()} ===")
                appendLine("Tag: $tag")
                appendLine("Message: ${message.take(MAX_ERROR_MESSAGE_CHARS)}")
                if (throwable != null) {
                    appendLine(Log.getStackTraceString(throwable).trimEnd())
                }
                appendLine()
            }
            appendToLog(ctx, entry)
        } catch (_: Throwable) {
            // Diagnostics must never destabilize the app.
        }
    }

    fun logInfo(tag: String, message: String) {
        try {
            Log.i(tag, message)
            val ctx = appContext ?: return
            val entry = "[${nowIso()}] $tag: ${message.take(MAX_ERROR_MESSAGE_CHARS)}\n"
            appendToLog(ctx, entry)
        } catch (_: Throwable) {
        }
    }

    fun readLog(context: Context): String {
        appContext = context.applicationContext
        return synchronized(lock) {
            try {
                val file = File(context.applicationContext.filesDir, LOG_FILE_NAME)
                if (!file.exists()) "" else file.readText(Charsets.UTF_8).trim()
            } catch (_: Throwable) {
                ""
            }
        }
    }

    fun getUnseenCrash(context: Context): String? {
        val ctx = context.applicationContext
        appContext = ctx
        return synchronized(lock) {
            try {
                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                if (!prefs.getBoolean(KEY_HAS_UNSEEN_CRASH, false)) return@synchronized null
                val file = File(ctx.filesDir, LAST_CRASH_FILE_NAME)
                if (file.exists()) file.readText(Charsets.UTF_8).trim().ifBlank { null } else null
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun markCrashSeen(context: Context) {
        val ctx = context.applicationContext
        synchronized(lock) {
            runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HAS_UNSEEN_CRASH, false)
                    .apply()
            }
        }
    }

    fun clearLog(context: Context) {
        val ctx = context.applicationContext
        synchronized(lock) {
            runCatching { File(ctx.filesDir, LOG_FILE_NAME).delete() }
            runCatching { File(ctx.filesDir, LAST_CRASH_FILE_NAME).delete() }
            runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HAS_UNSEEN_CRASH, false)
                    .apply()
            }
        }
    }

    fun buildDeviceSummary(context: Context): String {
        val versionName = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "unknown"
        }.getOrDefault("unknown")

        val limits = MemoryProfile.get(context)
        val ramLabel = if (limits.totalRamMb > 0) {
            "${"%.1f".format(Locale.US, limits.totalRamMb / 1024.0f)} GB RAM"
        } else {
            ""
        }
        val modeLabel = if (limits.isCompactDevice) "Compact" else "Standard"
        return buildString {
            append("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · v$versionName")
            if (ramLabel.isNotBlank()) append(" · $ramLabel")
            append(" · $modeLabel")
        }
    }

    private fun recordFatalCrash(context: Context, thread: Thread, throwable: Throwable) {
        val report = buildString {
            appendLine("=== FATAL CRASH · ${nowIso()} ===")
            appendLine("Device: ${buildDeviceSummary(context)}")
            appendLine("Thread: ${thread.name}")
            appendLine("Build: ${Build.DISPLAY}")
            appendLine()
            appendLine(Log.getStackTraceString(throwable).trimEnd())
            appendLine()
        }
        Log.e("CrashLogger", report)
        synchronized(lock) {
            val lastFile = File(context.filesDir, LAST_CRASH_FILE_NAME)
            lastFile.writeText(report, Charsets.UTF_8)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_HAS_UNSEEN_CRASH, true)
                .commit()
            appendToLogUnsafe(context, report)
        }
    }

    private fun appendToLog(context: Context, entry: String) {
        synchronized(lock) {
            appendToLogUnsafe(context, entry)
        }
    }

    private fun appendToLogUnsafe(context: Context, entry: String) {
        val maxBytes = MemoryProfile.get(context).maxLogBytes.coerceAtMost(MAX_LOG_BYTES)
        val file = File(context.filesDir, LOG_FILE_NAME)
        if (file.exists() && file.length() > maxBytes) {
            val existing = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            val trimmed = existing.takeLast((maxBytes / 2).toInt())
            file.writeText("... (older entries trimmed)\n$trimmed", Charsets.UTF_8)
        }
        file.appendText(entry, Charsets.UTF_8)
    }

    private fun nowIso(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return formatter.format(Date())
    }
}
