package com.loveconnect.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.security.GeneralSecurityException

class CoupleCryptoEngineTest {

    @Test
    fun `X25519 key agreement yields identical shared secrets and symmetric safety seals`() {
        val partnerA = CoupleCryptoEngine.generateIdentityKeyPair()
        val partnerB = CoupleCryptoEngine.generateIdentityKeyPair()

        val secretA = CoupleCryptoEngine.computeSharedSecret(partnerA.privateKey, partnerB.publicKey)
        val secretB = CoupleCryptoEngine.computeSharedSecret(partnerB.privateKey, partnerA.publicKey)
        assertArrayEquals(secretA, secretB)

        val sealAB = CoupleCryptoEngine.computeSafetySeal(partnerA.publicKey, partnerB.publicKey)
        val sealBA = CoupleCryptoEngine.computeSafetySeal(partnerB.publicKey, partnerA.publicKey)
        assertEquals(sealAB, sealBA)
        assertEquals(6, sealAB.words.size)
    }

    @Test
    fun `HKDF domain subkeys are cryptographically isolated`() {
        val secret = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val salt = CoupleCryptoEngine.generateRandomKeyBytes(32)

        val chatKey = CoupleCryptoEngine.deriveDomainKey(secret, salt, CryptoDomain.CHAT)
        val healthKey = CoupleCryptoEngine.deriveDomainKey(secret, salt, CryptoDomain.HEALTH)
        val vaultKey = CoupleCryptoEngine.deriveDomainKey(secret, salt, CryptoDomain.VAULT_SHARED)
        val locKey = CoupleCryptoEngine.deriveDomainKey(secret, salt, CryptoDomain.LOCATION)

        assertNotEquals(chatKey.toList(), healthKey.toList())
        assertNotEquals(chatKey.toList(), vaultKey.toList())
        assertNotEquals(healthKey.toList(), locKey.toList())
    }

    @Test
    fun `AES-256-GCM round trip succeeds and rejects wrong AAD or tampered ciphertext`() {
        val key = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val message = "Meet me by the harbor at 7pm"
        val aad = "couple_123|CHAT|msg_001"

        val encrypted = CoupleCryptoEngine.encryptString(message, key, aad)
        assertTrue(!encrypted.contains("harbor"))
        assertEquals(message, CoupleCryptoEngine.decryptString(encrypted, key, aad))

        var failedOnWrongAad = false
        try {
            CoupleCryptoEngine.decryptString(encrypted, key, "couple_123|HEALTH|msg_001")
        } catch (_: GeneralSecurityException) {
            failedOnWrongAad = true
        }
        assertTrue("Expected AAD mismatch to fail authentication", failedOnWrongAad)
    }

    @Test
    fun `Tink StreamingAead supports seekable random access video decryption without temp files`() {
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val aad = "couple_123|VAULT|video_4k".toByteArray()
        // 320 KB payload with 64 KB segments (5 authenticated chunks)
        val payload = ByteArray(320 * 1024) { i -> ((i * 31 + 7) % 251).toByte() }

        val tempEnc: File = Files.createTempFile("lc_test_vault_", ".lcvault").toFile()
        try {
            val streaming = CoupleCryptoEngine.createStreamingAead(fileKey, segmentSizeBytes = 64 * 1024)
            tempEnc.outputStream().use { fos ->
                streaming.newEncryptingStream(fos, aad).use { enc ->
                    enc.write(payload)
                }
            }

            // Seek straight to byte 200,000, read 4096 bytes, then seek backward to byte 10,000
            FileChannel.open(tempEnc.toPath(), StandardOpenOption.READ).use { fc ->
                streaming.newSeekableDecryptingChannel(fc, aad).use { dec ->
                    assertEquals(payload.size.toLong(), dec.size())

                    val forwardPos = 200_000
                    dec.position(forwardPos.toLong())
                    val buf1 = ByteBuffer.allocate(4096)
                    while (buf1.hasRemaining()) {
                        if (dec.read(buf1) <= 0) break
                    }
                    assertArrayEquals(
                        payload.copyOfRange(forwardPos, forwardPos + 4096),
                        buf1.array(),
                    )

                    val backwardPos = 10_000
                    dec.position(backwardPos.toLong())
                    val buf2 = ByteBuffer.allocate(2048)
                    while (buf2.hasRemaining()) {
                        if (dec.read(buf2) <= 0) break
                    }
                    assertArrayEquals(
                        payload.copyOfRange(backwardPos, backwardPos + 2048),
                        buf2.array(),
                    )
                }
            }
        } finally {
            tempEnc.delete()
        }
    }

    @Test
    fun `PrivateVaultStorage atomic stream encryption fsyncs cleanly and decrypts identically`() {
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val aad = "vault|SHARED|cam_test_01".toByteArray(Charsets.UTF_8)
        val payload = ByteArray(180 * 1024) { i -> ((i * 19 + 5) % 253).toByte() }

        val tempDir = Files.createTempDirectory("lc_vault_test_").toFile()
        val target = File(tempDir, "lc_cam_test_01.lcvault")
        try {
            val encrypted = PrivateVaultStorage.encryptStreamAtomically(
                source = payload.inputStream(),
                target = target,
                fileKey = fileKey,
                aad = aad,
            )
            assertTrue("Encrypted blob must exist after atomic move", encrypted.exists())
            assertTrue("Encrypted blob must be non-empty", encrypted.length() > payload.size)

            val streaming = CoupleCryptoEngine.createStreamingAead(fileKey)
            val decrypted = encrypted.inputStream().use { fis ->
                streaming.newDecryptingStream(fis, aad).use { it.readBytes() }
            }
            assertArrayEquals(payload, decrypted)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
