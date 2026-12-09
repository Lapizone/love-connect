package com.loveconnect.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.core.network.location.LocationTrackingService
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that automatically resumes GPS sharing when the user's Surprise Pause timer
 * expires (default 1 hour, configurable in Settings). Strictly guards background Location FGS
 * start behind `ACCESS_BACKGROUND_LOCATION` on Android 14-16 to prevent `ForegroundServiceStartNotAllowedException`.
 */
class GpsAutoResumeWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = LovePreferencesRepository(applicationContext)
        val profile = prefs.profileFlow.first()
        val now = System.currentTimeMillis()
        if (profile.locationMode == LocationMode.PAUSED_SURPRISE &&
            (profile.pauseResumeAtEpochMs == 0L || now >= profile.pauseResumeAtEpochMs - 2_000L)
        ) {
            prefs.updateProfile {
                it.copy(locationMode = LocationMode.AMBIENT, pauseResumeAtEpochMs = 0L)
            }
            if (LocationTrackingService.hasBackgroundLocationPermission(applicationContext)) {
                val intent = Intent(applicationContext, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_START_AMBIENT
                }
                runCatching { ContextCompat.startForegroundService(applicationContext, intent) }
            } else {
                postResumePromptNotification(applicationContext)
            }
        }
        return Result.success()
    }

    private fun postResumePromptNotification(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channelId = "love_connect_partner_events"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "Partner Messages and Pokes", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("Surprise GPS pause ended")
                .setContentText("Open Love Connect to resume live location sharing with your partner.")
                .setAutoCancel(true)
                .build()
            manager.notify(4109, notif)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "love_connect_gps_auto_resume"

        fun schedule(context: Context, delayMillis: Long) {
            val safeDelay = delayMillis.coerceAtLeast(1_000L)
            val req = OneTimeWorkRequestBuilder<GpsAutoResumeWorker>()
                .setInitialDelay(safeDelay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
