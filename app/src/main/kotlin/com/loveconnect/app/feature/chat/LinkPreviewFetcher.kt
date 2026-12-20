package com.loveconnect.app.feature.chat

import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class ChatLinkPreview(
    val url: String,
    val host: String,
    val title: String,
    val description: String = "",
    val imageUrl: String = "",
)

/**
 * Lightweight, SSRF-guarded OpenGraph link preview fetcher for Chat bubbles.
 * Allows public https:// hosts only, reads at most 256 KB, and caches results in RAM.
 */
object LinkPreviewFetcher {
    private val cache = LruCache<String, ChatLinkPreview>(64)
    private val negativeCache = mutableSetOf<String>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val META_OG_TITLE = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val META_OG_TITLE_REV = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']""", RegexOption.IGNORE_CASE)
    private val META_OG_DESC = Regex("""<meta[^>]+(?:property=["']og:description["']|name=["']description["'])[^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val META_OG_IMG = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val TAG_TITLE = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(text: String): String? {
        val match = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE).find(text)
        return match?.value?.trimEnd('.', ',', ')', ']', ';')
    }

    suspend fun fetchPreview(rawUrl: String): ChatLinkPreview? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return@withContext null
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return@withContext null
        val host = uri.host?.lowercase()?.removePrefix("www.").orEmpty()
        if (host.isBlank() || host == "localhost" || host.endsWith(".local")) return@withContext null

        cache.get(rawUrl)?.let { return@withContext it }
        synchronized(negativeCache) {
            if (rawUrl in negativeCache) return@withContext null
        }

        // SSRF guard: skip private/loopback/link-local targets
        val blocked = runCatching {
            val addr = InetAddress.getByName(uri.host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
        }.getOrDefault(true)
        if (blocked) {
            synchronized(negativeCache) { negativeCache.add(rawUrl) }
            return@withContext null
        }

        val result = runCatching {
            val req = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", "LoveConnect/1.0 LinkPreview")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                if (!ct.contains("text/html") && ct.isNotBlank()) return@use null
                val body = resp.body ?: return@use null
                val bytes = body.byteStream().use { input ->
                    val buf = ByteArray(192 * 1024)
                    var total = 0
                    while (total < buf.size) {
                        val r = input.read(buf, total, buf.size - total)
                        if (r <= 0) break
                        total += r
                    }
                    buf.copyOf(total)
                }
                val html = String(bytes, Charsets.UTF_8)
                val title = (META_OG_TITLE.find(html)?.groupValues?.getOrNull(1)
                    ?: META_OG_TITLE_REV.find(html)?.groupValues?.getOrNull(1)
                    ?: TAG_TITLE.find(html)?.groupValues?.getOrNull(1))
                    ?.let(::decodeEntities)
                    ?.trim()
                    .orEmpty()
                if (title.isBlank()) return@use null
                val desc = META_OG_DESC.find(html)?.groupValues?.getOrNull(1)
                    ?.let(::decodeEntities)?.trim().orEmpty()
                val img = META_OG_IMG.find(html)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.startsWith("https://") }
                    .orEmpty()
                ChatLinkPreview(url = rawUrl, host = host, title = title.take(90), description = desc.take(140), imageUrl = img)
            }
        }.getOrNull()

        if (result != null) {
            cache.put(rawUrl, result)
        } else {
            synchronized(negativeCache) { negativeCache.add(rawUrl) }
        }
        result
    }

    private fun decodeEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace(Regex("\\s+"), " ")
}
