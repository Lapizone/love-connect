package com.loveconnect.core.network.gif

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GifMediaItem(
    val id: String,
    val title: String,
    val previewUrl: String,
    val fullUrl: String,
    val isAnimated: Boolean = true,
    val source: String = "",
)

enum class GifFeedCategory(val label: String) {
    REACTION_GIFS("Reaction GIFs"),
    CAT_GIFS("Cat GIFs"),
    COUPLE_MEMES("Couple memes"),
    LOVE_GIFS("Love & hugs"),
    FUNNY_GIFS("Funny"),
    STICKERS("Stickers"),
}

/**
 * $0 Real Meme & Reaction GIF Search Client:
 *  - Works out of the box with ZERO API keys using live keyless endpoints:
 *      * Real animated reaction GIFs & cat GIFs (`meme-api.com` r/reactiongifs, r/catgifs, r/CoupleMemes, r/wholesomememes, strictly SFW)
 *      * Real animated love/hug/kiss/laugh/dance GIFs (`nekos.best`)
 *      * Live keyword meme search (`justmeme.wtf` 2,400+ classic memes + nekos reaction keyword matching)
 *      * Fast Google Noto Animated WebP sticker pack
 *  - Also supports optional free KLIPY v2 (`api.klipy.com`) or GIPHY v1 (`api.giphy.com`) keys injected via local.properties
 *    without ever committing keys to the public repository.
 */
