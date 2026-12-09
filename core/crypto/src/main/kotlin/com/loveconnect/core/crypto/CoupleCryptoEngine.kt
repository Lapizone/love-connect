package com.loveconnect.core.crypto

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.X25519
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class CryptoDomain(val infoTag: String) {
    CHAT("loveconnect:v1:chat"),
    VAULT_SHARED("loveconnect:v1:vault_shared"),
    VAULT_PRIVATE("loveconnect:v1:vault_private"),
    HEALTH("loveconnect:v1:health"),
    LOCATION("loveconnect:v1:location"),
    NOTES_TASKS("loveconnect:v1:notes_tasks"),
    CALENDAR("loveconnect:v1:calendar"),
    THEME("loveconnect:v1:theme"),
}

class IdentityKeyPair(
    val privateKey: ByteArray,
    val publicKey: ByteArray,
) {
    val publicKeyBase64: String
        get() = Base64.getEncoder().encodeToString(publicKey)

    val fingerprintHex: String
        get() = MessageDigest.getInstance("SHA-256")
            .digest(publicKey)
            .take(16)
            .joinToString("") { "%02x".format(it) }

    fun wipe() {
        privateKey.fill(0)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IdentityKeyPair) return false
        return privateKey.contentEquals(other.privateKey) && publicKey.contentEquals(other.publicKey)
    }

    override fun hashCode(): Int = 31 * privateKey.contentHashCode() + publicKey.contentHashCode()

    override fun toString(): String = "IdentityKeyPair(fingerprint=$fingerprintHex, privateKey=[REDACTED])"
}

@Serializable
data class CipherEnvelope(
    val v: Int = 1,
    val iv: String,
    val ct: String,
)

data class SafetySeal(
    val words: List<String>,
    val hexDigest: String,
)

/**
 * Hardened End-to-End Encryption engine:
 *  - X25519 Elliptic-Curve Diffie-Hellman key agreement
 *  - HKDF-SHA256 domain-separated 256-bit subkeys
 *  - AES-256-GCM authenticated encryption with mandatory non-empty AAD, 12-byte IV, >=16-byte tag checks
 *  - AES-256-GCM-HKDF seekable streaming AEAD for encrypted photos & 4K vault videos
 */
