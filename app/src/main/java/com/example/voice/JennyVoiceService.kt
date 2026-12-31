package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.diagnostics.CrashLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground microphone service keeping "Hey Jenny" wake-word listening active
 * when the user switches to other apps.
 */
class JennyVoiceService : Service() {

    override fun onCreate() {
        super.onCreate()
        try {
            ensureChannel()
        } catch (t: Throwable) {
            CrashLogger.logError(TAG, "Failed to create wake notification channel", t)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            _isRunning.value = false
            onStopRequested?.invoke()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasAudioPermission(this)) {
            CrashLogger.logError(TAG, "Stopped wake service because RECORD_AUDIO is not granted.")
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            ensureChannel()
            val notification = buildNotification()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            _isRunning.value = true
        } catch (t: Throwable) {
            CrashLogger.logError(TAG, "Failed to promote JennyVoiceService to foreground", t)
            _isRunning.value = false
            try {
                stopSelf()
            } catch (_: Throwable) {
            }
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Agent Jenny Wake Word",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Agent Jenny ready to wake up when you say Hey Jenny."
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JennyVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jenny)
            .setContentTitle("Agent Jenny is listening")
            .setContentText("Say \"Hey Jenny\" anytime to run a voice command.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val TAG = "JennyVoiceService"
        private const val CHANNEL_ID = "agent_jenny_wake_channel"
        private const val NOTIFICATION_ID = 4401
        private const val ACTION_STOP = "com.example.voice.STOP_WAKE_SERVICE"

        var onStopRequested: (() -> Unit)? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private fun hasAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            if (!hasAudioPermission(context)) {
                return
            }
            val intent = Intent(context, JennyVoiceService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (t: Throwable) {
                CrashLogger.logError(TAG, "Failed to start wake-word foreground service", t)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, JennyVoiceService::class.java))
            } catch (t: Throwable) {
                CrashLogger.logError(TAG, "Failed to stop wake-word service", t)
            }
        }
    }
}
