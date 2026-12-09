package com.loveconnect.core.network.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudflarePushRelayClientTest {

    @Test
    fun `parses Cloudflare single-object iceServers response`() {
        val raw = """
            {
              "iceServers": {
                "urls": [
                  "stun:stun.cloudflare.com:3478",
                  "turn:turn.cloudflare.com:3478?transport=udp"
                ],
                "username": "u_test",
                "credential": "c_test"
              },
              "provider": "cloudflare_turn"
            }
        """.trimIndent()
        val parsed = CloudflarePushRelayClient.parseIceServersJson(raw)
        assertEquals(1, parsed.size)
        assertEquals(2, parsed.first().urls.size)
        assertEquals("u_test", parsed.first().username)
        assertEquals("c_test", parsed.first().credential)
    }

    @Test
    fun `parses normalized array iceServers response with TURN and STUN fallback`() {
        val raw = """
            {
              "iceServers": [
                {
                  "urls": ["turn:turn.cloudflare.com:3478?transport=udp"],
                  "username": "u1",
                  "credential": "p1"
                },
                {
                  "urls": ["stun:stun.l.google.com:19302"]
                }
              ],
              "provider": "cloudflare_turn"
            }
        """.trimIndent()
        val parsed = CloudflarePushRelayClient.parseIceServersJson(raw)
        assertEquals(2, parsed.size)
        assertTrue(parsed[0].urls.first().startsWith("turn:"))
        assertEquals("stun:stun.l.google.com:19302", parsed[1].urls.first())
    }

    @Test
    fun `parses W3C single-string urls and filters empty iceServer objects`() {
        val raw = """
            {
              "iceServers": [
                { "urls": "turn:turn.cloudflare.com:3478?transport=tcp", "username": "u", "credential": "p" },
                { "urls": [] },
                {}
              ]
            }
        """.trimIndent()
        val parsed = CloudflarePushRelayClient.parseIceServersJson(raw)
        assertEquals(1, parsed.size)
        assertEquals(listOf("turn:turn.cloudflare.com:3478?transport=tcp"), parsed.first().urls)

        val emptyOnly = CloudflarePushRelayClient.parseIceServersJson("""{"iceServers":[{}]}""")
        assertTrue("Empty iceServer objects must filter out so STUN fallback applies", emptyOnly.isEmpty())
    }
}
