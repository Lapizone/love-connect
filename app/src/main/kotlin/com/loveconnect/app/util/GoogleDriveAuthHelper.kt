package com.loveconnect.app.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Failed(val message: String) : DriveAuthResult
}

/**
 * Clean Play Services Identity Authorization helper for 5 TB Shared Google Family Drive sync.
 * Requests minimal scopes (`drive.file` + `drive.appdata`) — zero access to unrelated Drive files.
 */
object GoogleDriveAuthHelper {
    private val DRIVE_SCOPES = listOf(
        Scope("https://www.googleapis.com/auth/drive.file"),
        Scope("https://www.googleapis.com/auth/drive.appdata"),
    )

    suspend fun authorize(context: Context): DriveAuthResult {
        return runCatching {
            val req = AuthorizationRequest.builder()
                .setRequestedScopes(DRIVE_SCOPES)
                .build()
            val res = Identity.getAuthorizationClient(context).authorize(req).await()
            val token = res.accessToken
            when {
                res.hasResolution() && res.pendingIntent != null ->
                    DriveAuthResult.NeedsConsent(res.pendingIntent!!)
                !token.isNullOrBlank() ->
                    DriveAuthResult.Authorized(token)
                else ->
                    DriveAuthResult.Failed("Google Drive authorization returned no access token.")
            }
        }.getOrElse { err ->
            DriveAuthResult.Failed(err.message ?: "Sign in with Google on this phone to connect Drive.")
        }
    }

    suspend fun tryGetSilentAccessToken(context: Context): String? {
        return when (val res = authorize(context)) {
            is DriveAuthResult.Authorized -> res.accessToken
            else -> null
        }
    }

    fun extractTokenFromConsentResult(context: Context, data: Intent?): String? {
        if (data == null) return null
        return runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        }.getOrNull()
    }
}
