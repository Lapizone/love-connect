package com.loveconnect.core.network.places

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class PlaceSearchSuggestion(
    val name: String,
    val city: String,
    val country: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val subtitle: String,
)

/**
 * Free ($0, zero API key) OpenStreetMap Photon place autocomplete & reverse-geocoding client.
 * Lets couples search real restaurants, cafes, parks, landmarks, and cities or tap anywhere on
 * the Atlas map to resolve the real place name!
 */
class OpenPlaceSearchClient(
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun searchPlaces(
        query: String,
        biasLat: Double? = null,
        biasLng: Double? = null,
        limit: Int = 6,
    ): List<PlaceSearchSuggestion> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val bias = if (biasLat != null && biasLng != null && (biasLat != 0.0 || biasLng != 0.0)) {
                "&lat=$biasLat&lon=$biasLng"
            } else ""
            val url = "https://photon.komoot.io/api/?q=$encoded&limit=$limit$bias"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LoveConnectAndroid/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                parsePhotonFeatures(resp.body.string())
            }
        }.getOrDefault(emptyList())
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): PlaceSearchSuggestion? = withContext(Dispatchers.IO) {
        if (lat == 0.0 && lng == 0.0) return@withContext null
        runCatching {
            val url = "https://photon.komoot.io/reverse?lat=$lat&lon=$lng"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LoveConnectAndroid/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parsePhotonFeatures(resp.body.string()).firstOrNull()
            }
        }.getOrNull()
    }

    internal fun parsePhotonFeatures(rawBody: String): List<PlaceSearchSuggestion> {
        val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull() ?: return emptyList()
        val features = root["features"] as? JsonArray ?: return emptyList()
        return features.mapNotNull { el ->
            val feat = el as? JsonObject ?: return@mapNotNull null
            val geom = feat["geometry"] as? JsonObject ?: return@mapNotNull null
            val coords = geom["coordinates"] as? JsonArray ?: return@mapNotNull null
            if (coords.size < 2) return@mapNotNull null
            val lng = (coords[0] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val lat = (coords[1] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val props = feat["properties"] as? JsonObject ?: JsonObject(emptyMap())
            fun str(k: String): String = (props[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

            val street = str("street")
            val city = str("city").ifBlank { str("county") }.ifBlank { str("state") }
            val country = str("country")
            val name = str("name").ifBlank { street }.ifBlank { city }.ifBlank { "Pinned spot" }
            val rawCat = str("osm_value").ifBlank { str("osm_key") }
            val category = mapOsmCategory(rawCat)
            val subtitle = listOf(street, city, country)
                .filter { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
                .distinct()
                .joinToString(", ")
                .ifBlank { String.format("%.4f, %.4f", lat, lng) }

            PlaceSearchSuggestion(
                name = name,
                city = city.ifBlank { "Nearby" },
                country = country.ifBlank { "Philippines" },
                category = category,
                latitude = lat,
                longitude = lng,
                subtitle = subtitle,
            )
        }
    }

    private fun mapOsmCategory(raw: String): String = when (raw.lowercase()) {
        "cafe", "coffee_shop", "bakery" -> "Cafe"
        "restaurant", "fast_food", "food_court", "bar", "pub" -> "Dining"
        "park", "garden", "beach", "viewpoint", "peak", "nature_reserve" -> "Viewpoint"
        "hotel", "resort", "mall", "cinema", "museum", "attraction" -> "Date spot"
        else -> "Place"
    }
}