class MemeGifSearchClient(
    private val klipyApiKey: String = "",
    private val giphyApiKey: String = "",
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build(),
) {

    suspend fun loadCategory(category: GifFeedCategory): List<GifMediaItem> = withContext(Dispatchers.IO) {
        if (category == GifFeedCategory.STICKERS) {
            return@withContext NOTO_ANIMATED_STICKERS
        }

        // If user configured an optional free KLIPY or GIPHY key in local.properties, query live GIF search first!
        val proQuery = when (category) {
            GifFeedCategory.REACTION_GIFS -> "reaction meme"
            GifFeedCategory.CAT_GIFS -> "cat meme"
            GifFeedCategory.COUPLE_MEMES -> "couple love meme"
            GifFeedCategory.LOVE_GIFS -> "cute hug kiss love"
            GifFeedCategory.FUNNY_GIFS -> "funny laugh meme"
            GifFeedCategory.STICKERS -> ""
        }
        val proResults = queryOptionalProvider(proQuery)
        if (proResults.isNotEmpty()) return@withContext proResults

        val fetched = when (category) {
            GifFeedCategory.REACTION_GIFS -> fetchMemeApiSubreddit("reactiongifs", count = 18, animatedOnly = true)
            GifFeedCategory.CAT_GIFS -> fetchMemeApiSubreddit("catgifs", count = 16, animatedOnly = true)
            GifFeedCategory.COUPLE_MEMES -> coroutineScope {
                val a = async { fetchMemeApiSubreddit("CoupleMemes", count = 12, animatedOnly = false) }
                val b = async { fetchMemeApiSubreddit("wholesomememes", count = 8, animatedOnly = false) }
                (a.await() + b.await()).distinctBy { it.fullUrl }
            }
            GifFeedCategory.LOVE_GIFS -> coroutineScope {
                val h = async { fetchNekos("hug", 6) }
                val k = async { fetchNekos("kiss", 6) }
                val c = async { fetchNekos("cuddle", 4) }
                val b = async { fetchNekos("blush", 4) }
                (h.await() + k.await() + c.await() + b.await()).distinctBy { it.fullUrl }
            }
            GifFeedCategory.FUNNY_GIFS -> coroutineScope {
                val l = async { fetchNekos("laugh", 6) }
                val d = async { fetchNekos("dance", 6) }
                val s = async { fetchNekos("smug", 4) }
                val p = async { fetchNekos("poke", 4) }
                (l.await() + d.await() + s.await() + p.await()).distinctBy { it.fullUrl }
            }
            GifFeedCategory.STICKERS -> NOTO_ANIMATED_STICKERS
        }
        if (fetched.isNotEmpty()) fetched else NOTO_ANIMATED_STICKERS
    }

    suspend fun search(query: String): List<GifMediaItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext loadCategory(GifFeedCategory.REACTION_GIFS)

        val proResults = queryOptionalProvider(clean)
        if (proResults.isNotEmpty()) return@withContext proResults

        val lower = clean.lowercase(Locale.US)
        coroutineScope {
            val nekosJob = async {
                val matchedReaction = NEKOS_KEYWORD_MAP.entries
                    .firstOrNull { (kw, _) -> lower.contains(kw) }
                    ?.value
                if (matchedReaction != null) fetchNekos(matchedReaction, 10) else emptyList()
            }
            val memeSearchJob = async { fetchJustMemeSearch(clean) }
            val subredditJob = async {
                when {
                    lower.contains("cat") || lower.contains("kitty") || lower.contains("meow") ->
                        fetchMemeApiSubreddit("catgifs", count = 10, animatedOnly = true)
                    lower.contains("love") || lower.contains("couple") || lower.contains("bf") || lower.contains("gf") || lower.contains("bae") ->
                        fetchMemeApiSubreddit("CoupleMemes", count = 10, animatedOnly = false)
                    lower.contains("wholesome") || lower.contains("cute") ->
                        fetchMemeApiSubreddit("wholesomememes", count = 8, animatedOnly = false)
                    else -> emptyList()
                }
            }
            val combined = (nekosJob.await() + subredditJob.await() + memeSearchJob.await())
                .distinctBy { it.fullUrl }
            val stickerMatches = NOTO_ANIMATED_STICKERS.filter {
                it.title.lowercase(Locale.US).contains(lower)
            }
            (combined + stickerMatches).distinctBy { it.fullUrl }.take(24)
        }
    }

    private fun queryOptionalProvider(query: String): List<GifMediaItem> {
        if (klipyApiKey.isNotBlank()) {
            val res = fetchKlipySearch(query, klipyApiKey)
            if (res.isNotEmpty()) return res
        }
        if (giphyApiKey.isNotBlank()) {
            val res = fetchGiphySearch(query, giphyApiKey)
            if (res.isNotEmpty()) return res
        }
        return emptyList()
    }

    private fun fetchKlipySearch(query: String, apiKey: String): List<GifMediaItem> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.klipy.com/v2/search?q=$encoded&key=$apiKey&limit=20&contentfilter=high"
        getJson(url)?.let(::parseKlipyResponse).orEmpty()
    }.getOrDefault(emptyList())

    private fun fetchGiphySearch(query: String, apiKey: String): List<GifMediaItem> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.giphy.com/v1/gifs/search?api_key=$apiKey&q=$encoded&limit=20&rating=pg-13"
        getJson(url)?.let(::parseGiphyResponse).orEmpty()
    }.getOrDefault(emptyList())

    private fun fetchMemeApiSubreddit(subreddit: String, count: Int, animatedOnly: Boolean): List<GifMediaItem> = runCatching {
        val safeCount = count.coerceIn(1, 25)
        val url = "https://meme-api.com/gimme/$subreddit/$safeCount"
        getJson(url)?.let { parseMemeApiResponse(it, animatedOnly) }.orEmpty()
    }.getOrDefault(emptyList())

    private fun fetchNekos(reaction: String, amount: Int): List<GifMediaItem> = runCatching {
        val url = "https://nekos.best/api/v2/$reaction?amount=${amount.coerceIn(1, 15)}"
        getJson(url)?.let { parseNekosResponse(it, reaction) }.orEmpty()
    }.getOrDefault(emptyList())

    private fun fetchJustMemeSearch(query: String): List<GifMediaItem> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://justmeme.wtf/api/v1/templates/search?q=$encoded"
        getJson(url)?.let(::parseJustMemeResponse).orEmpty()
    }.getOrDefault(emptyList())

    private fun getJson(url: String): String? {
        if (!url.startsWith("https://")) return null
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "LoveConnect-Android/1.0")
            .header("Accept", "application/json")
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful || !resp.request.url.isHttps) null
            else readBoundedUtf8(resp.body.byteStream(), MAX_JSON_BYTES)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private const val MAX_JSON_BYTES = 256 * 1024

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
            return out.toString(Charsets.UTF_8.name())
        }

        private val NEKOS_KEYWORD_MAP = mapOf(
            "hug" to "hug",
            "kiss" to "kiss",
            "cuddle" to "cuddle",
            "love" to "hug",
            "blush" to "blush",
            "shy" to "blush",
            "laugh" to "laugh",
            "lol" to "laugh",
            "haha" to "laugh",
            "funny" to "laugh",
            "dance" to "dance",
            "party" to "dance",
            "happy" to "happy",
            "smile" to "smile",
            "cry" to "cry",
            "sad" to "cry",
            "sleep" to "sleep",
            "tired" to "sleep",
            "goodnight" to "sleep",
            "poke" to "poke",
            "pout" to "pout",
            "angry" to "pout",
            "pat" to "pat",
            "wink" to "wink",
            "wave" to "wave",
            "hi" to "wave",
            "bye" to "wave",
            "shrug" to "shrug",
            "clap" to "clap",
            "smug" to "smug",
            "stare" to "stare",
            "tickle" to "tickle",
            "handhold" to "handhold",
        )

        val NOTO_ANIMATED_STICKERS: List<GifMediaItem> = listOf(
            GifMediaItem("noto_heart", "Beating heart", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f493/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f493/512.webp", true, "Noto"),
            GifMediaItem("noto_sparkle_heart", "Sparkle heart", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f496/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f496/512.webp", true, "Noto"),
            GifMediaItem("noto_kiss", "Kiss mark", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f48b/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f48b/512.webp", true, "Noto"),
            GifMediaItem("noto_blow_kiss", "Blowing kiss", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f618/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f618/512.webp", true, "Noto"),
            GifMediaItem("noto_in_love", "In love", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f970/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f970/512.webp", true, "Noto"),
            GifMediaItem("noto_hug", "Warm hug", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f917/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f917/512.webp", true, "Noto"),
            GifMediaItem("noto_pleading", "Pleading", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f97a/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f97a/512.webp", true, "Noto"),
            GifMediaItem("noto_rofl", "ROFL", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f923/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f923/512.webp", true, "Noto"),
            GifMediaItem("noto_melt", "Melting", "https://fonts.gstatic.com/s/e/notoemoji/latest/1fae0/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1fae0/512.webp", true, "Noto"),
            GifMediaItem("noto_fire", "Fire", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f525/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f525/512.webp", true, "Noto"),
            GifMediaItem("noto_party", "Party", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f973/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f973/512.webp", true, "Noto"),
            GifMediaItem("noto_sleepy", "Sleepy", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f634/512.webp", "https://fonts.gstatic.com/s/e/notoemoji/latest/1f634/512.webp", true, "Noto"),
        )

        fun parseMemeApiResponse(rawJson: String, animatedOnly: Boolean): List<GifMediaItem> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val arr = (root["memes"] as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val nsfw = (obj["nsfw"] as? JsonPrimitive)?.booleanOrNull ?: true
                val spoiler = (obj["spoiler"] as? JsonPrimitive)?.booleanOrNull ?: false
                if (nsfw || spoiler) return@mapNotNull null
                val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (!url.startsWith("https://")) return@mapNotNull null
                val lowerUrl = url.lowercase(Locale.US)
                val isAnim = lowerUrl.endsWith(".gif") || lowerUrl.endsWith(".webp")
                val isImage = isAnim || lowerUrl.endsWith(".jpg") || lowerUrl.endsWith(".jpeg") || lowerUrl.endsWith(".png")
                if (!isImage) return@mapNotNull null
                if (animatedOnly && !isAnim) return@mapNotNull null
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().take(60)
                val previewArr = obj["preview"] as? JsonArray
                val preview = if (isAnim) {
                    url
                } else {
                    previewArr?.lastOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }
                        ?.takeIf { it.startsWith("https://") } ?: url
                }
                GifMediaItem(
                    id = "meme_${url.hashCode()}",
                    title = title.ifBlank { "Reaction meme" },
                    previewUrl = preview,
                    fullUrl = url,
                    isAnimated = isAnim,
                    source = "Memes",
                )
            }
        }

        fun parseNekosResponse(rawJson: String, reaction: String): List<GifMediaItem> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val arr = (root["results"] as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if ((obj["nsfw"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
                val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (!url.startsWith("https://")) return@mapNotNull null
                val anime = (obj["anime_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                GifMediaItem(
                    id = "nekos_${url.hashCode()}",
                    title = anime.ifBlank { reaction.replaceFirstChar { it.uppercase() } },
                    previewUrl = url,
                    fullUrl = url,
                    isAnimated = true,
                    source = "Reactions",
                )
            }
        }

        fun parseJustMemeResponse(rawJson: String): List<GifMediaItem> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val arr = (root["templates"] as? JsonArray) ?: (root["trending"] as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if ((obj["nsfw"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
                val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (!url.startsWith("https://")) return@mapNotNull null
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                GifMediaItem(
                    id = "jm_${(obj["id"] as? JsonPrimitive)?.contentOrNull ?: url.hashCode()}",
                    title = name.ifBlank { "Meme" },
                    previewUrl = url,
                    fullUrl = url,
                    isAnimated = url.endsWith(".gif", ignoreCase = true),
                    source = "Templates",
                )
            }
        }

        fun parseKlipyResponse(rawJson: String): List<GifMediaItem> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val arr = (root["results"] as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val formats = obj["media_formats"] as? JsonObject ?: return@mapNotNull null
                val tiny = (formats["tinygif"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull }
                val full = (formats["gif"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull } ?: tiny
                if (full.isNullOrBlank() || !full.startsWith("https://")) return@mapNotNull null
                val title = (obj["content_description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                GifMediaItem(
                    id = "klipy_${(obj["id"] as? JsonPrimitive)?.contentOrNull ?: full.hashCode()}",
                    title = title.ifBlank { "GIF" },
                    previewUrl = tiny?.takeIf { it.startsWith("https://") } ?: full,
                    fullUrl = full,
                    isAnimated = true,
                    source = "KLIPY",
                )
            }
        }

        fun parseGiphyResponse(rawJson: String): List<GifMediaItem> {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val arr = (root["data"] as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val images = obj["images"] as? JsonObject ?: return@mapNotNull null
                val preview = (images["fixed_width_small"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull }
                    ?: (images["fixed_width"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull }
                val full = (images["downsized_medium"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull }
                    ?: (images["original"] as? JsonObject)?.get("url")?.let { (it as? JsonPrimitive)?.contentOrNull }
                    ?: preview
                if (full.isNullOrBlank() || !full.startsWith("https://")) return@mapNotNull null
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                GifMediaItem(
                    id = "giphy_${(obj["id"] as? JsonPrimitive)?.contentOrNull ?: full.hashCode()}",
                    title = title.ifBlank { "GIF" },
                    previewUrl = preview?.takeIf { it.startsWith("https://") } ?: full,
                    fullUrl = full,
                    isAnimated = true,
                    source = "GIPHY",
                )
            }
        }
    }
}
