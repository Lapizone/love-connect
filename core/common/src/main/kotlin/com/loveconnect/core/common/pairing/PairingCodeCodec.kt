package com.loveconnect.core.common.pairing

import java.security.SecureRandom

data class PairingQrPayload(
    val code: String,
    val publicKeyFingerprint: String,
)

/**
 * Generates and parses high-entropy Crockford Base32 partner pairing codes (XXXX-XXXX)
 * and QR payloads embedding the initiator's X25519 identity key fingerprint for OOB verification.
 */
object PairingCodeCodec {

    // Crockford Base32 excluding confusing glyphs (0, 1, I, L, O, U)
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val CODE_LENGTH = 8
    private const val SCHEME_PREFIX = "loveconnect://pair?"

    private val secureRandom = SecureRandom()

    fun generateCode(): String {
        val raw = buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) {
                append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
            }
        }
        return "${raw.substring(0, 4)}-${raw.substring(4, 8)}"
    }

    fun normalizeCode(input: String): String? {
        val stripped = input.uppercase().filter { it.isLetterOrDigit() }
        if (stripped.length != CODE_LENGTH) return null
        if (stripped.any { it !in ALPHABET }) return null
        return "${stripped.substring(0, 4)}-${stripped.substring(4, 8)}"
    }

    fun encodeQrPayload(code: String, publicKeyFingerprint: String): String {
        val normalized = requireNotNull(normalizeCode(code)) { "Invalid pairing code format" }
        val cleanFp = publicKeyFingerprint.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }
        require(cleanFp.length in 16..64) { "Fingerprint must be 16..64 hex characters" }
        return "${SCHEME_PREFIX}v=1&c=$normalized&fp=$cleanFp"
    }

    fun parseQrPayload(raw: String): PairingQrPayload? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(SCHEME_PREFIX)) return null
        val query = trimmed.removePrefix(SCHEME_PREFIX)
        val params = query.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx) to part.substring(idx + 1)
        }.toMap()

        if (params["v"] != "1") return null
        val normalizedCode = params["c"]?.let(::normalizeCode) ?: return null
        val fp = params["fp"]?.lowercase() ?: return null
        if (fp.length !in 16..64 || fp.any { it !in '0'..'9' && it !in 'a'..'f' }) return null

        return PairingQrPayload(
            code = normalizedCode,
            publicKeyFingerprint = fp,
        )
    }
}
