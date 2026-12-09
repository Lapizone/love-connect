package com.loveconnect.core.common.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingCodeCodecTest {

    @Test
    fun `generated code avoids ambiguous glyphs and matches format`() {
        repeat(50) {
            val code = PairingCodeCodec.generateCode()
            assertEquals(9, code.length)
            assertEquals('-', code[4])
            val forbidden = setOf('0', '1', 'I', 'L', 'O', 'U')
            assertTrue(code.none { it in forbidden })
            assertEquals(code, PairingCodeCodec.normalizeCode(code.lowercase().replace("-", " ")))
        }
    }

    @Test
    fun `encodes and parses QR pairing payload with fingerprint`() {
        val fp = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val encoded = PairingCodeCodec.encodeQrPayload("K7M9-P4X2", fp)
        val decoded = PairingCodeCodec.parseQrPayload(encoded)
        assertNotNull(decoded)
        assertEquals("K7M9-P4X2", decoded?.code)
        assertEquals(fp, decoded?.publicKeyFingerprint)
    }

    @Test
    fun `rejects invalid QR payloads`() {
        assertNull(PairingCodeCodec.parseQrPayload("https://evil.example/pair?v=1&c=K7M9-P4X2&fp=1234567890abcdef"))
        assertNull(PairingCodeCodec.parseQrPayload("loveconnect://pair?v=2&c=K7M9-P4X2&fp=1234567890abcdef"))
        assertNull(PairingCodeCodec.parseQrPayload("loveconnect://pair?v=1&c=0000-OOOO&fp=1234567890abcdef"))
    }
}
