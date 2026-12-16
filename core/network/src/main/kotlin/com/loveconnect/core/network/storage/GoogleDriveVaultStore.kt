package com.loveconnect.core.network.storage

import com.loveconnect.core.common.model.VaultScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface EncryptedBlobStore {
    suspend fun uploadEncryptedBlob(
        encryptedFile: File,
        scope: VaultScope,
        oauthAccessToken: String,
        sharedFolderId: String? = null,
    ): String

    suspend fun downloadEncryptedBlob(
        remoteFileId: String,
        destinationFile: File,
        oauthAccessToken: String,
    ): File

    suspend fun shareFolderWithPartner(
        folderId: String,
        partnerEmail: String,
        oauthAccessToken: String,
    )

    suspend fun findOrCreateSharedVaultFolder(
        oauthAccessToken: String,
        folderName: String = "Love Connect Encrypted Vault",
    ): String

    suspend fun deleteBlob(
        remoteFileId: String,
        oauthAccessToken: String,
    )

    suspend fun findBackupFileId(
        oauthAccessToken: String,
        sharedFolderId: String,
        fileName: String = "loveconnect-backup-v1.lcbackup",
    ): String?

    suspend fun upsertEncryptedBackup(
        backupFile: File,
        oauthAccessToken: String,
        sharedFolderId: String,
        fileName: String = "loveconnect-backup-v1.lcbackup",
    ): String
}

@Serializable
private data class DriveFileResponse(
    val id: String,
    val name: String? = null,
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileResponse> = emptyList(),
)

@Serializable
private data class DriveCreateFileMeta(
    val name: String,
    val mimeType: String,
    val parents: List<String>? = null,
)

@Serializable
internal data class DriveSharePermissionReq(
    val role: String = "writer",
    val type: String = "user",
    val emailAddress: String,
)

/**
 * Zero-Extra-Cost Encrypted Cloud Drive Blob Store.
 *
 * - PRIVATE_MINE items upload as opaque `application/octet-stream` `.lcvault` ciphertext into the user's
 *   hidden `appDataFolder` (completely invisible in Google Drive UI, Google Photos, and Android Gallery).
 * - SHARED / FOR_PARTNER items upload as opaque ciphertext into an app-managed folder under `drive.file`
 *   shared exclusively between the two partners' Google accounts.
 */
