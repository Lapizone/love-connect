package com.loveconnect.core.network.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class PartnerWeatherSnapshot(
    val temperatureC: Int,
    val conditionLabel: String,
    val isRainy: Boolean,
    val fetchedAtEpochMs: Long,
)

@Serializable
private data class OpenMeteoResponse(
    val current: OpenMeteoCurrent? = null,
)

@Serializable
private data class OpenMeteoCurrent(
    val temperature_2m: Double? = null,
    val weather_code: Int? = null,
)

/**
 * $0 keyless live weather whisper using Open-Meteo (zero API key, cached 20 minutes per ~10km grid).
 */
class OpenMeteoWeatherClient(
    private val httpClient: OkHttpClient,
) {
    constructor() : this(OkHttpClient())

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, PartnerWeatherSnapshot>()
    private val maxCacheEntries = 32

    suspend fun fetchWeather(lat: Double, lng: Double): PartnerWeatherSnapshot? = withContext(Dispatchers.IO) {
        if ((lat == 0.0 && lng == 0.0) || lat !in -90.0..90.0 || lng !in -180.0..180.0) return@withContext null
        // Privacy-preserving 1-decimal (~10km) coordinate quantization before calling third-party weather API
        val qLat = (lat * 10.0).roundToInt() / 10.0
        val qLng = (lng * 10.0).roundToInt() / 10.0
        val key = "${(qLat * 10).roundToInt()}_${(qLng * 10).roundToInt()}"
        val now = System.currentTimeMillis()
        cache[key]?.takeIf { now - it.fetchedAtEpochMs < 20 * 60_000L }?.let { return@withContext it }

        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$qLat&longitude=$qLng&current=temperature_2m,weather_code"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LoveConnectAndroid/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body.string()
                val parsed = json.decodeFromString(OpenMeteoResponse.serializer(), body).current ?: return@use null
                val temp = parsed.temperature_2m?.roundToInt() ?: return@use null
                val code = parsed.weather_code ?: 0
                val (label, rainy) = decodeWmoCode(code)
                if (cache.size >= maxCacheEntries) {
                    val oldestKey = cache.entries.minByOrNull { it.value.fetchedAtEpochMs }?.key
                    if (oldestKey != null) cache.remove(oldestKey)
                }
                PartnerWeatherSnapshot(temp, label, rainy, now).also { cache[key] = it }
            }
        }.getOrNull()
    }

    private fun decodeWmoCode(code: Int): Pair<String, Boolean> = when (code) {
        0 -> "Clear sky" to false
        1, 2 -> "Partly cloudy" to false
        3 -> "Overcast" to false
        45, 48 -> "Misty" to false
        51, 53, 55 -> "Light drizzle" to true
        61, 63, 65 -> "Rainy" to true
        80, 81, 82 -> "Passing showers" to true
        95, 96, 99 -> "Thunderstorm" to true
        else -> "Mild" to false
    }
}
