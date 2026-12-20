package com.loveconnect.core.network.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@Serializable
data class GoogleCalendarEventDto(
    val id: String,
    val title: String,
    val dateIso: String,
    val timeLabel: String = "",
    val notes: String = "",
    val loveConnectId: String = "",
)

/**
 * Minimal REST v3 client for Google Calendar 2-way sync using the user's OAuth2 access token.
 * Deduplicates Love Connect events via `extendedProperties.private.loveConnectId`.
 */
class GoogleCalendarClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val baseUrl = "https://www.googleapis.com/calendar/v3/calendars/primary/events"

    suspend fun listUpcomingEvents(
        accessToken: String,
        daysBack: Long = 14,
        daysAhead: Long = 90,
    ): Result<List<GoogleCalendarEventDto>> = withContext(Dispatchers.IO) {
        runCatching {
            val zone = ZoneId.systemDefault()
            val timeMin = LocalDate.now(zone).minusDays(daysBack).atStartOfDay(zone).toInstant().toString()
            val timeMax = LocalDate.now(zone).plusDays(daysAhead).atStartOfDay(zone).toInstant().toString()
            val encMin = URLEncoder.encode(timeMin, "UTF-8")
            val encMax = URLEncoder.encode(timeMax, "UTF-8")
            val url = "$baseUrl?singleEvents=true&orderBy=startTime&maxResults=100&timeMin=$encMin&timeMax=$encMax"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 403 && bodyStr.contains("not been used", ignoreCase = true)) {
                        error("Enable Google Calendar API in your Google Cloud Console first.")
                    }
                    error("Google Calendar sync failed (HTTP ${resp.code})")
                }
                val root = json.parseToJsonElement(bodyStr).jsonObject
                val items = root["items"]?.jsonArray ?: return@use emptyList()
                items.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val status = obj["status"]?.jsonPrimitive?.content
                    if (status == "cancelled") return@mapNotNull null
                    val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val summary = obj["summary"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "Busy"
                    val description = obj["description"]?.jsonPrimitive?.content.orEmpty()
                    val startObj = obj["start"]?.jsonObject ?: return@mapNotNull null
                    val dateStr = startObj["date"]?.jsonPrimitive?.content
                    val dateTimeStr = startObj["dateTime"]?.jsonPrimitive?.content
                    val (dateIso, timeLabel) = when {
                        !dateStr.isNullOrBlank() -> dateStr to ""
                        !dateTimeStr.isNullOrBlank() -> {
                            runCatching {
                                val zdt = Instant.parse(dateTimeStr).atZone(zone)
                                zdt.toLocalDate().toString() to zdt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                            }.getOrElse {
                                dateTimeStr.take(10) to ""
                            }
                        }
                        else -> return@mapNotNull null
                    }
                    val lcId = obj["extendedProperties"]?.jsonObject
                        ?.get("private")?.jsonObject
                        ?.get("loveConnectId")?.jsonPrimitive?.content.orEmpty()
                    GoogleCalendarEventDto(
                        id = id,
                        title = summary,
                        dateIso = dateIso,
                        timeLabel = timeLabel,
                        notes = description,
                        loveConnectId = lcId,
                    )
                }
            }
        }
    }

    suspend fun upsertLoveConnectEvent(
        accessToken: String,
        loveConnectId: String,
        title: String,
        dateIso: String,
        timeLabel: String,
        notes: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existingId = findGoogleEventId(accessToken, loveConnectId)
            val zone = ZoneId.systemDefault()
            val payload = buildJsonObject {
                put("summary", title)
                if (notes.isNotBlank()) put("description", notes)
                val parsedTime = runCatching { LocalTime.parse(timeLabel.trim()) }.getOrNull()
                if (parsedTime != null) {
                    val startZdt = LocalDate.parse(dateIso).atTime(parsedTime).atZone(zone)
                    val endZdt = startZdt.plusHours(1)
                    putJsonObject("start") {
                        put("dateTime", startZdt.toInstant().toString())
                        put("timeZone", zone.id)
                    }
                    putJsonObject("end") {
                        put("dateTime", endZdt.toInstant().toString())
                        put("timeZone", zone.id)
                    }
                } else {
                    val nextDay = LocalDate.parse(dateIso).plusDays(1).toString()
                    putJsonObject("start") { put("date", dateIso) }
                    putJsonObject("end") { put("date", nextDay) }
                }
                putJsonObject("extendedProperties") {
                    putJsonObject("private") {
                        put("loveConnectId", loveConnectId)
                    }
                }
            }.toString()

            val body = payload.toRequestBody(jsonMedia)
            val req = if (!existingId.isNullOrBlank()) {
                Request.Builder()
                    .url("$baseUrl/$existingId")
                    .header("Authorization", "Bearer $accessToken")
                    .patch(body)
                    .build()
            } else {
                Request.Builder()
                    .url(baseUrl)
                    .header("Authorization", "Bearer $accessToken")
                    .post(body)
                    .build()
            }
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Calendar upload failed (HTTP ${resp.code})")
                }
            }
        }
    }

    suspend fun deleteEventByLoveConnectId(
        accessToken: String,
        loveConnectId: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existingId = findGoogleEventId(accessToken, loveConnectId) ?: return@runCatching
            val req = Request.Builder()
                .url("$baseUrl/$existingId")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    private fun findGoogleEventId(accessToken: String, loveConnectId: String): String? {
        val enc = URLEncoder.encode("loveConnectId=$loveConnectId", "UTF-8")
        val req = Request.Builder()
            .url("$baseUrl?privateExtendedProperty=$enc&maxResults=1")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                root["items"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
            }
        }.getOrNull()
    }
}
