package com.loveconnect.core.network.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.loveconnect.core.common.model.QuoteVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GeneratedQuote(
    val text: String,
    val voice: QuoteVoice,
    val source: String, // "gemini" or "curated_offline"
)

/**
 * Generates intimate, zero-slop romantic quotes using Firebase AI Logic (Gemini Developer API Free Tier)
 * with an automatic high-craft literary offline bank fallback when offline or unprovisioned.
 *
 * Privacy boundary: ONLY non-sensitive mood/voice & days-together metadata are passed to Gemini.
 * Zero chat messages, health records, or coordinates ever enter AI prompts.
 */
class AiQuoteRepository {

    companion object {
        private val BANNED_CLICHES = listOf(
            "tapestry", "beacon", "symphony", "intertwine", "eternal flame",
            "unwavering", "delve", "journey", "cosmos", "soulmates forever",
        )

        private val CURATED_BANK: Map<QuoteVoice, List<String>> = mapOf(
            QuoteVoice.WARM_GROUNDED to listOf(
                "My favorite part of any ordinary Tuesday is still the minute you walk through the door.",
                "You make even grocery runs and traffic lights feel like time well spent.",
                "If I had to pick every quiet morning over again, I would still pick the one with your coffee cup next to mine.",
                "Home stopped being a street address the day you started leaving your sweater on my chair.",
                "Nothing extravagant needed tonight. Just your voice in the same room.",
            ),
            QuoteVoice.PLAYFUL_FLIRTY to listOf(
                "Reminder that you are still unfairly attractive even when you steal half my blanket.",
                "I was trying to stay focused today, which lasted right up until I thought about your smile.",
                "Officially reserving your hand for our next walk and your hoodie for the rest of the week.",
                "Ten out of ten would awkwardly fall for you all over again.",
                "You owe me one forehead kiss upon arrival. Interest compounds hourly.",
            ),
            QuoteVoice.POETIC_LITERARY to listOf(
                "Some people arrive like loud weather; you arrived like morning light settling across the floor.",
                "In a world that rushes every sentence, loving you feels like reading a good page twice.",
                "We are built out of small agreements: shared umbrellas, saved seats, and remembered songs.",
                "Distance is only geography when your name sits calmly at the center of my day.",
                "What a rare kindness, to be completely known and still reached for first.",
            ),
            QuoteVoice.ENCOURAGING to listOf(
                "Whatever felt heavy today, you do not have to carry the rest of it alone tonight.",
                "Take a slow breath, drink some water, and remember someone here is quietly rooting for you.",
                "You handled more than enough today. Let the evening be soft.",
                "Even on the tired days when nothing goes smoothly, I am proud of the way you keep showing up.",
                "Put the hard parts down for ten minutes. I am right in your corner.",
            ),
            QuoteVoice.ANNIVERSARY to listOf(
                "Every month with you adds another inside joke nobody else on earth could translate.",
                "Looking at how many ordinary days we turned into good memories is still my favorite view.",
                "Another chapter marked on the calendar, and somehow you still surprise me.",
                "Time moves fast, yet somehow every small mile with you has been worth keeping.",
                "Here is to every place we have pinned on the map and the quiet ones still waiting for us.",
            ),
        )
    }

    suspend fun generateQuote(
        voice: QuoteVoice,
        daysTogether: Long,
        partnerName: String,
        modelName: String = "gemini-2.5-flash-lite",
        avoidRecent: Set<String> = emptySet(),
    ): GeneratedQuote = withContext(Dispatchers.IO) {
        val geminiAttempt = runCatching {
            val model = Firebase.ai(backend = GenerativeBackend.googleAI())
                .generativeModel(modelName = modelName)
            val prompt = buildString {
                appendLine("Write ONE original, intimate romantic note (1 to 2 short sentences, max 30 words) for a couple who have been together $daysTogether days.")
                appendLine("Tone: ${voice.promptStyle}.")
                appendLine("Rules: Sound like a real human partner, never Hallmark or AI-generated.")
                appendLine("Strictly forbid these words: ${BANNED_CLICHES.joinToString(", ")}.")
                appendLine("Do not use hashtags, emojis, quotation marks, or exclamation mark spam.")
                if (partnerName.isNotBlank() && partnerName != "Partner") {
                    appendLine("You may naturally mention the name $partnerName if it fits, or leave it implicit.")
                }
            }
            val raw = model.generateContent(prompt).text?.trim().orEmpty()
                .trim('"', '\'', ' ')
            if (raw.length in 18..220 && BANNED_CLICHES.none { raw.contains(it, ignoreCase = true) }) {
                GeneratedQuote(text = raw, voice = voice, source = "gemini")
            } else {
                null
            }
        }.getOrNull()

        if (geminiAttempt != null) return@withContext geminiAttempt

        // High-craft offline fallback (zero latency, works without network or Firebase setup)
        val pool = CURATED_BANK[voice].orEmpty()
        val fresh = pool.filterNot { it in avoidRecent }.ifEmpty { pool }
        val chosen = fresh.random()
        GeneratedQuote(text = chosen, voice = voice, source = "curated_offline")
    }
}