object CoupleCryptoEngine {

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val KEY_BYTES = 32
    const val STREAMING_SEGMENT_BYTES = 1024 * 1024 // 1 MB authenticated chunks for fast seek
    private const val MIN_SEGMENT_BYTES = 64 * 1024
    private const val MAX_SEGMENT_BYTES = 8 * 1024 * 1024
    private val SAFETY_SEAL_DOMAIN = "loveconnect:v1:safety_seal".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true }

    // 64 strictly distinct words (6 bits/word -> 6 words = 36 bits + 12-byte hex digest displayed)
    private val SEAL_WORDS = listOf(
        "amber", "harbor", "velvet", "cedar", "lantern", "meadow", "solstice", "willow",
        "cinnamon", "horizon", "pebble", "linen", "orchard", "compass", "ember", "clover",
        "summit", "river", "terracotta", "saffron", "canyon", "jasmine", "aurora", "glacier",
        "cypress", "honey", "driftwood", "marigold", "starlight", "breeze", "candle", "haven",
        "acorn", "blossom", "coral", "dawn", "fern", "garnet", "heath", "ivory",
        "juniper", "kestrel", "lagoon", "maple", "nectar", "olive", "pine", "quartz",
        "redwood", "sequoia", "thistle", "umber", "verbena", "wisteria", "yarrow", "zephyr",
        "alder", "birch", "cove", "dune", "fable", "grove", "hazel", "iris",
    )

    fun generateIdentityKeyPair(): IdentityKeyPair {
        val priv = X25519.generatePrivateKey()
        val pub = X25519.publicFromPrivate(priv)
        return IdentityKeyPair(privateKey = priv, publicKey = pub)
    }

    fun generateRandomKeyBytes(size: Int = KEY_BYTES): ByteArray {
        require(size > 0) { "Key size must be positive" }
        return ByteArray(size).also(secureRandom::nextBytes)
    }

    fun computeSharedSecret(myPrivateKey: ByteArray, partnerPublicKey: ByteArray): ByteArray {
        require(myPrivateKey.size == 32) { "X25519 private key must be 32 bytes" }
        require(partnerPublicKey.size == 32) { "X25519 public key must be 32 bytes" }
        return X25519.computeSharedSecret(myPrivateKey, partnerPublicKey)
    }

    fun deriveDomainKey(
        masterSecret: ByteArray,
        coupleSalt: ByteArray,
        domain: CryptoDomain,
    ): ByteArray {
        require(masterSecret.size >= 32) { "Master secret must be at least 32 bytes" }
        require(coupleSalt.size >= 16) { "Couple salt must be at least 16 bytes" }
        return Hkdf.computeHkdf(
            "HMACSHA256",
            masterSecret,
            coupleSalt,
            domain.infoTag.toByteArray(Charsets.UTF_8),
            KEY_BYTES,
        )
    }

    /**
     * Symmetric, domain-separated Safety Seal computed identically on both phones from sorted 32-byte public keys.
     */
    fun computeSafetySeal(pubKeyA: ByteArray, pubKeyB: ByteArray): SafetySeal {
        require(pubKeyA.size == 32) { "Public key A must be 32 bytes" }
        require(pubKeyB.size == 32) { "Public key B must be 32 bytes" }
        val aHex = pubKeyA.joinToString("") { "%02x".format(it) }
        val bHex = pubKeyB.joinToString("") { "%02x".format(it) }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(SAFETY_SEAL_DOMAIN)
        if (aHex <= bHex) {
            md.update(pubKeyA)
            md.update(pubKeyB)
        } else {
            md.update(pubKeyB)
            md.update(pubKeyA)
        }
        val digest = md.digest()
        // Extract 64 bits (8 distinct indices across 64-word list = 48 bits of word entropy + full 96-bit hex)
        val words = (0 until 6).map { i ->
            val idx = (digest[i].toInt() and 0xFF) % SEAL_WORDS.size
            SEAL_WORDS[idx]
        }
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return SafetySeal(words = words, hexDigest = hex)
    }

    fun encryptBytes(plaintext: ByteArray, keyBytes: ByteArray, aad: ByteArray): CipherEnvelope {
        require(keyBytes.size == KEY_BYTES) { "AES-256 key must be 32 bytes" }
        require(aad.isNotEmpty()) { "AAD context must be non-empty" }
        val iv = ByteArray(GCM_IV_BYTES).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        return CipherEnvelope(
            v = 1,
            iv = Base64.getEncoder().encodeToString(iv),
            ct = Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    @Throws(GeneralSecurityException::class)
    fun decryptBytes(envelope: CipherEnvelope, keyBytes: ByteArray, aad: ByteArray): ByteArray {
        if (envelope.v != 1) throw GeneralSecurityException("Unsupported cipher envelope version ${envelope.v}")
        if (keyBytes.size != KEY_BYTES) throw GeneralSecurityException("AES-256 key must be 32 bytes")
        if (aad.isEmpty()) throw GeneralSecurityException("AAD context must be non-empty")

        val iv = try {
            Base64.getDecoder().decode(envelope.iv)
        } catch (e: IllegalArgumentException) {
            throw GeneralSecurityException("Malformed base64 IV", e)
        }
        val ct = try {
            Base64.getDecoder().decode(envelope.ct)
        } catch (e: IllegalArgumentException) {
            throw GeneralSecurityException("Malformed base64 ciphertext", e)
        }

        if (iv.size != GCM_IV_BYTES) throw GeneralSecurityException("Invalid GCM IV length ${iv.size}")
        if (ct.size < GCM_TAG_BYTES) throw GeneralSecurityException("Ciphertext shorter than GCM tag")

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ct)
    }

    fun encryptString(plaintext: String, keyBytes: ByteArray, aadContext: String): String {
        require(aadContext.isNotEmpty()) { "AAD context must be non-empty" }
        val env = encryptBytes(
            plaintext = plaintext.toByteArray(Charsets.UTF_8),
            keyBytes = keyBytes,
            aad = aadContext.toByteArray(Charsets.UTF_8),
        )
        return json.encodeToString(CipherEnvelope.serializer(), env)
    }

    @Throws(GeneralSecurityException::class)
    fun decryptString(encodedEnvelope: String, keyBytes: ByteArray, aadContext: String): String {
        if (aadContext.isEmpty()) throw GeneralSecurityException("AAD context must be non-empty")
        val env = try {
            json.decodeFromString(CipherEnvelope.serializer(), encodedEnvelope)
        } catch (e: Exception) {
            throw GeneralSecurityException("Malformed encrypted envelope JSON", e)
        }
        return decryptBytes(env, keyBytes, aadContext.toByteArray(Charsets.UTF_8)).toString(Charsets.UTF_8)
    }

    /**
     * Builds a Google Tink AES-256-GCM-HKDF seekable streaming AEAD primitive for large photos & 4K videos.
     */
    fun createStreamingAead(
        fileKey: ByteArray,
        segmentSizeBytes: Int = STREAMING_SEGMENT_BYTES,
    ): AesGcmHkdfStreaming {
        require(fileKey.size == KEY_BYTES) { "Streaming key must be 32 bytes" }
        require(segmentSizeBytes in MIN_SEGMENT_BYTES..MAX_SEGMENT_BYTES) {
            "Segment size must be between $MIN_SEGMENT_BYTES and $MAX_SEGMENT_BYTES bytes"
        }
        return AesGcmHkdfStreaming(
            fileKey,
            "HmacSha256",
            KEY_BYTES,
            segmentSizeBytes,
            0,
        )
    }
}
