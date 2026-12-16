package com.loveconnect.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.loveconnect.app.data.LoveRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Daily 24-hour encrypted Cloud Drive backup + safe Firebase RTDB/Firestore pruning worker:
 *  - Backs up all 11 Room tables + preferences into an AEAD-encrypted snapshot in Cloud Drive.
 *  - ONLY after backup upload succeeds, prunes delivered RTDB media blobs (>3 days) and old
 *    Firestore message documents (>30 days) so the free Spark quota never fills up.
 */
class DailyBackupAndPruneWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun repository(): LoveRepository
    }

    override suspend fun doWork(): Result {
        val repo = runCatching {
            EntryPointAccessors.fromApplication(applicationContext, WorkerEntryPoint::class.java).repository()
        }.getOrNull() ?: return Result.success()

        val profile = runCatching { repo.prefs.profileFlow.first() }.getOrNull() ?: return Result.success()
        if (!profile.isPaired || !profile.driveConnected || !profile.dailyAutoBackupEnabled) {
            return Result.success()
        }

        val res = repo.createAndUploadCloudBackup(runPruneAfter = true)
        return if (res.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "love_connect_daily_cloud_backup"

        fun schedule(context: Context, enabled: Boolean = true, wifiOnly: Boolean = false) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<DailyBackupAndPruneWorker>(24L, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req,
            )
        }
    }
}
