package com.loveconnect.core.network.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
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

/**
 * Android 14/15/16 compliant typed Call Foreground Service:
 *  - Declares `microphone` (and `camera` when active & permitted) so Sleep Call OLED bedside mode
 *    and Picture-in-Picture voice/video calls remain uninterrupted when the screen turns off.
 *  - Gracefully catches `SecurityException` / `IllegalStateException` and calls `stopSelf()`.
 */
class CallForegroundService : Service() {

    companion object {
        const val ACTION_START_CALL = "com.loveconnect.action.CALL_FGS_START"
        const val ACTION_STOP_CALL = "com.loveconnect.action.CALL_FGS_STOP"
        const val EXTRA_IS_VIDEO = "extra_is_video"
        const val EXTRA_STATUS_TEXT = "extra_status_text"

        private const val CHANNEL_ID = "love_connect_active_call"
        private const val NOTIF_ID = 4205

        fun startSafely(context: Context, isVideo: Boolean, statusText: String = "Encrypted call in progress") {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START_CALL
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_STATUS_TEXT, statusText)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stopSafely(context: Context) {
            runCatching { context.stopService(Intent(context, CallForegroundService::class.java)) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_CALL || intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }
        val wantsVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val statusText = intent.getStringExtra(EXTRA_STATUS_TEXT) ?: "Call in progress"

        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Partner Calls", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Keeps voice, video, and sleep calls connected"
                },
            )
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("Love Connect · Call")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (wantsVideo && hasCam) {
                t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            t
        } else {
            0
        }

        val ok = try {
            ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
        if (!ok) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
