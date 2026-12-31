package com.example.agent

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

/**
 * Native Android tool executors usable with or without AccessibilityService.
 */
class PhoneTools(private val context: Context) {
    private val appContext = context.applicationContext

    fun getDeviceStatus(): String {
        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val network = runCatching {
            val cm = appContext.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
        }.getOrDefault("Unknown")

        val a11y = if (AgentAccessibilityService.instance != null) "Active" else "Not enabled"
        val activePkg = AgentAccessibilityService.currentPackage.value.ifBlank { appContext.packageName }

        return buildString {
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Battery: ${if (batteryPct >= 0) "$batteryPct%" else "unknown"}${if (charging) " (charging)" else ""}")
            appendLine("Network: $network")
            appendLine("Accessibility: $a11y")
            append("Foreground app: $activePkg")
        }
    }

    fun listInstalledApps(limit: Int = 60): List<InstalledAppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = appContext.packageManager
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolves
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == appContext.packageName) return@mapNotNull null
                val label = ri.loadLabel(pm).toString().ifBlank { pkg }
                InstalledAppInfo(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .take(limit)
    }

    fun openApp(query: String): Result<String> {
        val q = query.trim()
        if (q.isBlank()) return Result.failure(IllegalArgumentException("App name is empty."))
        val pm = appContext.packageManager

        // Direct package match first
        pm.getLaunchIntentForPackage(q)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                appContext.startActivity(launch)
                "Opened $q."
            }
        }

        // Fuzzy label match
        val apps = listInstalledApps(200)
        val match = apps.firstOrNull { it.label.equals(q, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.contains(q, ignoreCase = true) }
            ?: apps.firstOrNull { it.packageName.contains(q, ignoreCase = true) }
            ?: return Result.failure(IllegalArgumentException("Could not find an installed app matching \"$q\"."))

        val launch = pm.getLaunchIntentForPackage(match.packageName)
            ?: return Result.failure(IllegalStateException("App ${match.label} cannot be launched."))
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(launch)
            "Opened ${match.label} (${match.packageName})."
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String): Result<String> = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Agent Jenny Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        val formatted = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        "Opened clock to set alarm for $formatted${if (message.isNotBlank()) " ($message)" else ""}."
    }

    fun setTimer(seconds: Int, message: String): Result<String> = runCatching {
        val safeSec = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "Agent Jenny Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        "Started timer for ${safeSec}s${if (message.isNotBlank()) " ($message)" else ""}."
    }

    fun createCalendarEvent(title: String, description: String, startMillis: Long): Result<String> = runCatching {
        val start = if (startMillis > 0L) startMillis else System.currentTimeMillis() + 3_600_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Event" })
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3_600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        "Opened calendar to create \"$title\"."
    }

    fun openUrl(url: String): Result<String> = runCatching {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        "Opened $normalized."
    }

    fun webSearch(query: String): Result<String> = runCatching {
        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(searchIntent) }.onFailure {
            val url = "https://www.google.com/search?q=${Uri.encode(query)}"
            appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
        "Searched the web for \"$query\"."
    }

    fun setClipboard(text: String): String {
        val cm = appContext.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("Agent Jenny", text))
        return "Copied text to clipboard (${text.length} chars)."
    }

    fun getClipboard(): String {
        val cm = appContext.getSystemService(ClipboardManager::class.java)
        val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(appContext)
        return clip?.toString()?.take(500).orEmpty().ifBlank { "(Clipboard is empty)" }
    }
}
