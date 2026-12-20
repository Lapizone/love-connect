package com.loveconnect.app.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface CalendarAuthResult {
    data class Authorized(val accessToken: String) : CalendarAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : CalendarAuthResult
    data class Failed(val message: String) : CalendarAuthResult
}

/**
 * Play Services Identity Authorization helper for 2-way Google Calendar sync
 * on the user's logged-in Google account.
 */
object GoogleCalendarAuthHelper {
    private val CALENDAR_SCOPES = listOf(
        Scope("https://www.googleapis.com/auth/calendar.events"),
        Scope("https://www.googleapis.com/auth/calendar.readonly"),
    )

    suspend fun authorize(context: Context): CalendarAuthResult {
        return runCatching {
            val req = AuthorizationRequest.builder()
                .setRequestedScopes(CALENDAR_SCOPES)
                .build()
            val res = Identity.getAuthorizationClient(context).authorize(req).await()
            val token = res.accessToken
            when {
                res.hasResolution() && res.pendingIntent != null ->
                    CalendarAuthResult.NeedsConsent(res.pendingIntent!!)
                !token.isNullOrBlank() ->
                    CalendarAuthResult.Authorized(token)
                else ->
                    CalendarAuthResult.Failed("Google Calendar authorization returned no access token.")
            }
        }.getOrElse { err ->
            CalendarAuthResult.Failed(err.message ?: "Sign in with Google on this phone to connect Calendar.")
        }
    }

    suspend fun tryGetSilentAccessToken(context: Context): String? {
        return when (val res = authorize(context)) {
            is CalendarAuthResult.Authorized -> res.accessToken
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
