package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.diagnostics.CrashLogger
import com.example.diagnostics.MemoryProfile
import java.util.concurrent.CopyOnWriteArrayList

class JennyApplication : Application() {
    private val trimListeners = CopyOnWriteArrayList<() -> Unit>()

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        MemoryProfile.get(this)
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
