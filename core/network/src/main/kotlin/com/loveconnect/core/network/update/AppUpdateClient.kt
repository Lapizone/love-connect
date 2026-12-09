package com.loveconnect.core.network.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit

@Serializable
data class AppUpdateRelease(
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: String = "",
    val apkUrl: String = "",
    val driveFileId: String = "",
    val sha256: String,
    val sizeBytes: Long = 0L,
    val mandatory: Boolean = false,
    val publishedAt: Long = 0L,
)

/**
 * Zero-cost ($0/month) Automatic Self-Update Client:
 *  - Checks public GitHub Releases (`GET https://api.github.com/repos/{owner}/{repo}/releases/latest`)
 *    automatically with zero API keys or Firebase Admin writes needed!
 *  - Reads the signed/hashed `update-manifest.json` release asset (or falls back to GitHub's native
 *    `sha256:` asset digest + APK asset).
 *  - Enforces strict HTTPS URLs (`.followSslRedirects(false)`), a 250 MB size ceiling, and mandatory
 *    64-hex SHA-256 verification before handing off to Android's native PackageInstaller.
 */
class AppUpdateClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build(),
) {

    /**
     * Checks the latest non-draft, non-prerelease GitHub Release on [repoSlug] (e.g. `Lapizone/love-connect`).
     * Automatically prefers an attached `update-manifest.json` asset for exact `versionCode` + `sha256`,
     * and falls back cleanly to parsing GitHub's APK asset + native `digest: sha256:...` metadata.
     */
    suspend fun fetchLatestFromGitHub(
        repoSlug: String,
        currentVersionCode: Int,
    ): Result<AppUpdateRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val slug = repoSlug.trim().trim('/')
            require(GITHUB_REPO_RE.matches(slug)) { "Invalid GitHub repository slug" }
            val apiUrl = "https://api.github.com/repos/$slug/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "LoveConnect-Android")
                .get()
                .build()

            val releaseJson = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null // No releases published yet
                if (!resp.isSuccessful) error("GitHub release check failed (${resp.code})")
                require(resp.request.url.isHttps) { "Insecure redirect blocked" }
                readBoundedUtf8(resp.body.byteStream(), MAX_RELEASE_JSON_BYTES)
                    ?: error("GitHub release payload exceeded size limit")
            }

            // 1. If release includes `update-manifest.json`, download and validate it (strict GitHub host + <= 64 KB)
            val manifestAssetUrl = extractGitHubManifestUrl(releaseJson)
            if (manifestAssetUrl != null && isAllowedGitHubAssetUrl(manifestAssetUrl)) {
                val manifestReq = Request.Builder()
                    .url(manifestAssetUrl)
                    .header("Accept", "application/json")
                    .header("User-Agent", "LoveConnect-Android")
                    .get()
                    .build()
                val manifestBody = httpClient.newCall(manifestReq).execute().use { mResp ->
                    val finalUrl = mResp.request.url.toString()
                    if (!mResp.isSuccessful || !isAllowedGitHubAssetUrl(finalUrl)) null
                    else readBoundedUtf8(mResp.body.byteStream(), MAX_MANIFEST_BYTES)
                }
                if (!manifestBody.isNullOrBlank()) {
                    val parsed = parseUpdateManifest(manifestBody, currentVersionCode, requireGitHubHost = true)
                    if (parsed != null || isExplicitlyOlderManifest(manifestBody, currentVersionCode)) {
                        return@runCatching parsed
                    }
                }
            }

            // 2. Fallback: parse APK asset directly from GitHub Release JSON (uses GitHub's native sha256 digest!)
            parseGitHubReleaseDirect(releaseJson, currentVersionCode)
        }
    }

    suspend fun fetchLatestUpdate(
        workerBaseUrl: String,
        firebaseIdToken: String,
        currentVersionCode: Int,
    ): Result<AppUpdateRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val base = workerBaseUrl.trim().trimEnd('/')
            require(base.startsWith("https://")) { "Update server must use HTTPS" }
            require(firebaseIdToken.isNotBlank()) { "Sign in required before checking for updates" }

            val req = Request.Builder()
                .url("$base/v1/app/update")
                .header("Authorization", "Bearer $firebaseIdToken")
                .header("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) {
                    error("Update check failed (${resp.code})")
                }
                parseUpdateManifest(body, currentVersionCode)
            }
        }
    }

    /**
     * Streams the APK into [targetFile] via an atomic `.tmp` sibling, verifies SHA-256 byte-for-byte,
     * and deletes the `.tmp` immediately if anything fails or mismatches.
     */
    suspend fun downloadAndVerifyApk(
        release: AppUpdateRelease,
        targetFile: File,
        driveAccessToken: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        val parent = targetFile.parentFile ?: return@withContext Result.failure(IllegalArgumentException("Missing parent dir"))
        parent.mkdirs()
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        runCatching {
            val useDrive = release.apkUrl.isBlank() && release.driveFileId.isNotBlank()
            val url = if (useDrive) {
                require(DRIVE_ID_RE.matches(release.driveFileId)) { "Invalid Drive update file ID" }
                "https://www.googleapis.com/drive/v3/files/${release.driveFileId}?alt=media"
            } else {
                release.apkUrl
            }
            require(url.startsWith("https://")) { "APK download URL must use HTTPS" }
            require(SHA256_RE.matches(release.sha256)) { "Release missing valid SHA-256 checksum" }
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "LoveConnect-Android")
                .get()
            if (useDrive) {
                require(!driveAccessToken.isNullOrBlank()) { "Connect 5 TB Google Drive in Settings to download Drive-hosted updates" }
                reqBuilder.header("Authorization", "Bearer $driveAccessToken")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Download failed (${resp.code})")
                }
                require(resp.request.url.isHttps) { "Insecure redirect blocked" }
                val contentLength = resp.body.contentLength().takeIf { it > 0L } ?: release.sizeBytes
                require(contentLength <= MAX_APK_BYTES) { "Update file exceeds maximum allowed size" }
                val input = resp.body.byteStream()
                var totalRead = 0L
                val buf = ByteArray(64 * 1024)
                var lastReportedMs = 0L
                FileOutputStream(tmpFile).use { fos ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        totalRead += n
                        require(totalRead <= MAX_APK_BYTES) { "Update download exceeded maximum allowed size" }
                        fos.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        val now = System.currentTimeMillis()
                        if (now - lastReportedMs >= 120L || (contentLength > 0 && totalRead >= contentLength)) {
                            lastReportedMs = now
                            onProgress(totalRead, contentLength)
                        }
                    }
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(release.sha256, ignoreCase = true)) {
                error("Security verification failed (SHA-256 mismatch). Update aborted.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            targetFile
        }.onFailure {
            runCatching { tmpFile.delete() }
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val SHA256_RE = Regex("^[a-fA-F0-9]{64}$")
        private val DRIVE_ID_RE = Regex("^[A-Za-z0-9_-]{10,128}$")
        private val GITHUB_REPO_RE = Regex("^[A-Za-z0-9_.-]{1,64}/[A-Za-z0-9_.-]{1,100}$")
        private val BODY_VERSION_CODE_RE = Regex("(?i)versionCode\\s*[:=]\\s*(\\d+)")
        private val BODY_SHA256_RE = Regex("(?i)sha-?256\\s*[:=]\\s*([a-f0-9]{64})")
        const val MAX_APK_BYTES = 250L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 64 * 1024
        private const val MAX_RELEASE_JSON_BYTES = 512 * 1024

        private fun readBoundedUtf8(stream: InputStream, maxBytes: Int): String? {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return null
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name()).trimStart('\uFEFF')
        }

        fun isAllowedGitHubAssetUrl(url: String): Boolean {
            val parsed = url.toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps) return false
            val host = parsed.host.lowercase()
            return host == "github.com" ||
                host == "objects.githubusercontent.com" ||
                host == "release-assets.githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
        }

        fun extractGitHubManifestUrl(releaseJson: String): String? {
            val clean = releaseJson.trimStart('\uFEFF')
            val root = runCatching { json.parseToJsonElement(clean).jsonObject }.getOrNull() ?: return null
            if ((root["draft"] as? JsonPrimitive)?.booleanOrNull == true) return null
            if ((root["prerelease"] as? JsonPrimitive)?.booleanOrNull == true) return null
            val assets = root["assets"] as? JsonArray ?: return null
            val manifestAsset = assets.firstNotNullOfOrNull { el ->
                val obj = el as? JsonObject ?: return@firstNotNullOfOrNull null
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: return@firstNotNullOfOrNull null
                if (name.equals("update-manifest.json", ignoreCase = true)) obj else null
            } ?: return null
            return (manifestAsset["browser_download_url"] as? JsonPrimitive)?.contentOrNull?.trim()
        }

        private fun isExplicitlyOlderManifest(rawJson: String, currentVersionCode: Int): Boolean {
            val root = runCatching { json.parseToJsonElement(rawJson.trimStart('\uFEFF')).jsonObject }.getOrNull() ?: return false
            val code = (root["versionCode"] as? JsonPrimitive)?.intOrNull ?: return false
            return code <= currentVersionCode
        }

        /**
         * Fallback direct parser for a GitHub Release JSON response if `update-manifest.json` is absent.
         * Extracts APK download URL, size, GitHub native `digest: "sha256:..."` (or body `SHA-256:...`),
         * and `versionCode` from release body (`versionCode: 3`).
         */
        fun parseGitHubReleaseDirect(releaseJson: String, currentVersionCode: Int): AppUpdateRelease? {
            val root = runCatching { json.parseToJsonElement(releaseJson.trimStart('\uFEFF')).jsonObject }.getOrNull() ?: return null
            if ((root["draft"] as? JsonPrimitive)?.booleanOrNull == true) return null
            if ((root["prerelease"] as? JsonPrimitive)?.booleanOrNull == true) return null

            val body = (root["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val tagName = (root["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val versionName = tagName.removePrefix("v").ifBlank { tagName }
            val versionCode = BODY_VERSION_CODE_RE.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            if (versionCode <= currentVersionCode) return null

            val assets = root["assets"] as? JsonArray ?: return null
            val apkAsset = assets.firstNotNullOfOrNull { el ->
                val obj = el as? JsonObject ?: return@firstNotNullOfOrNull null
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: return@firstNotNullOfOrNull null
                if (name.endsWith(".apk", ignoreCase = true)) obj else null
            } ?: return null

            val apkUrl = (apkAsset["browser_download_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (!isAllowedGitHubAssetUrl(apkUrl)) return null
            val sizeBytes = (apkAsset["size"] as? JsonPrimitive)?.longOrNull ?: 0L

            val nativeDigest = (apkAsset["digest"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val shaFromDigest = if (nativeDigest.startsWith("sha256:", ignoreCase = true)) {
                nativeDigest.substringAfter(":").trim().lowercase()
            } else ""
            val shaFromBody = BODY_SHA256_RE.find(body)?.groupValues?.get(1)?.lowercase().orEmpty()
            val sha256 = shaFromDigest.ifBlank { shaFromBody }
            if (!SHA256_RE.matches(sha256)) return null

            val publishedIso = (root["published_at"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val publishedAt = runCatching { Instant.parse(publishedIso).toEpochMilli() }.getOrDefault(0L)
            val cleanNotes = body.lines()
                .filterNot { it.trim().startsWith("<!--") || BODY_VERSION_CODE_RE.containsMatchIn(it) || BODY_SHA256_RE.containsMatchIn(it) }
                .joinToString("\n")
                .trim()

            return AppUpdateRelease(
                versionCode = versionCode,
                versionName = versionName.ifBlank { "v$versionCode" },
                releaseNotes = cleanNotes,
                apkUrl = apkUrl,
                sha256 = sha256,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                mandatory = false,
                publishedAt = publishedAt,
            )
        }

        fun parseUpdateManifest(
            rawJson: String,
            currentVersionCode: Int,
            requireGitHubHost: Boolean = false,
        ): AppUpdateRelease? {
            val root: JsonObject = runCatching { json.parseToJsonElement(rawJson.trimStart('\uFEFF')).jsonObject }.getOrNull() ?: return null
            val available = (root["available"] as? JsonPrimitive)?.booleanOrNull ?: true
            if (!available) return null

            val versionCode = (root["versionCode"] as? JsonPrimitive)?.intOrNull ?: return null
            if (versionCode <= currentVersionCode) return null

            val versionName = (root["versionName"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val releaseNotes = (root["releaseNotes"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val apkUrl = (root["apkUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val driveFileId = (root["driveFileId"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val sha256 = (root["sha256"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase().orEmpty()
            val sizeBytes = (root["sizeBytes"] as? JsonPrimitive)?.longOrNull ?: 0L
            val mandatory = (root["mandatory"] as? JsonPrimitive)?.booleanOrNull ?: false
            val publishedAt = (root["publishedAt"] as? JsonPrimitive)?.longOrNull ?: 0L

            if (!SHA256_RE.matches(sha256)) return null
            val hasValidUrl = apkUrl.startsWith("https://") && apkUrl.length <= 1024 &&
                (!requireGitHubHost || isAllowedGitHubAssetUrl(apkUrl))
            val hasValidDrive = !requireGitHubHost && DRIVE_ID_RE.matches(driveFileId)
            if (!hasValidUrl && !hasValidDrive) return null

            return AppUpdateRelease(
                versionCode = versionCode,
                versionName = versionName.ifBlank { "v$versionCode" },
                releaseNotes = releaseNotes,
                apkUrl = if (hasValidUrl) apkUrl else "",
                driveFileId = if (hasValidDrive) driveFileId else "",
                sha256 = sha256,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                mandatory = mandatory,
                publishedAt = publishedAt,
            )
        }
    }
}