class GoogleDriveVaultStore(
    private val httpClient: OkHttpClient,
) : EncryptedBlobStore {
    constructor() : this(OkHttpClient())

    companion object {
        private val VALID_DRIVE_ID = Regex("^[A-Za-z0-9_-]{10,128}$")

        fun isValidDriveId(id: String): Boolean = VALID_DRIVE_ID.matches(id)
    }

    private fun requireValidDriveId(id: String): String {
        require(VALID_DRIVE_ID.matches(id)) { "Invalid Google Drive identifier" }
        return URLEncoder.encode(id, "UTF-8")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    internal fun encodeSharePermissionJson(partnerEmail: String): String =
        json.encodeToString(
            DriveSharePermissionReq.serializer(),
            DriveSharePermissionReq(emailAddress = partnerEmail.trim()),
        )

    override suspend fun uploadEncryptedBlob(
        encryptedFile: File,
        scope: VaultScope,
        oauthAccessToken: String,
        sharedFolderId: String?,
    ): String = withContext(Dispatchers.IO) {
        val parentId = when {
            scope == VaultScope.PRIVATE_MINE -> "appDataFolder"
            !sharedFolderId.isNullOrBlank() -> sharedFolderId
            else -> "appDataFolder"
        }

        val metadataJson = json.encodeToString(
            DriveCreateFileMeta.serializer(),
            DriveCreateFileMeta(
                name = encryptedFile.name,
                mimeType = "application/octet-stream",
                parents = listOf(parentId),
            ),
        )

        val multipart = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(encryptedFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val request = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
            .header("Authorization", "Bearer $oauthAccessToken")
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Google Drive vault upload failed (${resp.code}): $body")
            }
            json.decodeFromString(DriveFileResponse.serializer(), body).id
        }
    }

    override suspend fun downloadEncryptedBlob(
        remoteFileId: String,
        destinationFile: File,
        oauthAccessToken: String,
    ): File = withContext(Dispatchers.IO) {
        val safeId = requireValidDriveId(remoteFileId)
        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$safeId?alt=media")
            .header("Authorization", "Bearer $oauthAccessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Google Drive vault download failed (${resp.code})")
            }
            val bodyStream = resp.body?.byteStream() ?: throw IOException("Empty Drive stream")
            destinationFile.parentFile?.mkdirs()
            val tmpFile = File.createTempFile("${destinationFile.name}.", ".dl", destinationFile.parentFile)
            try {
                FileOutputStream(tmpFile).use { out ->
                    bodyStream.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                    out.fd.sync()
                }
                try {
                    Files.move(
                        tmpFile.toPath(),
                        destinationFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: Exception) {
                    Files.move(tmpFile.toPath(), destinationFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                destinationFile
            } catch (t: Throwable) {
                runCatching { tmpFile.delete() }
                throw t
            }
        }
    }

    override suspend fun findOrCreateSharedVaultFolder(
        oauthAccessToken: String,
        folderName: String,
    ): String = withContext(Dispatchers.IO) {
        val safeName = folderName.replace("\\", "").replace("'", "").trim().ifBlank { "Love Connect Encrypted Vault" }
        val query = URLEncoder.encode(
            "name='$safeName' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8",
        )
        val searchReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)&pageSize=1")
            .header("Authorization", "Bearer $oauthAccessToken")
            .get()
            .build()
        httpClient.newCall(searchReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                val found = runCatching {
                    json.decodeFromString(DriveFileListResponse.serializer(), body).files.firstOrNull()?.id
                }.getOrNull()
                if (!found.isNullOrBlank()) return@withContext found
            }
        }

        val createMeta = json.encodeToString(
            DriveCreateFileMeta.serializer(),
            DriveCreateFileMeta(
                name = safeName,
                mimeType = "application/vnd.google-apps.folder",
            ),
        )
        val createReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id,name")
            .header("Authorization", "Bearer $oauthAccessToken")
            .post(createMeta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        httpClient.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(friendlyDriveError(resp.code, body))
            }
            json.decodeFromString(DriveFileResponse.serializer(), body).id
        }
    }

    private fun friendlyDriveError(code: Int, rawBody: String): String {
        val msg = runCatching {
            val match = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(rawBody)?.groupValues?.get(1)
            match?.take(160)
        }.getOrNull()
        return when {
            rawBody.contains("accessNotConfigured", ignoreCase = true) ||
                rawBody.contains("has not been used in project", ignoreCase = true) ->
                "Google Drive API needs to be enabled on your cloud project (403). Please tap retry in a minute."
            code == 403 && !msg.isNullOrBlank() -> "Google Drive permission issue (403): $msg"
            !msg.isNullOrBlank() -> "Google Drive ($code): $msg"
            else -> "Google Drive request failed ($code)"
        }
    }

    override suspend fun shareFolderWithPartner(
        folderId: String,
        partnerEmail: String,
        oauthAccessToken: String,
    ) = withContext(Dispatchers.IO) {
        val safeFolderId = requireValidDriveId(folderId)
        val payload = encodeSharePermissionJson(partnerEmail)

        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$safeFolderId/permissions?sendNotificationEmail=false")
            .header("Authorization", "Bearer $oauthAccessToken")
            .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Google Drive partner share failed (${resp.code})")
            }
        }
    }

    override suspend fun deleteBlob(
        remoteFileId: String,
        oauthAccessToken: String,
    ) = withContext(Dispatchers.IO) {
        val safeId = requireValidDriveId(remoteFileId)
        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$safeId")
            .header("Authorization", "Bearer $oauthAccessToken")
            .delete()
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw IOException("Google Drive delete failed (${resp.code})")
            }
        }
    }

    override suspend fun findBackupFileId(
        oauthAccessToken: String,
        sharedFolderId: String,
        fileName: String,
    ): String? = withContext(Dispatchers.IO) {
        val safeFolderId = requireValidDriveId(sharedFolderId)
        val safeName = fileName.replace("\\", "").replace("'", "").trim().ifBlank { "loveconnect-backup-v1.lcbackup" }
        val query = URLEncoder.encode(
            "name='$safeName' and '$safeFolderId' in parents and trashed=false",
            "UTF-8",
        )
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)&pageSize=1")
            .header("Authorization", "Bearer $oauthAccessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string().orEmpty()
            runCatching {
                json.decodeFromString(DriveFileListResponse.serializer(), body).files.firstOrNull()?.id
            }.getOrNull()
        }
    }

    override suspend fun upsertEncryptedBackup(
        backupFile: File,
        oauthAccessToken: String,
        sharedFolderId: String,
        fileName: String,
    ): String = withContext(Dispatchers.IO) {
        require(backupFile.exists() && backupFile.length() > 0L) { "Backup file missing" }
        val safeFolderId = requireValidDriveId(sharedFolderId)
        val safeName = fileName.replace("\\", "").replace("'", "").trim().ifBlank { "loveconnect-backup-v1.lcbackup" }
        val existingId = findBackupFileId(oauthAccessToken, safeFolderId, safeName)

        if (!existingId.isNullOrBlank()) {
            val safeExistingId = requireValidDriveId(existingId)
            val patchReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files/$safeExistingId?uploadType=media")
                .header("Authorization", "Bearer $oauthAccessToken")
                .patch(backupFile.asRequestBody("application/octet-stream".toMediaType()))
                .build()
            httpClient.newCall(patchReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException(friendlyDriveError(resp.code, body))
                }
                return@withContext json.decodeFromString(DriveFileResponse.serializer(), body).id
            }
        }

        val metadataJson = json.encodeToString(
            DriveCreateFileMeta.serializer(),
            DriveCreateFileMeta(
                name = safeName,
                mimeType = "application/octet-stream",
                parents = listOf(safeFolderId),
            ),
        )
        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(backupFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val createReq = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
            .header("Authorization", "Bearer $oauthAccessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(friendlyDriveError(resp.code, body))
            }
            json.decodeFromString(DriveFileResponse.serializer(), body).id
        }
    }
}
