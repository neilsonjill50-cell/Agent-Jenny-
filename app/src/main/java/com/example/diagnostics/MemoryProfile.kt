package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context

/**
 * Runtime memory tier helper so Agent Jenny stays responsive and compact
 * on 2 GB–3 GB RAM Android devices (e.g., Galaxy M02s / Android Go / One UI Core).
 */
data class MemoryLimits(
    val isCompactDevice: Boolean,
    val totalRamMb: Int,
    val maxTreeNodes: Int,
    val maxTreeDepth: Int,
    val screenshotMaxWidth: Int,
    val screenshotJpegQuality: Int,
    val maxScreenshotSteps: Int,
    val maxVisibleMessages: Int,
    val maxStoredMessages: Int,
    val maxVoicesListed: Int,
    val maxInstalledApps: Int,
    val maxLogBytes: Long
)

object MemoryProfile {
    @Volatile
    private var cached: MemoryLimits? = null

    fun get(context: Context): MemoryLimits {
        cached?.let { return it }
        val appContext = context.applicationContext
        val am = runCatching { appContext.getSystemService(ActivityManager::class.java) }.getOrNull()
        val info = ActivityManager.MemoryInfo()
        val totalMb = runCatching {
            am?.getMemoryInfo(info)
            (info.totalMem / (1024L * 1024L)).toInt()
        }.getOrDefault(0)
        val memClass = runCatching { am?.memoryClass ?: 192 }.getOrDefault(192)
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)

        // Treat <= 3.5 GB total RAM, <= 128 MB heap class, or Android isLowRamDevice as compact mode
        val compact = isLowRam || (totalMb in 1..3600) || memClass <= 128

        val limits = if (compact) {
            MemoryLimits(
                isCompactDevice = true,
                totalRamMb = totalMb,
                maxTreeNodes = 48,
                maxTreeDepth = 18,
                screenshotMaxWidth = 480,
                screenshotJpegQuality = 55,
                maxScreenshotSteps = 2,
                maxVisibleMessages = 80,
                maxStoredMessages = 160,
                maxVoicesListed = 12,
                maxInstalledApps = 50,
                maxLogBytes = 24_000L
            )
        } else {
            MemoryLimits(
                isCompactDevice = false,
                totalRamMb = totalMb,
                maxTreeNodes = 75,
                maxTreeDepth = 24,
                screenshotMaxWidth = 640,
                screenshotJpegQuality = 65,
                maxScreenshotSteps = 3,
                maxVisibleMessages = 120,
                maxStoredMessages = 240,
                maxVoicesListed = 24,
                maxInstalledApps = 80,
                maxLogBytes = 40_000L
            )
        }
        cached = limits
        return limits
    }
}
