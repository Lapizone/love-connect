package com.loveconnect.app.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.loveconnect.app.BuildConfig
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.core.network.push.LoveNotificationManager
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import com.loveconnect.core.network.update.AppUpdateClient
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Periodic 12-hour background update check (WorkManager, $0):
 *  - Quietly reads `/app_releases/latest` via static RTDB reader (zero extra threads/executors).
 *  - Posts a single deduplicated notification honoring the user's discreet lockscreen preference.
 */
class AppUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = LovePreferencesRepository(applicationContext)
        val profile = runCatching { prefs.profileFlow.first() }.getOrNull() ?: return Result.success()
        if (!profile.isPaired) return Result.success()

        val client = AppUpdateClient()
        val githubRepo = BuildConfig.GITHUB_UPDATES_REPO.trim()
        val release = (if (githubRepo.isNotBlank()) {
            client.fetchLatestFromGitHub(githubRepo, BuildConfig.VERSION_CODE).getOrNull()
        } else null) ?: run {
            val rawJson = FirebaseCoupleSyncEngine.fetchLatestAppReleaseJsonDirect(applicationContext).getOrNull()
                ?: return Result.success()
            AppUpdateClient.parseUpdateManifest(rawJson, BuildConfig.VERSION_CODE)
        } ?: return Result.success()

        val sp = applicationContext.getSharedPreferences("lc_app_updates", Context.MODE_PRIVATE)
        val lastNotified = sp.getInt(KEY_LAST_NOTIFIED_VERSION, 0)
        if (release.versionCode > lastNotified) {
            sp.edit().putInt(KEY_LAST_NOTIFIED_VERSION, release.versionCode).apply()
            val notifMgr = LoveNotificationManager(applicationContext)
            notifMgr.notifyPartnerActivity(
                title = "Love Connect ${release.versionName} is ready",
                body = release.releaseNotes.ifBlank { "Tap to download and install the latest update" },
                route = "settings",
                discreet = profile.discreetLockscreenNotifs,
                customSoundUri = profile.notificationSoundUri,
            )
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "love_connect_periodic_update_check"
        private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version_code"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }
    }
}
