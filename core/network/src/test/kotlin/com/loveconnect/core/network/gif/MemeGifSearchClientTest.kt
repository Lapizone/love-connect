package com.loveconnect.core.network.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemeGifSearchClientTest {

    @Test
    fun parseMemeApiResponse_filtersOutNsfwAndNonAnimatedWhenRequested() {
        val raw = """
            {
              "count": 3,
              "memes": [
                {"nsfw": false, "spoiler": false, "title": "Cat vibe", "url": "https://i.redd.it/cat1.gif"},
                {"nsfw": true, "spoiler": false, "title": "Bad", "url": "https://i.redd.it/bad.gif"},
                {"nsfw": false, "spoiler": false, "title": "Static meme", "url": "https://i.redd.it/static.png"}
              ]
            }
        """.trimIndent()

        val animOnly = MemeGifSearchClient.parseMemeApiResponse(raw, animatedOnly = true)
        assertEquals(1, animOnly.size)
        assertEquals("https://i.redd.it/cat1.gif", animOnly.first().fullUrl)
        assertTrue(animOnly.first().isAnimated)

        val allSafe = MemeGifSearchClient.parseMemeApiResponse(raw, animatedOnly = false)
        assertEquals(2, allSafe.size)
    }

    @Test
    fun parseJustMemeAndNekosAndKlipyResponses_extractValidHttpsItems() {
        val justMeme = """{"success":true,"templates":[{"id":"drake","name":"Drake Hotline Bling","url":"https://i.imgflip.com/30b1gx.jpg"}]}"""
        val jm = MemeGifSearchClient.parseJustMemeResponse(justMeme)
        assertEquals(1, jm.size)
        assertEquals("Drake Hotline Bling", jm.first().title)

        val nekos = """{"results":[{"anime_name":"Horimiya","url":"https://nekos.best/api/v2/hug/abc.gif"}]}"""
        val nk = MemeGifSearchClient.parseNekosResponse(nekos, "hug")
        assertEquals(1, nk.size)
        assertTrue(nk.first().isAnimated)

        val klipy = """{"results":[{"id":"k1","content_description":"Funny cat","media_formats":{"tinygif":{"url":"https://media.klipy.com/tiny.gif"},"gif":{"url":"https://media.klipy.com/full.gif"}}}]}"""
        val kl = MemeGifSearchClient.parseKlipyResponse(klipy)
        assertEquals(1, kl.size)
        assertEquals("https://media.klipy.com/full.gif", kl.first().fullUrl)
    }
}
