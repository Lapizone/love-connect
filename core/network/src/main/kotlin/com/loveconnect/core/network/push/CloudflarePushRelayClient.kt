package com.loveconnect.core.network.push

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

enum class RelayEventType {
    CHAT_MESSAGE,
    POKE,
    LIVE_WATCH_PING,
    PILL_BACKUP_NUDGE,
    GAME_INVITE,
    ARRIVED_SAFELY,
    INCOMING_CALL,
    CALL_ENDED,
}

@Serializable
data class IceServerConfig(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null,
)

@Serializable
private data class TurnCredentialsRequest(
    val coupleId: String,
)

@Serializable
private data class PushRelayRequest(
    val coupleId: String,
    val eventType: String,
    val cipherPayload: String,
    val priority: String = "high",
)

@Serializable
private data class RtdbEnrollRequest(
    val coupleId: String,
)

/**
 * Sends encrypted push wakeups and RTDB membership enrollment requests through our hardened $0
 * Cloudflare Worker relay. Never transmits recipient FCM tokens (resolved server-side from
 * verified couple membership). Enforces HTTPS-only relay endpoints.
 */
class CloudflarePushRelayClient(
    private val httpClient: OkHttpClient,
) {
    constructor() : this(OkHttpClient())

    companion object {
        private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

        private fun decodeIceServerObject(obj: JsonObject): IceServerConfig? {
            val urlsEl = obj["urls"] ?: return null
            val urls = when (urlsEl) {
                is JsonArray -> urlsEl.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                is JsonPrimitive -> listOfNotNull(urlsEl.contentOrNull?.takeIf(String::isNotBlank))
                else -> emptyList()
            }
            if (urls.isEmpty()) return null
            val username = (obj["username"] as? JsonPrimitive)?.contentOrNull
            val credential = (obj["credential"] as? JsonPrimitive)?.contentOrNull
            return IceServerConfig(urls = urls, username = username, credential = credential)
        }

        fun parseIceServersJson(rawBody: String): List<IceServerConfig> = runCatching {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val iceElem = root["iceServers"] ?: return emptyList()
            when (iceElem) {
                is JsonArray -> iceElem.mapNotNull { el -> (el as? JsonObject)?.let(::decodeIceServerObject) }
                is JsonObject -> listOfNotNull(decodeIceServerObject(iceElem))
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchIceServers(
        workerBaseUrl: String,
        firebaseIdToken: String,
        coupleId: String,
    ): List<IceServerConfig> = withContext(Dispatchers.IO) {
        val fallback = listOf(
            IceServerConfig(urls = listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")),
        )
        if (workerBaseUrl.isBlank() || firebaseIdToken.isBlank() || coupleId.isBlank()) return@withContext fallback
        runCatching {
            val cleanBase = workerBaseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("https://"))
            val bodyJson = json.encodeToString(
                TurnCredentialsRequest.serializer(),
                TurnCredentialsRequest(coupleId = coupleId),
            )
            val request = Request.Builder()
                .url("$cleanBase/v1/turn/credentials")
                .header("Authorization", "Bearer $firebaseIdToken")
                .header("User-Agent", "LoveConnectAndroid/1.0")
                .post(bodyJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use fallback
                parseIceServersJson(resp.body.string()).ifEmpty { fallback }
            }
        }.getOrDefault(fallback)
    }

    suspend fun enrollCoupleInRtdb(
        workerBaseUrl: String,
        firebaseIdToken: String,
        coupleId: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (workerBaseUrl.isBlank() || firebaseIdToken.isBlank() || coupleId.isBlank()) {
            return@withContext Result.success(Unit)
        }
        runCatching {
            val cleanBase = workerBaseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("https://")) { "Relay endpoint must use HTTPS" }
            val bodyJson = json.encodeToString(
                RtdbEnrollRequest.serializer(),
                RtdbEnrollRequest(coupleId = coupleId),
            )
            val request = Request.Builder()
                .url("$cleanBase/v1/couple/enroll-rtdb")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(bodyJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("RTDB enrollment returned HTTP ${resp.code}")
                }
            }
        }
    }

    suspend fun sendEncryptedPush(
        workerBaseUrl: String,
        firebaseIdToken: String,
        coupleId: String,
        eventType: RelayEventType,
        cipherPayload: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (workerBaseUrl.isBlank() || firebaseIdToken.isBlank() || coupleId.isBlank()) {
            return@withContext Result.success(Unit) // Local preview mode
        }

        runCatching {
            val cleanBase = workerBaseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("https://")) { "Push relay endpoint must use HTTPS" }

            val bodyJson = json.encodeToString(
                PushRelayRequest.serializer(),
                PushRelayRequest(
                    coupleId = coupleId,
                    eventType = eventType.name,
                    cipherPayload = cipherPayload,
                ),
            )

            val request = Request.Builder()
                .url("$cleanBase/v1/push/relay")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(bodyJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Push relay returned HTTP ${resp.code}")
                }
            }
        }
    }
}
