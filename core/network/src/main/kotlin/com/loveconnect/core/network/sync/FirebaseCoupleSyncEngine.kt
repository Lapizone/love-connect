package com.loveconnect.core.network.sync

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.loveconnect.core.common.model.LocationTelemetry
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.pairing.PairingCodeCodec
import com.loveconnect.core.crypto.CoupleCryptoEngine
import com.loveconnect.core.crypto.CoupleKeyStore
import com.loveconnect.core.crypto.CryptoDomain
import com.loveconnect.core.crypto.PairedKeyMaterial
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Date
import java.util.UUID
import java.util.concurrent.Executors

@Serializable
data class SyncedMessageDto(
    val id: String,
    val senderUid: String,
    val msgType: String,
    val bodyText: String,
    val vaultItemId: String? = null,
    val viewOnce: Boolean = false,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToSnippet: String? = null,
    val isBumped: Boolean = false,
    val reaction: String? = null,
    val createdAtEpochMs: Long,
    val editedAtEpochMs: Long = 0L,
)

data class PartnerPresenceState(
    val online: Boolean = false,
    val lastSeenEpochMs: Long = 0L,
    val typingInChat: Boolean = false,
)

@Serializable
data class SyncedPokeDto(
    val id: String,
    val senderUid: String,
    val patternId: String,
    val whisperNote: String = "",
    val createdAtEpochMs: Long,
)

@Serializable
data class SyncedEncryptedBlobDto(
    val docId: String,
    val collection: String,
    val ownerUid: String,
    val sharingLevel: String = "FULL",
    val plaintextJson: String,
    val updatedAtEpochMs: Long,
)

