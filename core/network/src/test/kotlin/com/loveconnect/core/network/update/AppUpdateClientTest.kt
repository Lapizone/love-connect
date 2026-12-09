package com.loveconnect.core.network.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateClientTest {

    private val validSha = "a".repeat(64)

    @Test
    fun `parses valid newer HTTPS release manifest`() {
        val json = """
            {
              "available": true,
              "versionCode": 3,
              "versionName": "1.1.0",
              "releaseNotes": "Added new mini-game & polish",
              "apkUrl": "https://github.com/example/love-connect/releases/download/v1.1.0/LoveConnect-Phone-arm64.apk",
              "sha256": "$validSha",
              "sizeBytes": 69800000,
              "mandatory": false,
              "publishedAt": 1796810000000
            }
        """.trimIndent()

        val release = AppUpdateClient.parseUpdateManifest(json, currentVersionCode = 2)
        assertNotNull(release)
        assertEquals(3, release!!.versionCode)
        assertEquals("1.1.0", release.versionName)
        assertEquals(validSha, release.sha256)
        assertEquals(69800000L, release.sizeBytes)
    }

    @Test
    fun `returns null when version is same or older or unavailable`() {
        val json = """
            {
              "available": true,
              "versionCode": 2,
              "versionName": "1.0.1",
              "apkUrl": "https://example.com/app.apk",
              "sha256": "$validSha"
            }
        """.trimIndent()
        assertNull(AppUpdateClient.parseUpdateManifest(json, currentVersionCode = 2))
        assertNull(AppUpdateClient.parseUpdateManifest(json, currentVersionCode = 5))
        assertNull(AppUpdateClient.parseUpdateManifest("""{"available":false,"versionCode":9}""", currentVersionCode = 1))
    }

    @Test
    fun `rejects non-HTTPS URLs and invalid SHA-256 checksums`() {
        val httpJson = """
            {
              "available": true,
              "versionCode": 5,
              "versionName": "1.2.0",
              "apkUrl": "http://insecure.example.com/app.apk",
              "sha256": "$validSha"
            }
        """.trimIndent()
        assertNull("HTTP APK URL must be rejected", AppUpdateClient.parseUpdateManifest(httpJson, 1))

        val badShaJson = """
            {
              "available": true,
              "versionCode": 5,
              "versionName": "1.2.0",
              "apkUrl": "https://example.com/app.apk",
              "sha256": "not-a-valid-sha"
            }
        """.trimIndent()
        assertNull("Malformed SHA-256 must be rejected", AppUpdateClient.parseUpdateManifest(badShaJson, 1))
    }

    @Test
    fun `accepts Google Drive file ID fallback when apkUrl is blank`() {
        val driveJson = """
            {
              "available": true,
              "versionCode": 4,
              "versionName": "1.1.1",
              "apkUrl": "",
              "driveFileId": "1aBcDeFgHiJkLmNoPqRsTuVwXyZ_1234",
              "sha256": "$validSha"
            }
        """.trimIndent()
        val release = AppUpdateClient.parseUpdateManifest(driveJson, currentVersionCode = 2)
        assertNotNull(release)
        assertEquals("1aBcDeFgHiJkLmNoPqRsTuVwXyZ_1234", release!!.driveFileId)
        assertEquals("", release.apkUrl)
    }

    @Test
    fun `extracts update-manifest asset URL and parses GitHub release native digest fallback`() {
        val ghReleaseJson = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-09T11:30:00Z",
              "body": "Faster GIF search and better animations\n<!-- versionCode: 4 -->",
              "assets": [
                {
                  "name": "update-manifest.json",
                  "browser_download_url": "https://github.com/Lapizone/love-connect/releases/download/v1.0.3/update-manifest.json"
                },
                {
                  "name": "LoveConnect-Phone-arm64.apk",
                  "size": 70123456,
                  "digest": "sha256:$validSha",
                  "browser_download_url": "https://github.com/Lapizone/love-connect/releases/download/v1.0.3/LoveConnect-Phone-arm64.apk"
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            "https://github.com/Lapizone/love-connect/releases/download/v1.0.3/update-manifest.json",
            AppUpdateClient.extractGitHubManifestUrl(ghReleaseJson),
        )
        val parsed = AppUpdateClient.parseGitHubReleaseDirect(ghReleaseJson, currentVersionCode = 3)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.versionCode)
        assertEquals("1.0.3", parsed.versionName)
        assertEquals(validSha, parsed.sha256)
        assertEquals(70123456L, parsed.sizeBytes)
        assertEquals("Faster GIF search and better animations", parsed.releaseNotes)
        assertNull(AppUpdateClient.parseGitHubReleaseDirect(ghReleaseJson, currentVersionCode = 4))
    }

    @Test
    fun `rejects non-GitHub asset hosts and draft releases`() {
        assertEquals(false, AppUpdateClient.isAllowedGitHubAssetUrl("https://evil.example.com/app.apk"))
        assertEquals(false, AppUpdateClient.isAllowedGitHubAssetUrl("http://github.com/Lapizone/love-connect/releases/download/v1/app.apk"))
        assertEquals(true, AppUpdateClient.isAllowedGitHubAssetUrl("https://objects.githubusercontent.com/some/asset.apk"))

        val draftJson = """{"tag_name":"v2.0.0","draft":true,"prerelease":false,"body":"versionCode: 9","assets":[]}"""
        assertNull(AppUpdateClient.extractGitHubManifestUrl(draftJson))
        assertNull(AppUpdateClient.parseGitHubReleaseDirect(draftJson, 1))
    }

    @Test
    fun `handles UTF-8 BOM manifests, hyphenated SHA-256 body fallback, and enforces GitHub host when required`() {
        val bomManifest = "\uFEFF" + """{"available":true,"versionCode":5,"versionName":"1.0.5","apkUrl":"https://github.com/Lapizone/love-connect/releases/download/v1.0.5/LoveConnect-Phone-arm64.apk","sha256":"$validSha"}"""
        val ok = AppUpdateClient.parseUpdateManifest(bomManifest, currentVersionCode = 3, requireGitHubHost = true)
        assertNotNull(ok)
        assertEquals(5, ok!!.versionCode)

        val nonGitHubManifest = """{"available":true,"versionCode":5,"versionName":"1.0.5","apkUrl":"https://127.0.0.1/evil.apk","sha256":"$validSha"}"""
        assertNull(AppUpdateClient.parseUpdateManifest(nonGitHubManifest, currentVersionCode = 3, requireGitHubHost = true))

        val bodyShaRelease = """
            {
              "tag_name": "v1.0.4",
              "draft": false,
              "prerelease": false,
              "body": "Polish release\nSHA-256: $validSha\n<!-- versionCode: 5 -->",
              "assets": [
                {
                  "name": "LoveConnect-Phone-arm64.apk",
                  "size": 70000000,
                  "browser_download_url": "https://github.com/Lapizone/love-connect/releases/download/v1.0.4/LoveConnect-Phone-arm64.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateClient.parseGitHubReleaseDirect(bodyShaRelease, currentVersionCode = 3)
        assertNotNull(parsed)
        assertEquals(validSha, parsed!!.sha256)
    }
}
