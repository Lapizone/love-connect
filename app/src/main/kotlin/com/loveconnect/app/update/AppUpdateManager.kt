package com.loveconnect.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.loveconnect.app.BuildConfig
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import com.loveconnect.core.network.update.AppUpdateClient
import com.loveconnect.core.network.update.AppUpdateRelease
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val checkedAtMs: Long = System.currentTimeMillis()) : AppUpdateUiState
    data class Available(val release: AppUpdateRelease, val fromAutoCheck: Boolean = false) : AppUpdateUiState
    data class Downloading(
        val release: AppUpdateRelease,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateUiState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class ReadyToInstall(val release: AppUpdateRelease, val apkFile: File) : AppUpdateUiState
    data class Error(
        val message: String,
        val release: AppUpdateRelease? = null,
        val fromModal: Boolean = false,
    ) : AppUpdateUiState
}

/**
 * Coordinates automatic $0 in-app updates:
 *  - Checks public GitHub Releases (`BuildConfig.GITHUB_UPDATES_REPO`) FIRST so publishing a new
 *    GitHub Release makes both phones detect and install updates automatically with zero manual steps.
 *  - Falls back to authenticated read-only Firebase RTDB `/app_releases/latest` if configured.
 *  - Streams APK into `cacheDir/updates/`, enforces mandatory SHA-256 verification before install,
 *    and cleans stale cached APKs automatically.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val updateClient: AppUpdateClient,
    private val syncEngine: FirebaseCoupleSyncEngine,
    @Suppress("unused") private val prefs: LovePreferencesRepository,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val updatePrefs = context.getSharedPreferences("lc_app_updates", Context.MODE_PRIVATE)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    @Volatile private var awaitingUnknownSourcesResult = false

    private val _state = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE
    val currentVersionName: String get() = BuildConfig.VERSION_NAME

    init {
        scope.launch { cleanupStaleApks(keepVersionCode = null) }
    }

    private fun updatesDir(): File = File(context.cacheDir, "updates").apply { mkdirs() }

    private fun cleanupStaleApks(keepVersionCode: Int?) {
        runCatching {
            val activeDownload = downloadJob?.isActive == true
            updatesDir().listFiles()?.forEach { f ->
                if (activeDownload && f.name.endsWith(".tmp")) return@forEach
                val keepName = keepVersionCode?.let { "loveconnect-v$it.apk" }
                if (keepName != null && f.name == keepName) return@forEach
                val isNewerComplete = keepName == null && f.name.startsWith("loveconnect-v") && f.name.endsWith(".apk") && run {
                    val code = f.name.removePrefix("loveconnect-v").removeSuffix(".apk").toIntOrNull() ?: 0
                    code > currentVersionCode
                }
                if (!isNewerComplete) {
                    runCatching { f.delete() }
                }
            }
        }
    }

    fun checkForUpdates(silent: Boolean) {
        val cur = _state.value
        if (cur is AppUpdateUiState.Downloading || checkJob?.isActive == true) return
        if (silent) {
            val lastCheck = updatePrefs.getLong(KEY_LAST_AUTO_CHECK_MS, 0L)
            if (System.currentTimeMillis() - lastCheck < AUTO_CHECK_COOLDOWN_MS) return
        }
        checkJob = scope.launch {
            if (!silent) _state.value = AppUpdateUiState.Checking
            val githubRepo = BuildConfig.GITHUB_UPDATES_REPO.trim()
            val result: Result<AppUpdateRelease?> = if (githubRepo.isNotBlank()) {
                val ghRes = updateClient.fetchLatestFromGitHub(githubRepo, currentVersionCode)
                if (ghRes.isSuccess) {
                    ghRes
                } else if (syncEngine.isFirebaseConfigured && !syncEngine.currentUid.isNullOrBlank()) {
                    syncEngine.fetchLatestAppReleaseJson()
                        .map { rawJson -> rawJson?.let { AppUpdateClient.parseUpdateManifest(it, currentVersionCode) } }
                } else {
                    ghRes
                }
            } else if (syncEngine.isFirebaseConfigured && !syncEngine.currentUid.isNullOrBlank()) {
                syncEngine.fetchLatestAppReleaseJson()
                    .map { rawJson -> rawJson?.let { AppUpdateClient.parseUpdateManifest(it, currentVersionCode) } }
            } else {
                Result.failure(IllegalStateException("No update source configured"))
            }

            result
                .onSuccess { release ->
                    // Stamp auto-check cooldown ONLY after a successful check so offline boots retry next open
                    if (silent) {
                        updatePrefs.edit().putLong(KEY_LAST_AUTO_CHECK_MS, System.currentTimeMillis()).apply()
                    }
                    if (release == null) {
                        if (!silent) _state.value = AppUpdateUiState.UpToDate()
                        return@onSuccess
                    }
                    val dismissedCode = updatePrefs.getInt(KEY_DISMISSED_VERSION_CODE, 0)
                    if (silent && !release.mandatory && dismissedCode == release.versionCode) {
                        return@onSuccess
                    }
                    val cachedApk = File(updatesDir(), "loveconnect-v${release.versionCode}.apk")
                    if (cachedApk.exists()) {
                        if (cachedApk.length() > 0L && verifyFileSha256(cachedApk, release.sha256)) {
                            _state.value = AppUpdateUiState.ReadyToInstall(release, cachedApk)
                            return@onSuccess
                        } else {
                            // Immediately shred corrupt/stale cached APK
                            runCatching { cachedApk.delete() }
                        }
                    }
                    _state.value = AppUpdateUiState.Available(release, fromAutoCheck = silent)
                }.onFailure { err ->
                    if (!silent) {
                        _state.value = AppUpdateUiState.Error(err.message ?: "Could not reach update server")
                    }
                }
        }
    }

    fun dismissBanner(versionCode: Int) {
        if (versionCode > 0) {
            updatePrefs.edit().putInt(KEY_DISMISSED_VERSION_CODE, versionCode).apply()
        }
        awaitingUnknownSourcesResult = false
        when (val cur = _state.value) {
            is AppUpdateUiState.Available -> if (!cur.release.mandatory) _state.value = AppUpdateUiState.Idle
            is AppUpdateUiState.ReadyToInstall -> if (!cur.release.mandatory) _state.value = AppUpdateUiState.Idle
            is AppUpdateUiState.Error -> _state.value = AppUpdateUiState.Idle
            else -> Unit
        }
    }

    fun startDownloadAndInstall(
        release: AppUpdateRelease,
        driveAccessToken: String? = null,
        fromModal: Boolean = true,
    ) {
        if (downloadJob?.isActive == true) return
        val targetFile = File(updatesDir(), "loveconnect-v${release.versionCode}.apk")
        downloadJob = scope.launch {
            if (targetFile.exists()) {
                if (targetFile.length() > 0L && verifyFileSha256(targetFile, release.sha256)) {
                    _state.value = AppUpdateUiState.ReadyToInstall(release, targetFile)
                    if (canInstallPackages()) {
                        launchApkInstaller(targetFile, release.sha256)
                    }
                    return@launch
                } else {
                    runCatching { targetFile.delete() }
                }
            }
            _state.value = AppUpdateUiState.Downloading(release, 0L, release.sizeBytes)
            updateClient.downloadAndVerifyApk(
                release = release,
                targetFile = targetFile,
                driveAccessToken = driveAccessToken,
                onProgress = { read, total ->
                    _state.value = AppUpdateUiState.Downloading(release, read, total)
                },
            ).onSuccess { apk ->
                cleanupStaleApks(keepVersionCode = release.versionCode)
                _state.value = AppUpdateUiState.ReadyToInstall(release, apk)
                if (canInstallPackages()) {
                    launchApkInstaller(apk, release.sha256)
                }
            }.onFailure { err ->
                _state.value = AppUpdateUiState.Error(
                    message = err.message ?: "Download failed",
                    release = release,
                    fromModal = fromModal,
                )
            }
        }
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            awaitingUnknownSourcesResult = true
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    /**
     * Triggers Android's native in-place APK installer via our scoped `FileProvider`, verifying
     * canonical directory containment and SHA-256 integrity off the Main thread before launching.
     */
    fun launchApkInstaller(apkFile: File, expectedSha256: String? = null) {
        if (!canInstallPackages()) {
            openUnknownSourcesSettings()
            return
        }
        scope.launch(Dispatchers.IO) {
            if (!apkFile.exists() || apkFile.length() == 0L) return@launch
            val inUpdatesDir = runCatching {
                apkFile.canonicalFile.parentFile == updatesDir().canonicalFile
            }.getOrDefault(false)
            if (!inUpdatesDir) return@launch
            if (!expectedSha256.isNullOrBlank() && !verifyFileSha256(apkFile, expectedSha256)) {
                runCatching { apkFile.delete() }
                _state.value = AppUpdateUiState.Error("Cached update failed verification. Tap retry.", fromModal = true)
                return@launch
            }
            awaitingUnknownSourcesResult = false
            withContext(Dispatchers.Main) {
                runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            }
        }
    }

    /**
     * Resumes installer ONLY once right after the user returns from Android's "Allow from this source" screen
     * (prevents infinite OS installer loops if the user cancels the system install dialog).
     */
    fun resumePendingInstallIfPermitted() {
        if (!awaitingUnknownSourcesResult) return
        val cur = _state.value
        if (cur is AppUpdateUiState.ReadyToInstall && canInstallPackages()) {
            awaitingUnknownSourcesResult = false
            launchApkInstaller(cur.apkFile, cur.release.sha256)
        } else {
            awaitingUnknownSourcesResult = false
        }
    }

    private fun verifyFileSha256(file: File, expectedHex: String): Boolean = runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        actual.equals(expectedHex, ignoreCase = true)
    }.getOrDefault(false)

    companion object {
        private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
        private const val KEY_DISMISSED_VERSION_CODE = "dismissed_version_code"
        private const val AUTO_CHECK_COOLDOWN_MS = 4 * 60 * 60 * 1000L // 4 hours
    }
}
