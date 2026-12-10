package com.loveconnect.core.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLinkAndPresenceHelperTest {

    @Test
    fun `extractUrls detects https and www links and strips trailing punctuation`() {
        val text = "Check out https://open.spotify.com/track/123?si=abc, and also www.youtube.com/watch?v=xyz!"
        val urls = ChatLinkAndPresenceHelper.extractUrls(text)
        assertEquals(2, urls.size)
        assertEquals("https://open.spotify.com/track/123?si=abc", urls[0].launchUrl)
        assertEquals("open.spotify.com", urls[0].hostLabel)
        assertEquals("https://www.youtube.com/watch?v=xyz", urls[1].launchUrl)
        assertEquals("youtube.com", urls[1].hostLabel)

        val upper = ChatLinkAndPresenceHelper.extractUrls("Visit HTTPS://WWW.EXAMPLE.COM/path")
        assertEquals(1, upper.size)
        assertEquals("EXAMPLE.COM", upper[0].hostLabel)
    }

    @Test
    fun `formatRelativeTime and evaluatePresence compute fresh vs offline labels accurately`() {
        val now = 1_800_000_000_000L
        assertEquals("Just now", ChatLinkAndPresenceHelper.formatRelativeTime(now - 25_000L, now))
        assertEquals("5m ago", ChatLinkAndPresenceHelper.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("3h ago", ChatLinkAndPresenceHelper.formatRelativeTime(now - 3 * 3_600_000L, now))
        assertEquals("Yesterday", ChatLinkAndPresenceHelper.formatRelativeTime(now - 30 * 3_600_000L, now))
        assertEquals("Offline", ChatLinkAndPresenceHelper.formatRelativeTime(0L, now))

        val (activeNow, activeLabel) = ChatLinkAndPresenceHelper.evaluatePresence(true, now - 15_000L, now)
        assertTrue(activeNow)
        assertEquals("Active now", activeLabel)

        val (offlineNow, offlineLabel) = ChatLinkAndPresenceHelper.evaluatePresence(false, now - 7 * 60_000L, now)
        assertFalse(offlineNow)
        assertEquals("Active 7m ago", offlineLabel)

        val (justClosedOnline, justClosedLabel) = ChatLinkAndPresenceHelper.evaluatePresence(false, now - 10_000L, now)
        assertFalse(justClosedOnline)
        assertEquals("Active just now", justClosedLabel)
    }

    @Test
    fun `custom reaction encoding and parsing preserves up to 6 emojis with safe default`() {
        assertEquals(ChatLinkAndPresenceHelper.DEFAULT_REACTION_EMOJIS, ChatLinkAndPresenceHelper.parseCustomReactions(""))
        val encoded = ChatLinkAndPresenceHelper.encodeCustomReactions(listOf("💖", "🤣", "🫶", "🔥", "🐶", "✨"))
        assertEquals(listOf("💖", "🤣", "🫶", "🔥", "🐶", "✨"), ChatLinkAndPresenceHelper.parseCustomReactions(encoded))
    }
}
