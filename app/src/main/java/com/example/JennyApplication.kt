package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import com.example.diagnostics.CrashLogger
import com.example.diagnostics.MemoryProfile
import java.util.concurrent.CopyOnWriteArrayList

class JennyApplication : Application() {
    private val trimListeners = CopyOnWriteArrayList<() -> Unit>()

    override fun onCreate() {
        super.onCreate()
        // Never install the :crash-launching handler inside the isolated :crash process itself.
        if (isCrashProcess()) return
        CrashLogger.install(this)
        CrashLogger.step("Application.onCreate")
        runCatching { MemoryProfile.get(this) }
    }

    private fun isCrashProcess(): Boolean {
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { getProcessName() }.getOrNull()
        } else {
            null
        }
        return name?.endsWith(":crash") == true
    }

    fun registerTrimListener(listener: () -> Unit) {
        trimListeners.addIfAbsent(listener)
    }

    fun unregisterTrimListener(listener: () -> Unit) {
        trimListeners.remove(listener)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            dispatchTrim()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        dispatchTrim()
    }

    private fun dispatchTrim() {
        trimListeners.forEach { listener ->
            runCatching { listener() }
        }
    }
}