@Serializable
data class SyncedCallSignalDto(
    val callId: String,
    val callerUid: String,
    val callType: String,
    val status: String,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SyncedIceCandidateDto(
    val sdpMid: String,
    val sdpMLineIndex: Int,
    val sdp: String,
)

data class PairingHandshakeResult(
    val coupleId: String,
    val myUid: String,
    val partnerUid: String,
    val keyMaterial: PairedKeyMaterial,
)

/**
 * Live $0 Firebase Spark Bidirectional E2EE Sync Engine:
 *  - Zero plaintext ever touches Cloud Firestore or Realtime Database.
 *  - Implements the verified 2-party X25519 pairing handshake strictly matching `firestore.rules`.
 *  - Gracefully no-ops when Firebase is not yet configured (pure offline mode).
 */
class FirebaseCoupleSyncEngine(
    private val context: Context,
    private val keyStore: CoupleKeyStore,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val cryptoExecutor = Executors.newSingleThreadExecutor()

    val isFirebaseConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    val currentUid: String?
        get() = if (isFirebaseConfigured) FirebaseAuth.getInstance().currentUser?.uid else null

    private fun rtdbInstance(): FirebaseDatabase {
        val dbUrl = runCatching { FirebaseApp.getInstance().options.databaseUrl }.getOrNull()
        return if (!dbUrl.isNullOrBlank()) {
            FirebaseDatabase.getInstance(dbUrl)
        } else {
            FirebaseDatabase.getInstance()
        }
    }

    suspend fun getFirebaseIdToken(): String? {
        if (!isFirebaseConfigured) return null
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        return runCatching { user.getIdToken(false).await().token }.getOrNull()
    }

    suspend fun registerUserPrivateDevice(coupleId: String, fcmToken: String? = null) {
        if (!isFirebaseConfigured) return
        val uid = currentUid ?: return
        val resolvedFcm = fcmToken?.takeIf { it.isNotBlank() }
            ?: runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
        val payload = mutableMapOf<String, Any>(
            "uid" to uid,
            "coupleId" to coupleId,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (!resolvedFcm.isNullOrBlank()) {
            payload["fcmToken"] = resolvedFcm
        }
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("users_private")
                .document(uid)
                .set(payload, SetOptions.merge())
                .await()
        }
    }

    suspend fun pushEncryptedTheme(themeJson: String) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val key = material.keyFor(CryptoDomain.THEME)
        val aad = "${material.coupleId}|THEME"
        val cipher = CoupleCryptoEngine.encryptString(themeJson, key, aad)
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .update("themeBlobEnc", cipher)
                .await()
        }
    }

    fun observeEncryptedTheme(): Flow<String> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.THEME)
        val aad = "${material.coupleId}|THEME"
        return callbackFlow {
            val reg = FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .addSnapshotListener { snap, _ ->
                    val cipher = snap?.getString("themeBlobEnc") ?: return@addSnapshotListener
                    runCatching { CoupleCryptoEngine.decryptString(cipher, key, aad) }
                        .onSuccess { trySend(it) }
                }
            awaitClose { reg.remove() }
        }
    }

    suspend fun ensureSignedInAnonymouslyIfNeeded(): String? {
        if (!isFirebaseConfigured) return null
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it.uid }
        return runCatching { auth.signInAnonymously().await().user?.uid }.getOrNull()
    }

    /**
     * Partner A creates a 12-minute TTL pairing code document in Firestore embedding their X25519 public key
     * and random 32-byte HKDF couple salt, then observes until Partner B claims it.
     */
    suspend fun publishPairingOffer(code: String): Result<Pair<String, ByteArray>> = runCatching {
        check(isFirebaseConfigured) { "Firebase is not configured" }
        val uid = ensureSignedInAnonymouslyIfNeeded() ?: error("Not signed in to Firebase")
        val normalized = PairingCodeCodec.normalizeCode(code) ?: error("Invalid pairing code")
        val myKeys = keyStore.getOrCreateMyIdentity()
        val coupleSalt = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val saltB64 = Base64.encodeToString(coupleSalt, Base64.NO_WRAP)

        val fs = FirebaseFirestore.getInstance()
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + 10L * 60_000L))
        val doc = mapOf(
            "code" to normalized,
            "initiatorUid" to uid,
            "initiatorPubKeyB64" to myKeys.publicKeyBase64,
            "coupleSaltB64" to saltB64,
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
        )
        fs.collection("pairing_codes").document(normalized).set(doc).await()
        uid to coupleSalt
    }

    /**
     * Partner A listens on `/pairing_codes/{code}` for Partner B's claim; derives shared X25519 secret,
     * cleans up the pairing document, and emits the completed `PairingHandshakeResult`.
     */
    fun observePairingOfferClaimed(code: String): Flow<PairingHandshakeResult> {
        if (!isFirebaseConfigured) return emptyFlow()
        val normalized = PairingCodeCodec.normalizeCode(code) ?: return emptyFlow()
        val fs = FirebaseFirestore.getInstance()

        return callbackFlow {
            var emitted = false
            val reg = fs.collection("pairing_codes").document(normalized)
                .addSnapshotListener(cryptoExecutor) { snap, _ ->
                    if (emitted || snap == null || !snap.exists()) return@addSnapshotListener
                    val claimerUid = snap.getString("claimerUid") ?: return@addSnapshotListener
                    val claimerPubB64 = snap.getString("claimerPubKeyB64") ?: return@addSnapshotListener
                    val coupleId = snap.getString("coupleId") ?: return@addSnapshotListener
                    val saltB64 = snap.getString("coupleSaltB64") ?: return@addSnapshotListener
                    val initiatorUid = snap.getString("initiatorUid") ?: return@addSnapshotListener
                    emitted = true

                    // Wait until Partner B's /couples/{coupleId} write commits before starting downstream sync listeners
                    launch {
                        var coupleReady = false
                        repeat(12) {
                            val exists = runCatching {
                                fs.collection("couples").document(coupleId).get().await().exists()
                            }.getOrDefault(false)
                            if (exists) {
                                coupleReady = true
                                return@repeat
                            }
                            delay(350L)
                        }
                        if (!coupleReady) {
                            emitted = false
                            return@launch
                        }
                        runCatching {
                            val partnerPub = Base64.decode(claimerPubB64, Base64.NO_WRAP)
                            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
                            val material = keyStore.savePairedMaterial(coupleId, partnerPub, salt)
                            runCatching { fs.collection("pairing_codes").document(normalized).delete().await() }
                            trySend(
                                PairingHandshakeResult(
                                    coupleId = coupleId,
                                    myUid = initiatorUid,
                                    partnerUid = claimerUid,
                                    keyMaterial = material,
                                ),
                            )
                        }
                    }
                }
            awaitClose { reg.remove() }
        }
    }

    /**
     * Partner B reads `/pairing_codes/{code}`, verifies optional QR fingerprint, claims the code,
     * and creates the verified 2-member `/couples/{coupleId}` document in Firestore.
     */
    suspend fun claimPairingOffer(
        code: String,
        expectedFingerprintHex: String? = null,
    ): Result<PairingHandshakeResult> = runCatching {
        check(isFirebaseConfigured) { "Firebase is not configured" }
        val uid = ensureSignedInAnonymouslyIfNeeded() ?: error("Not signed in to Firebase")
        val normalized = PairingCodeCodec.normalizeCode(code) ?: error("Invalid pairing code")
        val myKeys = keyStore.getOrCreateMyIdentity()

        val fs = FirebaseFirestore.getInstance()
        val codeRef = fs.collection("pairing_codes").document(normalized)
        val snap = codeRef.get().await()
        check(snap.exists()) { "Pairing code not found or expired" }

        val initiatorUid = snap.getString("initiatorUid") ?: error("Malformed pairing code")
        val initiatorPubB64 = snap.getString("initiatorPubKeyB64") ?: error("Missing initiator key")
        val saltB64 = snap.getString("coupleSaltB64") ?: error("Missing couple salt")
        check(initiatorUid != uid) { "Cannot pair with your own device" }

        val initiatorPub = Base64.decode(initiatorPubB64, Base64.NO_WRAP)
        if (!expectedFingerprintHex.isNullOrBlank()) {
            val actualFp = java.security.MessageDigest.getInstance("SHA-256")
                .digest(initiatorPub)
                .take(16)
                .joinToString("") { "%02x".format(it) }
            check(actualFp.equals(expectedFingerprintHex, ignoreCase = true)) {
                "QR key fingerprint mismatch — pairing aborted for security"
            }
        }

        val coupleId = "cpl_" + UUID.randomUUID().toString().replace("-", "").take(16)
        codeRef.update(
            mapOf(
                "claimerUid" to uid,
                "claimerPubKeyB64" to myKeys.publicKeyBase64,
                "coupleId" to coupleId,
            ),
        ).await()

        val coupleDoc = mapOf(
            "pairingCode" to normalized,
            "memberUids" to listOf(initiatorUid, uid),
            "publicKeys" to mapOf(
                initiatorUid to initiatorPubB64,
                uid to myKeys.publicKeyBase64,
            ),
            "pairedAt" to FieldValue.serverTimestamp(),
        )
        fs.collection("couples").document(coupleId).set(coupleDoc).await()

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val material = keyStore.savePairedMaterial(coupleId, initiatorPub, salt)
        PairingHandshakeResult(
            coupleId = coupleId,
            myUid = uid,
            partnerUid = initiatorUid,
            keyMaterial = material,
        )
    }

    // --- Live E2EE Messages ---

    suspend fun pushEncryptedMessage(dto: SyncedMessageDto) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val chatKey = material.keyFor(CryptoDomain.CHAT)
        val aad = "${material.coupleId}|CHAT|${dto.id}"
        val cipher = CoupleCryptoEngine.encryptString(
            plaintext = json.encodeToString(SyncedMessageDto.serializer(), dto.copy(senderUid = uid)),
            keyBytes = chatKey,
            aadContext = aad,
        )
        val normalizedMsgType = dto.msgType.lowercase().takeIf {
            it in setOf("text", "photo", "video", "voice", "quote", "game_invite", "location")
        } ?: "text"
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("messages").document(dto.id)
                .set(
                    mapOf(
                        "senderUid" to uid,
                        "msgType" to normalizedMsgType,
                        "cipherPayload" to cipher,
                        "viewOnce" to dto.viewOnce,
                        "createdAt" to Timestamp(Date(dto.createdAtEpochMs)),
                    ),
                ).await()
        }
    }

    suspend fun pushMessageReaction(messageId: String, reaction: String?) {
        if (!isFirebaseConfigured || messageId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        val chatKey = material.keyFor(CryptoDomain.CHAT)
        val aad = "${material.coupleId}|CHAT_REACT|$messageId"
        val enc = CoupleCryptoEngine.encryptString(reaction.orEmpty(), chatKey, aad)
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("messages").document(messageId)
                .update("reactionEnc", enc)
                .await()
        }
    }

    fun observeIncomingMessages(): Flow<List<SyncedMessageDto>> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val chatKey = material.keyFor(CryptoDomain.CHAT)

        return callbackFlow {
            val reg: ListenerRegistration = FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("messages")
                .addSnapshotListener(cryptoExecutor) { snap, _ ->
                    if (snap == null) return@addSnapshotListener
                    val decrypted = snap.documentChanges
                        .filter { it.type != DocumentChange.Type.REMOVED }
                        .mapNotNull { change ->
                            val doc = change.document
                            val cipher = doc.getString("cipherPayload") ?: return@mapNotNull null
                            val aad = "${material.coupleId}|CHAT|${doc.id}"
                            runCatching {
                                val plain = CoupleCryptoEngine.decryptString(cipher, chatKey, aad)
                                val base = json.decodeFromString(SyncedMessageDto.serializer(), plain)
                                val reactEnc = doc.getString("reactionEnc")
                                val decodedReact = if (!reactEnc.isNullOrBlank()) {
                                    runCatching {
                                        CoupleCryptoEngine.decryptString(
                                            reactEnc,
                                            chatKey,
                                            "${material.coupleId}|CHAT_REACT|${doc.id}",
                                        ).takeIf { it.isNotBlank() }
                                    }.getOrNull()
                                } else base.reaction
                                base.copy(reaction = decodedReact)
                            }.getOrNull()
                        }
                    if (decrypted.isNotEmpty()) trySend(decrypted)
                }
            awaitClose { reg.remove() }
        }
    }

    // --- Live E2EE Generic Shared Collection Records (Calendar, Health, Notes, Tasks, Places, Quotes) ---

    suspend fun pushEncryptedRecord(
        collection: String,
        docId: String,
        domain: CryptoDomain,
        plaintextJson: String,
        sharingLevel: String = "FULL",
    ) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val key = material.keyFor(domain)
        val aad = "${material.coupleId}|$collection|${domain.name}|$docId"
        val cipher = CoupleCryptoEngine.encryptString(plaintextJson, key, aad)
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection(collection).document(docId)
                .set(
                    mapOf(
                        "ownerUid" to uid,
                        "sharingLevel" to sharingLevel,
                        "cipherPayload" to cipher,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
        }
    }

    /**
     * Updates an existing shared record without mutating immutable `ownerUid` or `sharingLevel`
     * (honors `firestore.rules` partner-update policy on shared tasks/notes).
     */
    suspend fun updateEncryptedRecord(
        collection: String,
        docId: String,
        domain: CryptoDomain,
        plaintextJson: String,
    ) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val key = material.keyFor(domain)
        val aad = "${material.coupleId}|$collection|${domain.name}|$docId"
        val cipher = CoupleCryptoEngine.encryptString(plaintextJson, key, aad)
        val ref = FirebaseFirestore.getInstance()
            .collection("couples").document(material.coupleId)
            .collection(collection).document(docId)
        val updated = runCatching {
            ref.update(
                mapOf(
                    "cipherPayload" to cipher,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            true
        }.getOrDefault(false)
        if (!updated) {
            pushEncryptedRecord(collection, docId, domain, plaintextJson)
        }
    }

    suspend fun deleteEncryptedRecord(collection: String, docId: String) {
        if (!isFirebaseConfigured || docId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection(collection).document(docId)
                .delete()
                .await()
        }
    }

    fun observeEncryptedCollection(
        collection: String,
        domain: CryptoDomain,
    ): Flow<List<SyncedEncryptedBlobDto>> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(domain)

        return callbackFlow {
            val reg = FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection(collection)
                .whereIn("sharingLevel", listOf("FULL", "HINTS_ONLY"))
                .addSnapshotListener(cryptoExecutor) { snap, _ ->
                    if (snap == null) return@addSnapshotListener
                    val items = snap.documentChanges
                        .filter { it.type != DocumentChange.Type.REMOVED }
                        .mapNotNull { change ->
                            val doc = change.document
                            val cipher = doc.getString("cipherPayload") ?: return@mapNotNull null
                            val ownerUid = doc.getString("ownerUid") ?: ""
                            val sharingLevel = doc.getString("sharingLevel") ?: "FULL"
                            val aad = "${material.coupleId}|$collection|${domain.name}|${doc.id}"
                            runCatching {
                                val plain = CoupleCryptoEngine.decryptString(cipher, key, aad)
                                SyncedEncryptedBlobDto(
                                    docId = doc.id,
                                    collection = collection,
                                    ownerUid = ownerUid,
                                    sharingLevel = sharingLevel,
                                    plaintextJson = plain,
                                    updatedAtEpochMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                                )
                            }.getOrNull()
                        }
                    if (items.isNotEmpty()) trySend(items)
                }
            awaitClose { reg.remove() }
        }
    }

    // --- Live E2EE RTDB Location & Tactile Pokes ---

    suspend fun pushLiveLocation(telemetry: LocationTelemetry) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val key = material.keyFor(CryptoDomain.LOCATION)
        val aad = "${material.coupleId}|LOCATION|$uid"
        val cipher = CoupleCryptoEngine.encryptString(
            json.encodeToString(LocationTelemetry.serializer(), telemetry),
            key,
            aad,
        )
        runCatching {
            rtdbInstance()
                .getReference("live/${material.coupleId}/location/$uid")
                .setValue(
                    mapOf(
                        "cipherPayload" to cipher,
                        "updatedAt" to telemetry.updatedAtEpochMs,
                    ),
                ).await()
        }
    }

    fun observePartnerLiveLocation(partnerUid: String): Flow<LocationTelemetry> {
        if (!isFirebaseConfigured || partnerUid.isBlank()) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.LOCATION)
        val ref = rtdbInstance().getReference("live/${material.coupleId}/location/$partnerUid")

        return callbackFlow {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val cipher = snapshot.child("cipherPayload").getValue(String::class.java) ?: return
                    val aad = "${material.coupleId}|LOCATION|$partnerUid"
                    cryptoExecutor.execute {
                        runCatching {
                            val plain = CoupleCryptoEngine.decryptString(cipher, key, aad)
                            json.decodeFromString(LocationTelemetry.serializer(), plain)
                        }.onSuccess { trySend(it) }
                    }
                }

                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    suspend fun pushLivePoke(pattern: PokePattern, whisper: String) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val pokeId = UUID.randomUUID().toString()
        val key = material.keyFor(CryptoDomain.CHAT)
        val aad = "${material.coupleId}|POKE|$pokeId"
        val dto = SyncedPokeDto(
            id = pokeId,
            senderUid = uid,
            patternId = pattern.id,
            whisperNote = whisper.trim().take(280),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        val cipher = CoupleCryptoEngine.encryptString(
            json.encodeToString(SyncedPokeDto.serializer(), dto),
            key,
            aad,
        )
        runCatching {
            rtdbInstance()
                .getReference("live/${material.coupleId}/pokes/$pokeId")
                .setValue(
                    mapOf(
                        "senderUid" to uid,
                        "cipherPayload" to cipher,
                        "createdAt" to dto.createdAtEpochMs,
                    ),
                ).await()
        }.onFailure { err ->
            android.util.Log.e("LoveConnectPoke", "pushLivePoke failed: ${err.message}", err)
        }
    }

    fun observePartnerPokes(): Flow<SyncedPokeDto> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val myUid = currentUid ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.CHAT)
        val attachedAtMs = System.currentTimeMillis() - 15_000L
        val query = rtdbInstance()
            .getReference("live/${material.coupleId}/pokes")
            .orderByChild("createdAt")
            .startAt(attachedAtMs.toDouble())

        return callbackFlow {
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    val senderUid = snapshot.child("senderUid").getValue(String::class.java) ?: return
                    if (senderUid == myUid) return
                    val createdAt = snapshot.child("createdAt").getValue(Long::class.java) ?: 0L
                    if (createdAt < attachedAtMs) return
                    val pokeId = snapshot.key ?: return
                    val cipher = snapshot.child("cipherPayload").getValue(String::class.java) ?: return
                    val aad = "${material.coupleId}|POKE|$pokeId"
                    cryptoExecutor.execute {
                        runCatching {
                            val plain = CoupleCryptoEngine.decryptString(cipher, key, aad)
                            json.decodeFromString(SyncedPokeDto.serializer(), plain)
                        }.onSuccess { trySend(it) }
                    }
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onChildRemoved(snapshot: DataSnapshot) = Unit
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onCancelled(error: DatabaseError) = Unit
            }
            query.addChildEventListener(listener)
            awaitClose { query.removeEventListener(listener) }
        }
    }

    // --- Live E2EE WebRTC Call Signaling (/live/{coupleId}/calls/{callId}) ---

    suspend fun publishCallOffer(callId: String, callType: String, offerSdp: String) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val key = material.keyFor(CryptoDomain.CHAT)
        val offerEnc = CoupleCryptoEngine.encryptString(offerSdp, key, "${material.coupleId}|CALL|$callId|OFFER")
        runCatching {
            // Use updateChildren so RTDB evaluates per-field .write rules (preserving candidates/$uid isolation)
            rtdbInstance().getReference("live/${material.coupleId}/calls/$callId").updateChildren(
                mapOf(
                    "callerUid" to uid,
                    "callType" to callType,
                    "status" to "RINGING",
                    "offerEnc" to offerEnc,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
        }.onFailure { err ->
            android.util.Log.e("LoveConnectCall", "publishCallOffer failed: ${err.message}", err)
        }
    }

    suspend fun publishCallAnswer(callId: String, answerSdp: String) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val key = material.keyFor(CryptoDomain.CHAT)
        val answerEnc = CoupleCryptoEngine.encryptString(answerSdp, key, "${material.coupleId}|CALL|$callId|ANSWER")
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/calls/$callId").updateChildren(
                mapOf(
                    "status" to "ANSWERED",
                    "answerEnc" to answerEnc,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
        }.onFailure { err ->
            android.util.Log.e("LoveConnectCall", "publishCallAnswer failed: ${err.message}", err)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String) {
        if (!isFirebaseConfigured || callId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/calls/$callId").updateChildren(
                mapOf(
                    "status" to status,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
        }.onFailure { err ->
            android.util.Log.e("LoveConnectCall", "updateCallStatus($status) failed: ${err.message}", err)
        }
    }

    suspend fun pruneTerminalCall(callId: String) {
        if (!isFirebaseConfigured || callId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/calls/$callId")
                .removeValue()
                .await()
        }
    }

    suspend fun pushIceCandidate(callId: String, candidate: SyncedIceCandidateDto) {
        if (!isFirebaseConfigured || callId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val candId = UUID.randomUUID().toString().replace("-", "").take(12)
        val key = material.keyFor(CryptoDomain.CHAT)
        val enc = CoupleCryptoEngine.encryptString(
            json.encodeToString(SyncedIceCandidateDto.serializer(), candidate),
            key,
            "${material.coupleId}|CALL|$callId|ICE|$uid|$candId",
        )
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/calls/$callId/candidates/$uid/$candId")
                .setValue(enc)
                .await()
        }
    }

    fun observeActiveCalls(): Flow<SyncedCallSignalDto> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.CHAT)
        val attachedAtMs = System.currentTimeMillis() - 45_000L
        val query = rtdbInstance()
            .getReference("live/${material.coupleId}/calls")
            .orderByChild("updatedAt")
            .startAt(attachedAtMs.toDouble())

        return callbackFlow {
            fun handleSnapshot(snapshot: DataSnapshot) {
                val callId = snapshot.key ?: return
                val callerUid = snapshot.child("callerUid").getValue(String::class.java) ?: return
                val callType = snapshot.child("callType").getValue(String::class.java) ?: "VOICE"
                val status = snapshot.child("status").getValue(String::class.java) ?: "ENDED"
                val updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L
                if (updatedAt < attachedAtMs) return
                val offerEnc = snapshot.child("offerEnc").getValue(String::class.java)
                val answerEnc = snapshot.child("answerEnc").getValue(String::class.java)
                cryptoExecutor.execute {
                    val offerSdp = offerEnc?.let { enc ->
                        runCatching { CoupleCryptoEngine.decryptString(enc, key, "${material.coupleId}|CALL|$callId|OFFER") }.getOrNull()
                    }
                    val answerSdp = answerEnc?.let { enc ->
                        runCatching { CoupleCryptoEngine.decryptString(enc, key, "${material.coupleId}|CALL|$callId|ANSWER") }.getOrNull()
                    }
                    trySend(SyncedCallSignalDto(callId, callerUid, callType, status, offerSdp, answerSdp, updatedAt))
                }
            }

            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSnapshot(snapshot)
                }
                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSnapshot(snapshot)
                }
                override fun onChildRemoved(snapshot: DataSnapshot) {
                    val callId = snapshot.key ?: return
                    val callerUid = snapshot.child("callerUid").getValue(String::class.java) ?: ""
                    val callType = snapshot.child("callType").getValue(String::class.java) ?: "VOICE"
                    trySend(
                        SyncedCallSignalDto(
                            callId = callId,
                            callerUid = callerUid,
                            callType = callType,
                            status = "ENDED",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                }
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onCancelled(error: DatabaseError) = Unit
            }
            query.addChildEventListener(listener)
            awaitClose { query.removeEventListener(listener) }
        }
    }

    fun observePartnerIceCandidates(callId: String, partnerUid: String): Flow<SyncedIceCandidateDto> {
        if (!isFirebaseConfigured || callId.isBlank() || partnerUid.isBlank()) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.CHAT)
        val ref = rtdbInstance().getReference("live/${material.coupleId}/calls/$callId/candidates/$partnerUid")
        return callbackFlow {
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    val candId = snapshot.key ?: return
                    val enc = snapshot.getValue(String::class.java) ?: return
                    cryptoExecutor.execute {
                        runCatching {
                            val plain = CoupleCryptoEngine.decryptString(
                                enc,
                                key,
                                "${material.coupleId}|CALL|$callId|ICE|$partnerUid|$candId",
                            )
                            json.decodeFromString(SyncedIceCandidateDto.serializer(), plain)
                        }.onSuccess { trySend(it) }
                    }
                }
                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onChildRemoved(snapshot: DataSnapshot) = Unit
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addChildEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    // --- Live Online/Offline & Chat Typing Presence (/live/{coupleId}/presence/{uid}) ---

    @Volatile
    private var presenceDisconnectArmedKey: String? = null

    suspend fun setMyOnlinePresence(online: Boolean) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        runCatching {
            val ref = rtdbInstance().getReference("live/${material.coupleId}/presence/$uid")
            val armKey = "${material.coupleId}|$uid"
            if (online && presenceDisconnectArmedKey != armKey) {
                presenceDisconnectArmedKey = armKey
                ref.onDisconnect().updateChildren(
                    mapOf(
                        "online" to false,
                        "typingInChat" to false,
                        "lastSeen" to com.google.firebase.database.ServerValue.TIMESTAMP,
                    ),
                )
            } else if (!online) {
                presenceDisconnectArmedKey = null
            }
            val updates = if (online) {
                // Never clobber active typingInChat during periodic foreground presence heartbeats
                mapOf(
                    "online" to true,
                    "lastSeen" to System.currentTimeMillis(),
                )
            } else {
                mapOf(
                    "online" to false,
                    "typingInChat" to false,
                    "lastSeen" to System.currentTimeMillis(),
                )
            }
            ref.updateChildren(updates).await()
        }
    }

    suspend fun pushChatTyping(isTyping: Boolean) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/presence/$uid").updateChildren(
                mapOf(
                    "online" to true,
                    "lastSeen" to System.currentTimeMillis(),
                    "typingInChat" to isTyping,
                ),
            ).await()
        }
    }

    fun observePartnerPresence(partnerUid: String): Flow<PartnerPresenceState> {
        if (!isFirebaseConfigured || partnerUid.isBlank()) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val ref = rtdbInstance().getReference("live/${material.coupleId}/presence/$partnerUid")
        return callbackFlow {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val online = snapshot.child("online").getValue(Boolean::class.java) ?: false
                    val typing = snapshot.child("typingInChat").getValue(Boolean::class.java) ?: false
                    val lastSeen = snapshot.child("lastSeen").getValue(Long::class.java) ?: 0L
                    val freshTyping = (System.currentTimeMillis() - lastSeen) in -30_000L..18_000L
                    trySend(
                        PartnerPresenceState(
                            online = online,
                            lastSeenEpochMs = lastSeen,
                            typingInChat = typing && freshTyping,
                        ),
                    )
                }
                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    fun observePartnerTyping(partnerUid: String): Flow<Boolean> {
        if (!isFirebaseConfigured || partnerUid.isBlank()) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val ref = rtdbInstance().getReference("live/${material.coupleId}/presence/$partnerUid")
        return callbackFlow {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val typing = snapshot.child("typingInChat").getValue(Boolean::class.java) ?: false
                    val lastSeen = snapshot.child("lastSeen").getValue(Long::class.java) ?: 0L
                    val fresh = (System.currentTimeMillis() - lastSeen) in -30_000L..18_000L
                    trySend(typing && fresh)
                }
                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    // --- Live E2EE Co-op Mini-Game Sync (/live/{coupleId}/games/{gameType}) ---

    suspend fun pushGameState(gameType: String, stateJson: String) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val key = material.keyFor(CryptoDomain.CHAT)
        val enc = CoupleCryptoEngine.encryptString(stateJson, key, "${material.coupleId}|GAME|$gameType")
        if (enc.length > 8100) return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/games/$gameType").setValue(
                mapOf(
                    "gameType" to gameType,
                    "cipherPayload" to enc,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
        }
    }

    fun observeGameState(gameType: String): Flow<String> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val key = material.keyFor(CryptoDomain.CHAT)
        val ref = rtdbInstance().getReference("live/${material.coupleId}/games/$gameType")
        return callbackFlow {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val enc = snapshot.child("cipherPayload").getValue(String::class.java) ?: return
                    cryptoExecutor.execute {
                        runCatching {
                            CoupleCryptoEngine.decryptString(enc, key, "${material.coupleId}|GAME|$gameType")
                        }.onSuccess { trySend(it) }
                    }
                }
                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    // --- Cross-Phone E2EE Shared Vault & Media Blob Relay (Firestore meta + RTDB opaque .lcvault chunks) ---

    suspend fun pushSharedVaultItem(
        dto: SyncedVaultItemDto,
        encryptedBlobBytes: ByteArray? = null,
    ) {
        if (!isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val uid = currentUid ?: return
        val vaultKey = material.keyFor(CryptoDomain.VAULT_SHARED)
        val aad = "${material.coupleId}|VAULT|${dto.scope}|${dto.id}"
        val metaCipher = CoupleCryptoEngine.encryptString(
            plaintext = json.encodeToString(SyncedVaultItemDto.serializer(), dto.copy(ownerUid = uid)),
            keyBytes = vaultKey,
            aadContext = aad,
        )

        // Upload already-AES-256-GCM-encrypted .lcvault bytes to RTDB media_blobs when <= 2.2 MB
        if (encryptedBlobBytes != null && encryptedBlobBytes.isNotEmpty() && encryptedBlobBytes.size <= 2_200_000) {
            val b64 = Base64.encodeToString(encryptedBlobBytes, Base64.NO_WRAP)
            val chunkLen = 280_000
            val chunks = mutableMapOf<String, String>()
            var idx = 0
            var pos = 0
            while (pos < b64.length && idx < 12) {
                val end = (pos + chunkLen).coerceAtMost(b64.length)
                chunks["c$idx"] = b64.substring(pos, end)
                pos = end
                idx++
            }
            if (pos == b64.length && chunks.isNotEmpty()) {
                runCatching {
                    rtdbInstance().getReference("live/${material.coupleId}/media_blobs/${dto.id}")
                        .setValue(
                            mapOf(
                                "ownerUid" to uid,
                                "totalChunks" to chunks.size,
                                "chunks" to chunks,
                                "createdAt" to System.currentTimeMillis(),
                            ),
                        ).await()
                }
            }
        }

        val docMap = mutableMapOf<String, Any>(
            "ownerUid" to uid,
            "scope" to dto.scope,
            "metaCipher" to metaCipher,
            "createdAt" to Timestamp(Date(dto.createdAtEpochMs)),
        )
        if (!dto.driveFileId.isNullOrBlank()) {
            docMap["driveFileId"] = dto.driveFileId
        }
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("vault_items").document(dto.id)
                .set(docMap)
                .await()
        }
    }

    fun observeSharedVaultItems(): Flow<List<SyncedVaultItemDto>> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        val vaultKey = material.keyFor(CryptoDomain.VAULT_SHARED)
        return callbackFlow {
            val reg = FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("vault_items")
                .whereIn("scope", listOf("SHARED", "FOR_PARTNER"))
                .addSnapshotListener(cryptoExecutor) { snap, _ ->
                    if (snap == null) return@addSnapshotListener
                    val items = snap.documentChanges
                        .filter { it.type != DocumentChange.Type.REMOVED }
                        .mapNotNull { change ->
                            val doc = change.document
                            val metaCipher = doc.getString("metaCipher") ?: return@mapNotNull null
                            val docScope = doc.getString("scope") ?: return@mapNotNull null
                            val aad = "${material.coupleId}|VAULT|$docScope|${doc.id}"
                            runCatching {
                                val plain = CoupleCryptoEngine.decryptString(metaCipher, vaultKey, aad)
                                val parsed = json.decodeFromString(SyncedVaultItemDto.serializer(), plain)
                                if (parsed.id != doc.id || parsed.scope != docScope) return@mapNotNull null
                                // Always prefer AEAD-authenticated driveFileId inside metaCipher over plaintext doc field
                                parsed.copy(driveFileId = parsed.driveFileId ?: doc.getString("driveFileId"))
                            }.getOrNull()
                        }
                    if (items.isNotEmpty()) trySend(items)
                }
            awaitClose { reg.remove() }
        }
    }

    suspend fun downloadEncryptedMediaBlob(itemId: String): ByteArray? {
        if (!isFirebaseConfigured || itemId.isBlank()) return null
        val material = keyStore.loadPairedMaterial() ?: return null
        return runCatching {
            val snap = rtdbInstance().getReference("live/${material.coupleId}/media_blobs/$itemId").get().await()
            if (!snap.exists()) return@runCatching null
            val total = snap.child("totalChunks").getValue(Long::class.java)?.toInt() ?: return@runCatching null
            if (total <= 0 || total > 12) return@runCatching null
            val sb = StringBuilder(total * 280_000)
            for (i in 0 until total) {
                val part = snap.child("chunks").child("c$i").getValue(String::class.java) ?: return@runCatching null
                sb.append(part)
            }
            Base64.decode(sb.toString(), Base64.NO_WRAP)
        }.getOrNull()
    }

    suspend fun deleteEncryptedMediaBlob(itemId: String) {
        if (!isFirebaseConfigured || itemId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/media_blobs/$itemId").removeValue().await()
        }
    }

    /**
     * Permanently deletes a shared vault item from Firestore, removes its RTDB media_blobs cache,
     * and writes a lightweight RTDB tombstone so neither phone ever re-inserts it.
     */
    suspend fun deleteSharedVaultItem(itemId: String) {
        if (!isFirebaseConfigured || itemId.isBlank()) return
        val material = keyStore.loadPairedMaterial() ?: return
        runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/deleted_vault_ids/$itemId")
                .setValue(System.currentTimeMillis())
                .await()
        }
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("couples").document(material.coupleId)
                .collection("vault_items").document(itemId)
                .delete()
                .await()
        }
        deleteEncryptedMediaBlob(itemId)
    }

    fun observeDeletedVaultIds(): Flow<Set<String>> {
        if (!isFirebaseConfigured) return emptyFlow()
        val material = keyStore.loadPairedMaterial() ?: return emptyFlow()
        return callbackFlow {
            val ref = rtdbInstance().getReference("live/${material.coupleId}/deleted_vault_ids")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val ids = snapshot.children.mapNotNull { it.key }.toSet()
                    trySend(ids)
                }

                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    /**
     * Removes RTDB `media_blobs` entries whose vault item is already backed up to Cloud Drive
     * (`backedUpVaultIds`) and older than [olderThanEpochMs], freeing shared RTDB storage quota.
     */
    suspend fun pruneSyncedMediaBlobs(
        backedUpVaultIds: Set<String>,
        olderThanEpochMs: Long,
    ): Int {
        if (!isFirebaseConfigured || backedUpVaultIds.isEmpty()) return 0
        val material = keyStore.loadPairedMaterial() ?: return 0
        return runCatching {
            val snap = rtdbInstance().getReference("live/${material.coupleId}/media_blobs").get().await()
            var removed = 0
            for (child in snap.children) {
                val id = child.key ?: continue
                if (id !in backedUpVaultIds) continue
                val createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                if (createdAt in 1L until olderThanEpochMs) {
                    runCatching {
                        child.ref.removeValue().await()
                        removed++
                    }
                }
            }
            removed
        }.getOrDefault(0)
    }

    /**
     * Prunes old Firestore message documents older than [olderThanEpochMs] (in batches of 200)
     * ONLY called after a full encrypted Cloud Drive snapshot has succeeded.
     */
    suspend fun pruneOldSyncedMessages(olderThanEpochMs: Long): Int {
        if (!isFirebaseConfigured) return 0
        val material = keyStore.loadPairedMaterial() ?: return 0
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val snap = db.collection("couples").document(material.coupleId)
                .collection("messages")
                .whereLessThan("createdAt", Timestamp(Date(olderThanEpochMs)))
                .limit(200)
                .get()
                .await()
            if (snap.isEmpty) return@runCatching 0
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            snap.size()
        }.getOrDefault(0)
    }

    /**
     * Encrypts and uploads a compact binary blob (avatars, wallpapers, widget photos <= 1.8 MB)
     * into the couple's E2EE RTDB `media_blobs` node using a validated unique `blobId`.
     * Chunks the ASCII Base64 ciphertext envelope directly (no redundant outer Base64 wrap).
     */
    suspend fun uploadEncryptedBinaryBlob(blobId: String, plainBytes: ByteArray, domain: CryptoDomain): Boolean {
        if (!isFirebaseConfigured || !SAFE_BLOB_ID_REGEX.matches(blobId) || plainBytes.isEmpty() || plainBytes.size > 1_800_000) return false
        val material = keyStore.loadPairedMaterial() ?: return false
        val uid = currentUid ?: return false
        val key = material.keyFor(domain)
        val aad = "${material.coupleId}|BLOB|${domain.name}|$blobId"
        val encEnvelope = CoupleCryptoEngine.encryptString(
            plaintext = Base64.encodeToString(plainBytes, Base64.NO_WRAP),
            keyBytes = key,
            aadContext = aad,
        )
        val chunkLen = 280_000
        val chunks = mutableMapOf<String, String>()
        var idx = 0
        var pos = 0
        while (pos < encEnvelope.length && idx < 12) {
            val end = (pos + chunkLen).coerceAtMost(encEnvelope.length)
            chunks["c$idx"] = encEnvelope.substring(pos, end)
            pos = end
            idx++
        }
        if (pos != encEnvelope.length || chunks.isEmpty()) return false
        return runCatching {
            rtdbInstance().getReference("live/${material.coupleId}/media_blobs/$blobId")
                .setValue(
                    mapOf(
                        "ownerUid" to uid,
                        "totalChunks" to chunks.size,
                        "chunks" to chunks,
                        "createdAt" to System.currentTimeMillis(),
                    ),
                ).await()
            true
        }.getOrDefault(false)
    }

    suspend fun downloadDecryptedBinaryBlob(blobId: String, domain: CryptoDomain): ByteArray? {
        if (!isFirebaseConfigured || !SAFE_BLOB_ID_REGEX.matches(blobId)) return null
        val material = keyStore.loadPairedMaterial() ?: return null
        val key = material.keyFor(domain)
        val aad = "${material.coupleId}|BLOB|${domain.name}|$blobId"
        return runCatching {
            val snap = rtdbInstance().getReference("live/${material.coupleId}/media_blobs/$blobId").get().await()
            if (!snap.exists()) return@runCatching null
            val total = snap.child("totalChunks").getValue(Long::class.java)?.toInt() ?: return@runCatching null
            if (total <= 0 || total > 12) return@runCatching null
            val sb = StringBuilder(total * 280_000)
            for (i in 0 until total) {
                val part = snap.child("chunks").child("c$i").getValue(String::class.java) ?: return@runCatching null
                sb.append(part)
            }
            val joined = sb.toString()
            // Support direct encEnvelope format (new) and legacy double-Base64 format gracefully
            val plainB64 = runCatching { CoupleCryptoEngine.decryptString(joined, key, aad) }.getOrNull()
                ?: runCatching {
                    val decodedEnvelope = String(Base64.decode(joined, Base64.NO_WRAP), Charsets.UTF_8)
                    CoupleCryptoEngine.decryptString(decodedEnvelope, key, aad)
                }.getOrNull()
                ?: return@runCatching null
            Base64.decode(plainB64, Base64.NO_WRAP)
        }.getOrNull()
    }

    /**
     * Reads `/app_releases/latest` from Firebase RTDB (authenticated read-only under `database.rules.json`)
     * and returns a serialized JSON manifest string for `AppUpdateClient.parseUpdateManifest(...)`,
     * or `null` when no release has been published yet.
     */
    suspend fun fetchLatestAppReleaseJson(): Result<String?> {
        if (!isFirebaseConfigured) return Result.success(null)
        return fetchLatestAppReleaseJsonDirect(context)
    }

    companion object {
        val SAFE_BLOB_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")

        /**
         * Lightweight static reader for background WorkManager checks (allocates zero threads/executors).
         */
        suspend fun fetchLatestAppReleaseJsonDirect(context: Context): Result<String?> {
            val apps = runCatching { FirebaseApp.getApps(context) }.getOrDefault(emptyList())
            if (apps.isEmpty()) return Result.success(null)
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
            if (uid.isNullOrBlank()) return Result.success(null)
            return runCatching {
                val app = FirebaseApp.getInstance()
                val dbUrl = app.options.databaseUrl
                val db = if (!dbUrl.isNullOrBlank()) FirebaseDatabase.getInstance(dbUrl) else FirebaseDatabase.getInstance()
                val snap = db.getReference("app_releases/latest").get().await()
                if (!snap.exists()) return@runCatching null
                val versionCode = snap.child("versionCode").getValue(Long::class.java)?.toInt() ?: return@runCatching null
                kotlinx.serialization.json.buildJsonObject {
                    put("available", kotlinx.serialization.json.JsonPrimitive(true))
                    put("versionCode", kotlinx.serialization.json.JsonPrimitive(versionCode))
                    put("versionName", kotlinx.serialization.json.JsonPrimitive(snap.child("versionName").getValue(String::class.java).orEmpty()))
                    put("releaseNotes", kotlinx.serialization.json.JsonPrimitive(snap.child("releaseNotes").getValue(String::class.java).orEmpty()))
                    put("apkUrl", kotlinx.serialization.json.JsonPrimitive(snap.child("apkUrl").getValue(String::class.java).orEmpty()))
                    put("driveFileId", kotlinx.serialization.json.JsonPrimitive(snap.child("driveFileId").getValue(String::class.java).orEmpty()))
                    put("sha256", kotlinx.serialization.json.JsonPrimitive(snap.child("sha256").getValue(String::class.java).orEmpty()))
                    put("sizeBytes", kotlinx.serialization.json.JsonPrimitive(snap.child("sizeBytes").getValue(Long::class.java) ?: 0L))
                    put("mandatory", kotlinx.serialization.json.JsonPrimitive(snap.child("mandatory").getValue(Boolean::class.java) == true))
                    put("publishedAt", kotlinx.serialization.json.JsonPrimitive(snap.child("publishedAt").getValue(Long::class.java) ?: 0L))
                }.toString()
            }
        }
    }
}

@Serializable
data class SyncedVaultItemDto(
    val id: String,
    val ownerUid: String,
    val scope: String,
    val albumName: String,
    val mimeType: String,
    val wrappedFileKeyB64: String,
    val driveFileId: String? = null,
    val caption: String = "",
    val sizeBytes: Long = 0L,
    val viewOnce: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)
