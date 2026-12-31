package com.example

import android.app.Application
import com.example.diagnostics.CrashLogger

class JennyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
    }
}
