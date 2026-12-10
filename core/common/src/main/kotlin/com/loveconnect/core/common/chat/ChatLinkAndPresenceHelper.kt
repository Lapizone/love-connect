package com.loveconnect.core.common.chat

data class DetectedUrl(
    val displayText: String,
    val launchUrl: String,
    val startIndex: Int,
    val endIndex: Int,
    val hostLabel: String,
)

object ChatLinkAndPresenceHelper {

    val DEFAULT_REACTION_EMOJIS: List<String> = listOf("❤️", "🥰", "😂", "🫂", "🔥", "🥺")

    val EXTENDED_REACTION_PALETTE: List<String> = listOf(
        "❤️", "🥰", "😂", "🫂", "🔥", "🥺",
        "😍", "😘", "😭", "🤣", "🫶", "💖",
        "✨", "🎉", "👏", "😮", "😡", "👎",
        "👍", "🙏", "💋", "🌹", "🧸", "🎀",
        "🐶", "🍓", "☕", "🌙", "💯", "🤝",
        "👀", "🫡",
    )

    private val URL_REGEX = Regex(
        pattern = """(?i)\b((?:https?://|www\.)[^\s<>"'`]+)""",
    )
    private val TRAILING_PUNCT = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}')

    fun parseCustomReactions(csv: String): List<String> {
        if (csv.isBlank()) return DEFAULT_REACTION_EMOJIS
        val parsed = csv.split('|').map { it.trim() }.filter { it.isNotBlank() }.distinct()
        return if (parsed.size >= 4) parsed.take(6) else DEFAULT_REACTION_EMOJIS
    }

    fun encodeCustomReactions(emojis: List<String>): String =
        emojis.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(6).joinToString("|")

    fun extractUrls(text: String): List<DetectedUrl> {
        if (text.isBlank()) return emptyList()
        return URL_REGEX.findAll(text).mapNotNull { match ->
            var raw = match.value
            var end = match.range.last + 1
            while (raw.isNotEmpty() && raw.last() in TRAILING_PUNCT) {
                raw = raw.dropLast(1)
                end--
            }
            if (raw.length < 4) return@mapNotNull null
            val launch = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                raw
            } else {
                "https://$raw"
            }
            val host = launch
                .replace(Regex("(?i)^https?://"), "")
                .substringBefore('/')
                .substringBefore('?')
                .replace(Regex("(?i)^www\\."), "")
                .ifBlank { raw }
            DetectedUrl(
                displayText = raw,
                launchUrl = launch,
                startIndex = match.range.first,
                endIndex = end,
                hostLabel = host,
            )
        }.toList()
    }

    /**
     * Human-friendly relative timestamp for Atlas pin freshness & active/offline status.
     */
    fun formatRelativeTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return "Offline"
        val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3_600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3_600L}h ago"
            diffSec < 172_800L -> "Yesterday"
            else -> "${diffSec / 86_400L}d ago"
        }
    }

    /**
     * Evaluates live Active Now vs Offline label for Chat header and Us page.
     * Returns Pair(isActiveNow, label).
     */
    fun evaluatePresence(
        online: Boolean,
        lastSeenEpochMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<Boolean, String> {
        if (lastSeenEpochMs <= 0L) return false to "Offline"
        val ageMs = (nowMs - lastSeenEpochMs).coerceAtLeast(0L)
        if (online && ageMs <= 120_000L) return true to "Active now"
        val rel = formatRelativeTime(lastSeenEpochMs, nowMs)
        return when (rel) {
            "Just now" -> false to "Active just now"
            "Offline" -> false to "Offline"
            else -> false to "Active $rel"
        }
    }
}
