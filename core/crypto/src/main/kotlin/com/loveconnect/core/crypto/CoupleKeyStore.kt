package com.loveconnect.core.crypto

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class PairedKeyMaterial(
    val coupleId: String,
    private val myPrivateKey: ByteArray,
    val myPublicKey: ByteArray,
    val partnerPublicKey: ByteArray,
    private val coupleSalt: ByteArray,
) {
    private val masterSecret: ByteArray by lazy {
        CoupleCryptoEngine.computeSharedSecret(myPrivateKey, partnerPublicKey)
    }

    private val domainKeyCache = java.util.concurrent.ConcurrentHashMap<CryptoDomain, ByteArray>()

    fun keyFor(domain: CryptoDomain): ByteArray =
        domainKeyCache.getOrPut(domain) {
            CoupleCryptoEngine.deriveDomainKey(masterSecret, coupleSalt, domain)
        }.copyOf()

    val safetySeal: SafetySeal by lazy {
        CoupleCryptoEngine.computeSafetySeal(myPublicKey, partnerPublicKey)
    }

    fun wipe() {
        myPrivateKey.fill(0)
        coupleSalt.fill(0)
        domainKeyCache.values.forEach { it.fill(0) }
        domainKeyCache.clear()
    }

    override fun toString(): String =
        "PairedKeyMaterial(coupleId=$coupleId, safetySeal=${safetySeal.words.joinToString("-")}, secrets=[REDACTED])"
}

/**
 * Thread-safe hardware-backed Android Keystore persistence for the couple's X25519 identity private key,
 * partner public key, and couple HKDF salt.
 *  - Batches multi-slot updates into a single atomic SharedPreferences commit.
 *  - Caches loaded `PairedKeyMaterial` in memory to prevent redundant Keystore IPCs on every sync write.
 *  - Rejects invalid coupleId format, self-pairing, and malformed IV lengths.
 */
class CoupleKeyStore(private val context: Context) {

    companion object {
        private const val KEYSTORE_ALIAS = "love_connect_e2ee_wrap_key_v1"
        private const val PREF_NAME = "lc_e2ee_key_material"
        private const val AAD_PREFIX = "loveconnect:v1:e2ee_keystore:"
        private val COUPLE_ID_REGEX = Regex("^[A-Za-z0-9_-]{8,64}$")
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    @Volatile
    private var cachedIdentity: IdentityKeyPair? = null

    @Volatile
    private var cachedPaired: PairedKeyMaterial? = null

    fun getOrCreateMyIdentity(): IdentityKeyPair {
        cachedIdentity?.let { return it }
        synchronized(lock) {
            cachedIdentity?.let { return it }
            val existingPriv = unwrapBytes("my_priv")
            val existingPub = unwrapBytes("my_pub")
            if (existingPriv != null && existingPub != null && existingPriv.size == 32 && existingPub.size == 32) {
                return IdentityKeyPair(existingPriv, existingPub).also { cachedIdentity = it }
            }
            val fresh = CoupleCryptoEngine.generateIdentityKeyPair()
            val editor = prefs.edit()
            stageWrap(editor, "my_priv", fresh.privateKey)
            stageWrap(editor, "my_pub", fresh.publicKey)
            check(editor.commit()) { "Failed to atomically persist identity keypair" }
            cachedIdentity = fresh
            return fresh
        }
    }

    fun savePairedMaterial(
        coupleId: String,
        partnerPublicKey: ByteArray,
        coupleSalt: ByteArray,
    ): PairedKeyMaterial = synchronized(lock) {
        require(COUPLE_ID_REGEX.matches(coupleId)) { "Invalid coupleId format" }
        require(partnerPublicKey.size == 32) { "Partner public key must be 32 bytes" }
        require(coupleSalt.size >= 16) { "Couple salt must be >= 16 bytes" }
        val me = getOrCreateMyIdentity()
        require(!partnerPublicKey.contentEquals(me.publicKey)) { "Cannot pair with your own public key" }

        val editor = prefs.edit()
        stageWrap(editor, "partner_pub", partnerPublicKey)
        stageWrap(editor, "couple_salt", coupleSalt)
        editor.putString("couple_id", coupleId)
        check(editor.commit()) { "Failed to atomically persist paired key material" }

        cachedPaired?.wipe()
        val material = PairedKeyMaterial(
            coupleId = coupleId,
            myPrivateKey = me.privateKey.copyOf(),
            myPublicKey = me.publicKey.copyOf(),
            partnerPublicKey = partnerPublicKey.copyOf(),
            coupleSalt = coupleSalt.copyOf(),
        )
        cachedPaired = material
        material
    }

    fun loadPairedMaterial(): PairedKeyMaterial? {
        cachedPaired?.let { return it }
        synchronized(lock) {
            cachedPaired?.let { return it }
            val coupleId = prefs.getString("couple_id", null)?.takeIf { COUPLE_ID_REGEX.matches(it) } ?: return null
            val myPriv = unwrapBytes("my_priv") ?: return null
            val myPub = unwrapBytes("my_pub") ?: return null
            val partnerPub = unwrapBytes("partner_pub") ?: return null
            val salt = unwrapBytes("couple_salt") ?: return null
            if (myPriv.size != 32 || myPub.size != 32 || partnerPub.size != 32 || salt.size < 16) return null
            return PairedKeyMaterial(coupleId, myPriv, myPub, partnerPub, salt).also { cachedPaired = it }
        }
    }

    private fun stageWrap(editor: SharedPreferences.Editor, slot: String, plaintext: ByteArray) {
        val key = getOrCreateWrapKey()
        val aad = "$AAD_PREFIX${context.packageName}:$slot".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad)
        val ct = cipher.doFinal(plaintext)
        editor.putString("${slot}_ct", Base64.encodeToString(ct, Base64.NO_WRAP))
        editor.putString("${slot}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
    }

    private fun unwrapBytes(slot: String): ByteArray? {
        val ctB64 = prefs.getString("${slot}_ct", null) ?: return null
        val ivB64 = prefs.getString("${slot}_iv", null) ?: return null
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        if (iv.size != 12) return null
        val key = getOrCreateWrapKey()
        val aad = "$AAD_PREFIX${context.packageName}:$slot".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(Base64.decode(ctB64, Base64.NO_WRAP))
    }

    private fun getOrCreateWrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        fun buildSpec(strongBox: Boolean): KeyGenParameterSpec {
            val b = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
            if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                b.setIsStrongBoxBacked(true)
            }
            return b.build()
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                gen.init(buildSpec(true))
                gen.generateKey()
            } catch (_: StrongBoxUnavailableException) {
                gen.init(buildSpec(false))
                gen.generateKey()
            } catch (_: ProviderException) {
                gen.init(buildSpec(false))
                gen.generateKey()
            }
        } else {
            gen.init(buildSpec(false))
            gen.generateKey()
        }
    }
}
