package com.loveconnect.app.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.ContextCompat
import com.loveconnect.app.util.GoogleDriveAuthHelper
import com.loveconnect.app.widget.LovePictureWidget
import com.loveconnect.app.worker.GpsAutoResumeWorker
import com.loveconnect.core.common.chat.ChatLinkAndPresenceHelper
import com.loveconnect.core.common.model.ActiveCallState
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.FlowLevel
import com.loveconnect.core.common.model.GeofenceEvaluator
import com.loveconnect.core.common.model.HealthSharingLevel
import com.loveconnect.core.common.model.IntimacySession
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.LocationTelemetry
import com.loveconnect.core.common.model.PillPackType
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.model.ProtectionMethod
import com.loveconnect.core.common.model.QuoteVoice
import com.loveconnect.core.common.model.SavedGeofence
import com.loveconnect.core.common.model.SfxSoundPack
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.model.SurfaceWallpaperConfig
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.common.pet.CouplePetEngine
import com.loveconnect.core.common.pet.CouplePetState
import com.loveconnect.core.common.pet.PetTreat
import com.loveconnect.core.common.pet.PetTrick
import com.loveconnect.core.common.streak.ChatStreakEngine
import com.loveconnect.core.common.streak.ChatStreakState
import com.loveconnect.core.common.time.GpsPausePolicy
import com.loveconnect.core.common.time.MonthEndPolicy
import com.loveconnect.core.crypto.CoupleCryptoEngine
import com.loveconnect.core.crypto.CoupleKeyStore
import com.loveconnect.core.crypto.CryptoDomain
import com.loveconnect.core.crypto.PrivateVaultStorage
import com.loveconnect.core.database.LoveConnectDatabase
import com.loveconnect.core.database.entity.CalendarEventEntity
import com.loveconnect.core.database.entity.HealthDailyLogEntity
import com.loveconnect.core.database.entity.MessageEntity
import com.loveconnect.core.database.entity.NoteEntity
import com.loveconnect.core.database.entity.PillIntakeEntity
import com.loveconnect.core.database.entity.PillScheduleEntity
import com.loveconnect.core.database.entity.PlaceMemoryEntity
import com.loveconnect.core.database.entity.PokeHistoryEntity
import com.loveconnect.core.database.entity.SavedQuoteEntity
import com.loveconnect.core.database.entity.TaskEntity
import com.loveconnect.core.database.entity.VaultItemEntity
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.core.network.ai.AiQuoteRepository
import com.loveconnect.core.network.call.CallSignalBus
import com.loveconnect.core.network.call.WebRtcCallManager
import com.loveconnect.core.network.gif.MemeGifSearchClient
import com.loveconnect.core.network.haptics.HapticsEngine
import com.loveconnect.core.network.haptics.LoveSoundEffects
import com.loveconnect.core.network.location.LocationTrackingService
import com.loveconnect.core.network.places.OpenPlaceSearchClient
import com.loveconnect.core.network.push.CloudflarePushRelayClient
import com.loveconnect.core.network.push.LoveNotificationManager
import com.loveconnect.core.network.push.RelayEventType
import com.loveconnect.core.network.storage.EncryptedBlobStore
import com.loveconnect.core.network.storage.GoogleDriveVaultStore
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import com.loveconnect.core.network.sync.PairingHandshakeResult
import com.loveconnect.core.network.sync.PartnerPresenceState
import com.loveconnect.core.network.sync.SyncedMessageDto
import com.loveconnect.core.network.sync.SyncedVaultItemDto
import com.loveconnect.core.network.weather.OpenMeteoWeatherClient
import com.loveconnect.core.network.weather.PartnerWeatherSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class IncomingPokeEvent(
    val id: String,
    val pattern: PokePattern,
    val whisper: String,
    val partnerName: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class CelebrationEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String,
)

data class TopToastEvent(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val isError: Boolean = false,
)

data class PetPulseEvent(
    val id: String = UUID.randomUUID().toString(),
    val trigger: String,
    val customLine: String? = null,
    val animAction: String = "hop", // hop, bark, treat, rub, spin, celebrate
)

data class PartnerChatReceiptState(
    val lastDeliveredEpochMs: Long = 0L,
    val lastSeenEpochMs: Long = 0L,
)

@Serializable
private data class ChatReceiptEntryDto(
    val lastDeliveredEpochMs: Long = 0L,
    val lastSeenEpochMs: Long = 0L,
)

@Serializable
private data class SyncedChatReceiptsDto(
    val byUid: Map<String, ChatReceiptEntryDto> = emptyMap(),
)

@Serializable
private data class SyncedCycleCareSnapshotDto(
    val periodDatesIso: Set<String> = emptySet(),
    val dailyLogs: List<SyncedHealthLogDto> = emptyList(),
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
private data class SyncedChatEditEntry(
    val bodyText: String,
    val editedAtEpochMs: Long,
)

@Serializable
private data class SyncedChatEditsMap(
    val byId: Map<String, SyncedChatEditEntry> = emptyMap(),
)

@Serializable
data class LoveCouponItem(
    val id: String,
    val title: String,
    val description: String,
    val redeemed: Boolean = false,
    val redeemedBy: String = "",
    val redeemedAtEpochMs: Long = 0L,
    val createdAtEpochMs: Long = 0L,
)

@Serializable
data class DailyQuestionHistoryEntry(
    val dateIso: String,
    val promptIndex: Int = 0,
    val questionText: String = "",
    val answersByUid: Map<String, String> = emptyMap(),
)

@Serializable
data class DailyQuestionSyncState(
    val dateIso: String = "",
    val promptIndex: Int = 0,
    val answersByUid: Map<String, String> = emptyMap(),
    val streak: Int = 1,
    val lastCompletedDateIso: String = "",
    val history: List<DailyQuestionHistoryEntry> = emptyList(),
)

enum class ChatSendStatus { SENDING, SENT, FAILED }

data class ChatOutgoingState(
    val messageId: String,
    val status: ChatSendStatus,
    val progress: Float = 0f,
    val errorReason: String = "",
    val retryAction: (suspend () -> Unit)? = null,
)

@Serializable
data class DateWheelSlice(
    val label: String,
    val colorArgb: Long,
)

@Serializable
data class DateWheelSyncState(
    val slices: List<DateWheelSlice> = emptyList(),
    val updatedAtEpochMs: Long = 0L,
)

@Singleton
class LoveRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: LoveConnectDatabase,
    val prefs: LovePreferencesRepository,
    val vaultStorage: PrivateVaultStorage,
    val keyStore: CoupleKeyStore,
    val syncEngine: FirebaseCoupleSyncEngine,
    val blobStore: EncryptedBlobStore,
    val pushRelay: CloudflarePushRelayClient,
    val aiQuotes: AiQuoteRepository,
    val haptics: HapticsEngine,
    val sfx: LoveSoundEffects,
    val notifications: LoveNotificationManager,
    val weatherClient: OpenMeteoWeatherClient,
    val placeSearch: OpenPlaceSearchClient,
    val gifSearch: MemeGifSearchClient,
    val callManager: WebRtcCallManager,
) {
    companion object {
        const val VIEW_ONCE_ALBUM_SENTINEL = "__VIEW_ONCE__"
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val syncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val driveBackfillMutex = Mutex()
    private val widgetApplyMutex = Mutex()
    private val vaultDriveIdsMapSerializer = MapSerializer(String.serializer(), String.serializer())
    private val syncLock = Any()
    private val inFlightDownloads = ConcurrentHashMap<String, Deferred<VaultItemEntity>>()
    private val deletedVaultIdSet = ConcurrentHashMap.newKeySet<String>()
    private var liveSyncJob: Job? = null
    private var themePushJob: Job? = null
    private var gpsAutoResumeJob: Job? = null
    @Volatile
    private var activeSyncCoupleId: String? = null
    @Volatile
    private var lastRemoteMoodMap: Map<String, MoodEntryDto> = emptyMap()
    @Volatile
    private var lastRemoteAvatarMap: Map<String, AvatarEntryDto> = emptyMap()
    @Volatile
    private var lastRemoteWidgetMap: Map<String, SyncedWidgetPhotoDto> = emptyMap()
    @Volatile
    private var lastRemoteBirthdayMap: Map<String, String> = emptyMap()

    private fun isSafeBlobId(id: String?): Boolean =
        !id.isNullOrBlank() && FirebaseCoupleSyncEngine.SAFE_BLOB_ID_REGEX.matches(id)

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: return
        parent.mkdirs()
        val tmp = File(parent, "${target.name}.${UUID.randomUUID().toString().take(6)}.tmp")
        try {
            tmp.outputStream().use { out ->
                out.write(bytes)
                out.flush()
                runCatching { out.fd.sync() }
            }
            try {
                java.nio.file.Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Throwable) {
                java.nio.file.Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun pruneUnusedWallpapers(wpDir: File, activeUris: Collection<String?>) {
        val activeNames = activeUris.mapNotNull { uri ->
            uri?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        }.toSet()
        wpDir.listFiles { f -> f.isFile && f.name.startsWith("wp_") && f.name.endsWith(".jpg") }
            ?.forEach { f ->
                if (f.name !in activeNames) runCatching { f.delete() }
            }
    }
    private val _partnerHealthHint = MutableStateFlow<String?>(null)
    val partnerHealthHint: StateFlow<String?> = _partnerHealthHint.asStateFlow()
    private val _partnerWeather = MutableStateFlow<PartnerWeatherSnapshot?>(null)
    val partnerWeather: StateFlow<PartnerWeatherSnapshot?> = _partnerWeather.asStateFlow()
    private val _incomingPokeEvents = MutableSharedFlow<IncomingPokeEvent>(extraBufferCapacity = 16)
    val incomingPokeEvents: SharedFlow<IncomingPokeEvent> = _incomingPokeEvents.asSharedFlow()
    private val _celebrationEvents = MutableSharedFlow<CelebrationEvent>(extraBufferCapacity = 8)
    val celebrationEvents: SharedFlow<CelebrationEvent> = _celebrationEvents.asSharedFlow()
    private val _topToastEvents = MutableSharedFlow<TopToastEvent>(extraBufferCapacity = 16)
    val topToastEvents: SharedFlow<TopToastEvent> = _topToastEvents.asSharedFlow()
    private val _petPulseEvents = MutableSharedFlow<PetPulseEvent>(extraBufferCapacity = 16)
    val petPulseEvents: SharedFlow<PetPulseEvent> = _petPulseEvents.asSharedFlow()
    private val _partnerTypingInChat = MutableStateFlow(false)
    val partnerTypingInChat: StateFlow<Boolean> = _partnerTypingInChat.asStateFlow()
    private val _partnerPresence = MutableStateFlow(PartnerPresenceState())
    val partnerPresence: StateFlow<PartnerPresenceState> = _partnerPresence.asStateFlow()
    private val _partnerChatReceipt = MutableStateFlow(PartnerChatReceiptState())
    val partnerChatReceipt: StateFlow<PartnerChatReceiptState> = _partnerChatReceipt.asStateFlow()
    @Volatile private var cachedChatReceipts: Map<String, ChatReceiptEntryDto> = emptyMap()
    @Volatile private var cachedChatReactions: Map<String, String> = emptyMap()
    @Volatile private var lastTypingTrueSentMs: Long = 0L
    private var partnerTypingTimeoutJob: Job? = null
    val callState: StateFlow<ActiveCallState> = callManager.callState

    fun showTopToast(message: String, isError: Boolean = false) {
        if (message.isBlank()) return
        _topToastEvents.tryEmit(TopToastEvent(message = message, isError = isError))
    }

    fun emitPetPulse(trigger: String, customLine: String? = null, animAction: String = "hop") {
        _petPulseEvents.tryEmit(PetPulseEvent(trigger = trigger, customLine = customLine, animAction = animAction))
    }

    init {
        syncScope.launch {
            prefs.profileFlow.collect { p ->
                sfx.enabled = p.soundEffectsEnabled
                sfx.soundPack = p.sfxPack
                haptics.enabled = p.hapticsEnabled
            }
        }
        syncScope.launch {
            var lastStatus = CallStatus.IDLE
            callManager.callState.collect { st ->
                if (st.status != lastStatus) {
                    lastStatus = st.status
                    when (st.status) {
                        CallStatus.RINGING_INCOMING -> {
                            val p = runCatching { prefs.profileFlow.first() }.getOrNull()
                            sfx.startIncomingCallRing(context, p?.callRingtoneUri.orEmpty())
                        }
                        CallStatus.RINGING_OUTGOING -> {
                            sfx.startOutgoingRingback()
                        }
                        CallStatus.CONNECTING,
                        CallStatus.CONNECTED,
                        CallStatus.ENDED,
                        CallStatus.IDLE -> {
                            sfx.stopCallRinging()
                        }
                    }
                }
            }
        }
        syncScope.launch {
            CallSignalBus.endedCallIds.collect { endedId ->
                sfx.stopCallRinging()
                callManager.handleRemoteCallEnded(endedId)
            }
        }
        syncScope.launch {
            callManager.endedCallEvents.collect { endedCallId ->
                sfx.stopCallRinging()
                notifications.cancelIncomingCallNotification()
                sfx.playCallEnd()
                if (endedCallId.isNotBlank()) {
                    val summary = callManager.callState.value.endedSummary
                    val callType = summary?.callType ?: CallType.VOICE
                    val durationSec = summary?.durationSec ?: 0L
                    val isOutgoing = summary?.isOutgoing ?: false
                    val outcome = if (durationSec > 0L) "COMPLETED" else "NO_ANSWER"
                    val logId = "calllog_$endedCallId"
                    if (db.messageDao().getById(logId) == null) {
                        val myUid = syncEngine.currentUid ?: "me"
                        val now = System.currentTimeMillis()
                        val body = "${callType.name}|$outcome|$durationSec"
                        db.messageDao().upsert(
                            MessageEntity(
                                id = logId,
                                senderUid = myUid,
                                isFromMe = isOutgoing,
                                msgType = "call_log",
                                bodyText = body,
                                isSynced = true,
                                createdAtEpochMs = now,
                            ),
                        )
                        if (isOutgoing) {
                            syncEngine.pushEncryptedMessage(
                                SyncedMessageDto(
                                    id = logId,
                                    senderUid = myUid,
                                    msgType = "call_log",
                                    bodyText = body,
                                    createdAtEpochMs = now,
                                ),
                            )
                        }
                    }
                }
            }
        }
        val editsMap = mutableMapOf<String, SyncedChatEditEntry>()
        syncScope.launch {
            syncEngine.observeGameState("chat_edits").collect { raw ->
                runCatching { json.decodeFromString(SyncedChatEditsMap.serializer(), raw) }
                    .onSuccess { dto ->
                        dto.byId.forEach { (msgId, entry) ->
                            val prev = editsMap[msgId]
                            if (prev == null || entry.editedAtEpochMs > prev.editedAtEpochMs) {
                                editsMap[msgId] = entry
                                val cur = db.messageDao().getById(msgId)
                                if (cur != null && entry.editedAtEpochMs > cur.editedAtEpochMs) {
                                    db.messageDao().updateBodyText(msgId, entry.bodyText, entry.editedAtEpochMs)
                                }
                            }
                        }
                    }
            }
        }
    }

    val themeSpecFlow: Flow<CustomThemeSpec> = prefs.themeSpecFlow
    val profileFlow: Flow<CoupleProfilePrefs> = prefs.profileFlow

    val messagesFlow: Flow<List<MessageEntity>> = db.messageDao().observeAll()
    val unreadChatCountFlow: Flow<Int> = combine(messagesFlow, profileFlow) { msgs, profile ->
        val cutoff = profile.lastReadChatEpochMs
        if (cutoff <= 0L) {
            // Only treat partner messages arriving AFTER the user opens the app as unread when first upgrading
            0
        } else {
            msgs.count { !it.isFromMe && it.createdAtEpochMs > cutoff }
        }
    }.distinctUntilChanged()

    val chatStreakFlow: Flow<ChatStreakState> = profileFlow.map { profile ->
        parseChatStreak(profile.chatStreakJson)
    }.distinctUntilChanged()

    val couplePetFlow: Flow<CouplePetState> = profileFlow.map { profile ->
        parseCouplePet(profile.couplePetJson)
    }.distinctUntilChanged()

    private fun parseChatStreak(raw: String): ChatStreakState =
        if (raw.isBlank()) ChatStreakState()
        else runCatching { json.decodeFromString(ChatStreakState.serializer(), raw) }.getOrDefault(ChatStreakState())

    private fun parseCouplePet(raw: String): CouplePetState =
        if (raw.isBlank()) CouplePetState(adoptedAtEpochMs = System.currentTimeMillis(), anchorEpochMs = System.currentTimeMillis())
        else runCatching { json.decodeFromString(CouplePetState.serializer(), raw) }.getOrDefault(
            CouplePetState(adoptedAtEpochMs = System.currentTimeMillis(), anchorEpochMs = System.currentTimeMillis()),
        )

    suspend fun markChatReadUpTo(epochMs: Long) {
        if (epochMs <= 0L) return
        prefs.updateProfile { p ->
            if (epochMs > p.lastReadChatEpochMs) p.copy(lastReadChatEpochMs = epochMs) else p
        }
        syncScope.launch { pushMyChatReceipt(deliveredMs = epochMs, seenMs = epochMs) }
    }

    fun setMyChatTyping(isTyping: Boolean) {
        val now = System.currentTimeMillis()
        if (isTyping && now - lastTypingTrueSentMs < 2_000L) return
        lastTypingTrueSentMs = if (isTyping) now else 0L
        syncScope.launch { syncEngine.pushChatTyping(isTyping) }
    }

    suspend fun setMyOnlinePresence(online: Boolean) {
        if (!syncEngine.isFirebaseConfigured) return
        if (keyStore.loadPairedMaterial() == null) return
        runCatching { syncEngine.setMyOnlinePresence(online) }
    }

    private suspend fun pushMyChatReceipt(deliveredMs: Long = 0L, seenMs: Long = 0L) {
        val myUid = syncEngine.currentUid ?: return
        val cur = cachedChatReceipts[myUid] ?: ChatReceiptEntryDto()
        val next = ChatReceiptEntryDto(
            lastDeliveredEpochMs = maxOf(cur.lastDeliveredEpochMs, deliveredMs),
            lastSeenEpochMs = maxOf(cur.lastSeenEpochMs, seenMs),
        )
        if (next == cur) return
        val updated = cachedChatReceipts + (myUid to next)
        cachedChatReceipts = updated
        syncEngine.pushGameState("chat_receipts", json.encodeToString(SyncedChatReceiptsDto.serializer(), SyncedChatReceiptsDto(updated)))
    }

    suspend fun initializeLastReadIfUnset() {
        val msgs = db.messageDao().observeAll().first()
        val myUid = syncEngine.currentUid ?: "me"
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        prefs.updateProfile { p ->
            var next = p
            if (next.lastReadChatEpochMs <= 0L) {
                val latest = msgs.maxOfOrNull { it.createdAtEpochMs } ?: now
                next = next.copy(lastReadChatEpochMs = latest)
            }
            if (next.chatStreakJson.isBlank() && msgs.isNotEmpty()) {
                val bootstrapped = ChatStreakEngine.bootstrapFromHistory(
                    current = ChatStreakState(),
                    messageEpochsAndFromMe = msgs.map { it.createdAtEpochMs to it.isFromMe },
                    myUid = myUid,
                    partnerUid = next.partnerUid.ifBlank { "partner" },
                    today = today,
                )
                next = next.copy(chatStreakJson = json.encodeToString(ChatStreakState.serializer(), bootstrapped))
            }
            if (next.couplePetJson.isBlank()) {
                val initialPet = CouplePetState(adoptedAtEpochMs = now, anchorEpochMs = now, updatedAtEpochMs = now)
                next = next.copy(couplePetJson = json.encodeToString(CouplePetState.serializer(), initialPet))
            }
            next
        }
        cleanupLegacyManualBirthdayEventsIfNeeded(pushTombstones = false)
    }

    private suspend fun cleanupLegacyManualBirthdayEventsIfNeeded(pushTombstones: Boolean) {
        val p = prefs.profileFlow.first()
        if (p.legacyBirthdayEventsCleaned) return
        val events = db.calendarDao().observeAll().first()
        // Only remove legacy manual BIRTHDAY-category entries so regular Date Nights / Shared Plans are never touched!
        val legacyBirthdays = events.filter { evt ->
            evt.category.equals("BIRTHDAY", ignoreCase = true)
        }
        if (legacyBirthdays.isNotEmpty()) {
            legacyBirthdays.forEach { evt ->
                deleteCalendarEventInternal(evt.id, pushRemote = pushTombstones, silent = true)
            }
        }
        if (pushTombstones) {
            prefs.updateProfile { it.copy(legacyBirthdayEventsCleaned = true) }
        }
    }
    val vaultAllFlow: Flow<List<VaultItemEntity>> = db.vaultDao().observeAll()
    val calendarEventsFlow: Flow<List<CalendarEventEntity>> = db.calendarDao().observeAll()
    val healthLogsFlow: Flow<List<HealthDailyLogEntity>> = db.healthDao().observeAllLogs()
    val pillScheduleFlow: Flow<PillScheduleEntity?> = db.healthDao().observePillSchedule()
    val pillIntakesFlow: Flow<List<PillIntakeEntity>> = db.healthDao().observePillIntakes()
    val notesFlow: Flow<List<NoteEntity>> = db.notesTasksDao().observeNotes()
    val tasksFlow: Flow<List<TaskEntity>> = db.notesTasksDao().observeTasks()
    val placesFlow: Flow<List<PlaceMemoryEntity>> = db.placesDao().observeAll()
    val quotesFlow: Flow<List<SavedQuoteEntity>> = db.quotesAndPokesDao().observeQuotes()
    val pokesFlow: Flow<List<PokeHistoryEntity>> = db.quotesAndPokesDao().observePokes()
    val totalPokeCountFlow: Flow<Int> = db.quotesAndPokesDao().observeTotalPokeCount()

    val gardenAssets: GardenAssetRepository by lazy { GardenAssetRepository(context) }
    val googleCalendarClient: com.loveconnect.core.network.calendar.GoogleCalendarClient by lazy {
        com.loveconnect.core.network.calendar.GoogleCalendarClient()
    }

    private val _outgoingChatStates = MutableStateFlow<Map<String, ChatOutgoingState>>(emptyMap())
    val outgoingChatStates: StateFlow<Map<String, ChatOutgoingState>> = _outgoingChatStates.asStateFlow()

    fun isDeviceOnline(): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun updateOutgoingChatState(
        messageId: String,
        status: ChatSendStatus,
        progress: Float = 0f,
        errorReason: String = "",
        retryAction: (suspend () -> Unit)? = null,
    ) {
        if (status == ChatSendStatus.SENT) {
            _outgoingChatStates.value = _outgoingChatStates.value - messageId
        } else {
            _outgoingChatStates.value = _outgoingChatStates.value +
                (messageId to ChatOutgoingState(messageId, status, progress.coerceIn(0f, 1f), errorReason, retryAction))
        }
    }

    suspend fun retryFailedChatMessage(messageId: String) {
        val st = _outgoingChatStates.value[messageId] ?: return
        val action = st.retryAction ?: return
        if (!isDeviceOnline()) {
            haptics.error()
            showTopToast("No internet connection", isError = true)
            return
        }
        updateOutgoingChatState(messageId, ChatSendStatus.SENDING, progress = 0.25f)
        runCatching { action() }.onFailure { err ->
            haptics.error()
            updateOutgoingChatState(
                messageId = messageId,
                status = ChatSendStatus.FAILED,
                errorReason = if (!isDeviceOnline()) "No internet connection" else (err.message ?: "Send failed"),
                retryAction = action,
            )
        }
    }

    suspend fun syncGoogleCalendarNow(accessToken: String? = null): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = accessToken ?: com.loveconnect.app.util.GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
                ?: error("Connect Google Calendar in Settings first")
            val remote = googleCalendarClient.listUpcomingEvents(token).getOrThrow()
            val encoded = json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(
                    com.loveconnect.core.network.calendar.GoogleCalendarEventDto.serializer(),
                ),
                remote,
            )
            prefs.updateProfile {
                it.copy(
                    googleCalendarConnected = true,
                    lastGoogleCalendarSyncMs = System.currentTimeMillis(),
                    googleCalendarEventsJson = encoded,
                )
            }
            // Push any local Love Connect events not yet synced to Google Calendar
            val localEvents = db.calendarDao().observeAll().first()
            val existingLcIds = remote.map { it.loveConnectId }.filter { it.isNotBlank() }.toSet()
            localEvents.filter { it.id !in existingLcIds }.take(25).forEach { ev ->
                runCatching {
                    googleCalendarClient.upsertLoveConnectEvent(
                        accessToken = token,
                        loveConnectId = ev.id,
                        title = ev.title,
                        dateIso = ev.dateIso,
                        timeLabel = ev.timeLabel,
                        notes = ev.notes,
                    )
                }
            }
            remote.size
        }
    }

    suspend fun syncCallSettingsToEngine() {
        val p = prefs.profileFlow.first()
        callManager.updateAudioVideoSettings(
            noiseCancelLevel = p.callNoiseCancellationLevel,
            clarityEnabled = p.callVoiceClarityEnabled,
            clarityBoost = p.callVoiceClarityBoost,
            hdVideo = p.callHdVideoEnabled,
        )
    }

    private val _partnerTelemetry = MutableStateFlow(
        LocationTelemetry(
            latitude = 14.5547,
            longitude = 121.0244,
            accuracyMeters = 5.4f,
            speedMps = 0.0f,
            bearingDeg = 0f,
            batteryPercent = 74,
            isCharging = true,
            placeLabel = "Makati · Coffee spot",
            activityLabel = "Stationary",
            mode = LocationMode.AMBIENT,
            updatedAtEpochMs = System.currentTimeMillis() - 95_000L,
        ),
    )
    val partnerTelemetry: StateFlow<LocationTelemetry> = _partnerTelemetry.asStateFlow()

    suspend fun ensureStarterDataIfEmpty() = withContext(Dispatchers.IO) {
        val existingQuotes = db.quotesAndPokesDao().observeQuotes().first()
        if (existingQuotes.isNotEmpty()) return@withContext

        val today = LocalDate.now()
        val now = System.currentTimeMillis()

        // Starter AI quote
        db.quotesAndPokesDao().upsertQuote(
            SavedQuoteEntity(
                id = UUID.randomUUID().toString(),
                text = "My favorite part of any ordinary Tuesday is still the minute you walk through the door.",
                voice = QuoteVoice.WARM_GROUNDED.name,
                source = "curated_offline",
                isFavorite = true,
                createdAtEpochMs = now,
            ),
        )

        // Starter E2EE messages
        db.messageDao().upsert(
            MessageEntity(
                id = "msg_1",
                senderUid = "partner",
                isFromMe = false,
                msgType = "text",
                bodyText = "Just got out of the rain. Picked up two warm pastries for tonight.",
                isSynced = true,
                createdAtEpochMs = now - 620_000L,
            ),
        )
        db.messageDao().upsert(
            MessageEntity(
                id = "msg_2",
                senderUid = "me",
                isFromMe = true,
                msgType = "text",
                bodyText = "Saving the good blanket for you. Text me when you turn the corner.",
                isSynced = true,
                createdAtEpochMs = now - 310_000L,
            ),
        )

        // Starter Shared Calendar events
        db.calendarDao().upsert(
            CalendarEventEntity(
                id = "evt_1",
                title = "Sunset ramen date",
                dateIso = today.plusDays(2).toString(),
                timeLabel = "19:00",
                category = "DATE_NIGHT",
                notes = "Corner booth by the window",
                createdByUid = "me",
                createdAtEpochMs = now,
            ),
        )
        db.calendarDao().upsert(
            CalendarEventEntity(
                id = "evt_2",
                title = "Weekend coastal drive",
                dateIso = today.plusDays(9).toString(),
                timeLabel = "08:30",
                category = "SHARED_EVENT",
                notes = "Bring film camera and playlists",
                createdByUid = "partner",
                createdAtEpochMs = now,
            ),
        )

        // Clean default Pill Schedule (starts today, zero fake pre-checked pills so dates are always honest!)
        db.healthDao().upsertPillSchedule(
            PillScheduleEntity(
                id = "pill_primary",
                name = "Daily pill pack",
                packType = PillPackType.PACK_21_7.name,
                packStartDateIso = today.toString(),
                reminderHour = 21,
                reminderMinute = 0,
                partnerBackupNudgeMinutes = 45,
                partnerBackupEnabled = true,
                pillsRemainingInStock = 28,
                urgentAlarmEnabled = false,
                snoozeMinutes = 15,
                discreetNotification = false,
            ),
        )

        // Starter Fridge Note, Open-When Letter & Partner Cheat Sheet
        db.notesTasksDao().upsertNote(
            NoteEntity(
                id = "note_fridge",
                title = "Fridge note",
                body = "Do not forget we have leftover iced matcha in the second shelf and movie night at 9.",
                isPinnedFridge = true,
                isPrivate = false,
                category = "Shared",
                updatedAtEpochMs = now,
            ),
        )
        db.notesTasksDao().upsertNote(
            NoteEntity(
                id = "note_cheatsheet",
                title = "Partner cheat sheet",
                body = "Coffee: Iced oat latte, half sweet\nRing size: 6.5 · Hoodie: Medium oversized\nFavorite flowers: White ranunculus & eucalyptus",
                isPinnedFridge = false,
                isPrivate = false,
                category = "CheatSheet",
                updatedAtEpochMs = now - 10_000L,
            ),
        )
        db.notesTasksDao().upsertNote(
            NoteEntity(
                id = "note_open_when",
                title = "Open on our next anniversary",
                body = "Sealed until our milestone day arrives.",
                isPinnedFridge = false,
                isPrivate = false,
                category = "Letter",
                unlockAtEpochMs = now + 14L * 86_400_000L,
                updatedAtEpochMs = now - 20_000L,
            ),
        )

        // Starter Shared Tasks
        db.notesTasksDao().upsertTask(
            TaskEntity(
                id = "task_1",
                title = "Book coastal cabin for next weekend",
                assignedTo = "BOTH",
                dueDateIso = today.plusDays(3).toString(),
                completed = false,
                createdAtEpochMs = now,
            ),
        )
        db.notesTasksDao().upsertTask(
            TaskEntity(
                id = "task_2",
                title = "Pick up coffee beans on the way home",
                assignedTo = "ME",
                dueDateIso = today.toString(),
                completed = false,
                createdAtEpochMs = now - 5_000L,
            ),
        )

        // Starter Places We've Been To
        db.placesDao().upsert(
            PlaceMemoryEntity(
                id = "place_1",
                name = "Intramuros Courtyard Cafe",
                city = "Manila",
                country = "Philippines",
                category = "Cafe",
                latitude = 14.5896,
                longitude = 120.9747,
                visitedDateIso = today.minusMonths(5).toString(),
                rating = 5,
                memoryNote = "Stayed until closing while the rain cleared outside.",
                createdAtEpochMs = now,
            ),
        )
        db.placesDao().upsert(
            PlaceMemoryEntity(
                id = "place_2",
                name = "Tagaytay Ridge Overlook",
                city = "Tagaytay",
                country = "Philippines",
                category = "Viewpoint",
                latitude = 14.1153,
                longitude = 120.9621,
                visitedDateIso = today.minusMonths(2).toString(),
                rating = 5,
                memoryNote = "Cold wind, warm bulalo, and watching the fog roll across the lake.",
                createdAtEpochMs = now - 5_000L,
            ),
        )
        db.placesDao().upsert(
            PlaceMemoryEntity(
                id = "place_3",
                name = "Siargao North Shore",
                city = "Siargao",
                country = "Philippines",
                category = "Trip",
                latitude = 9.8482,
                longitude = 126.0458,
                visitedDateIso = today.plusMonths(3).toString(),
                isWishlist = true,
                rating = 5,
                memoryNote = "Bucket list surf and stargazing trip.",
                createdAtEpochMs = now - 10_000L,
            ),
        )
    }

    // --- Pairing, Live Cloud Sync & Profile ---

    private suspend fun enrollRtdbAndRegisterDevice(coupleId: String) {
        if (!syncEngine.isFirebaseConfigured || coupleId.isBlank()) return
        syncEngine.registerUserPrivateDevice(coupleId = coupleId)
        val idToken = syncEngine.getFirebaseIdToken() ?: return
        val workerUrl = prefs.profileFlow.first().pushRelayBaseUrl
        if (workerUrl.isNotBlank()) {
            pushRelay.enrollCoupleInRtdb(
                workerBaseUrl = workerUrl,
                firebaseIdToken = idToken,
                coupleId = coupleId,
            )
        }
    }

    private suspend fun relayPushBestEffort(eventType: RelayEventType, plainTag: String) {
        if (!syncEngine.isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        val idToken = syncEngine.getFirebaseIdToken() ?: return
        val workerUrl = prefs.profileFlow.first().pushRelayBaseUrl
        if (workerUrl.isBlank()) return
        val cipher = CoupleCryptoEngine.encryptString(
            plaintext = plainTag,
            keyBytes = material.keyFor(CryptoDomain.CHAT),
            aadContext = "${material.coupleId}|PUSH|${eventType.name}",
        )
        pushRelay.sendEncryptedPush(
            workerBaseUrl = workerUrl,
            firebaseIdToken = idToken,
            coupleId = material.coupleId,
            eventType = eventType,
            cipherPayload = cipher,
        )
    }

    fun startLiveSyncIfPaired(partnerUid: String = "") {
        if (!syncEngine.isFirebaseConfigured) return
        val material = keyStore.loadPairedMaterial() ?: return
        synchronized(syncLock) {
            if (activeSyncCoupleId == material.coupleId && liveSyncJob?.isActive == true) {
                return
            }
            activeSyncCoupleId = material.coupleId
            liveSyncJob?.cancel()
            liveSyncJob = syncScope.launch {
                syncEngine.ensureSignedInAnonymouslyIfNeeded()
                val myUid = syncEngine.currentUid ?: return@launch
                val currentProfile = prefs.profileFlow.first()
                val effectivePartnerUid = partnerUid.ifBlank { currentProfile.partnerUid }

                enrollRtdbAndRegisterDevice(material.coupleId)
                launch { setMyOnlinePresence(true) }
                launch { cleanupLegacyManualBirthdayEventsIfNeeded(pushTombstones = true) }

                val syncStartedAtMs = System.currentTimeMillis() - 3_000L

                launch {
                    syncEngine.observeIncomingMessages().collect { incoming ->
                        val existingById = db.messageDao().observeAll().first().associateBy { it.id }
                        val latestProfile = prefs.profileFlow.first()
                        incoming.forEach { dto ->
                            val existing = existingById[dto.id]
                            val isNewRemote = existing == null && dto.senderUid != myUid && dto.createdAtEpochMs >= syncStartedAtMs
                            val resolvedType = if (dto.isBumped && dto.msgType == "text") "bump" else dto.msgType
                            db.messageDao().upsert(
                                MessageEntity(
                                    id = dto.id,
                                    senderUid = dto.senderUid,
                                    isFromMe = dto.senderUid == myUid,
                                    msgType = resolvedType,
                                    bodyText = dto.bodyText,
                                    vaultItemId = dto.vaultItemId,
                                    viewOnce = dto.viewOnce,
                                    viewedAtEpochMs = existing?.viewedAtEpochMs,
                                    replyToId = dto.replyToId ?: existing?.replyToId,
                                    reaction = if (cachedChatReactions.containsKey(dto.id)) {
                                        cachedChatReactions[dto.id]?.takeIf { it.isNotBlank() }
                                    } else {
                                        dto.reaction ?: existing?.reaction
                                    },
                                    isSynced = true,
                                    createdAtEpochMs = dto.createdAtEpochMs,
                                    editedAtEpochMs = maxOf(dto.editedAtEpochMs, existing?.editedAtEpochMs ?: 0L),
                                ),
                            )
                            if (isNewRemote && dto.msgType != "call_log") {
                                sfx.playMessageReceived()
                                haptics.tick()
                                launch { recordChatStreakActivity(dto.senderUid, dto.createdAtEpochMs) }
                                launch { pushMyChatReceipt(deliveredMs = dto.createdAtEpochMs) }
                                emitPetPulse(
                                    trigger = "message_received",
                                    customLine = "${latestProfile.partnerName} just texted! *happy tail wag*",
                                    animAction = "hop",
                                )
                                val preview = when (dto.msgType) {
                                    "gif", "gif_vault" -> "Sent a GIF"
                                    "photo" -> "Sent a photo"
                                    "video" -> "Sent a video"
                                    "voice" -> dto.bodyText.ifBlank { "Sent a voice message" }
                                    else -> dto.bodyText
                                }
                                notifications.notifyChatMessage(
                                    partnerName = latestProfile.partnerName,
                                    preview = preview,
                                    discreet = latestProfile.discreetLockscreenNotifs,
                                    customSoundUri = latestProfile.notificationSoundUri,
                                    partnerAvatarPath = latestProfile.partnerAvatarPath,
                                )
                            }
                        }
                    }
                }

                launch {
                    syncEngine.observePartnerPokes().collect { poke ->
                        val pattern = PokePattern.entries.firstOrNull { it.id == poke.patternId } ?: PokePattern.HEARTBEAT
                        val latestProfile = prefs.profileFlow.first()
                        haptics.playPoke(pattern)
                        sfx.playPoke(pattern)
                        db.quotesAndPokesDao().upsertPoke(
                            PokeHistoryEntity(
                                id = poke.id,
                                senderUid = poke.senderUid,
                                isFromMe = false,
                                patternId = poke.patternId,
                                whisperNote = poke.whisperNote,
                                createdAtEpochMs = poke.createdAtEpochMs,
                            ),
                        )
                        _incomingPokeEvents.tryEmit(
                            IncomingPokeEvent(
                                id = poke.id,
                                pattern = pattern,
                                whisper = poke.whisperNote,
                                partnerName = latestProfile.partnerName,
                                timestampMs = poke.createdAtEpochMs,
                            ),
                        )
                        notifications.notifyPoke(
                            partnerName = latestProfile.partnerName,
                            pattern = pattern,
                            whisper = poke.whisperNote,
                            discreet = latestProfile.discreetLockscreenNotifs,
                            customSoundUri = latestProfile.notificationSoundUri,
                            partnerAvatarPath = latestProfile.partnerAvatarPath,
                        )
                    }
                }

                launch {
                    // Keep battery % and charging state live-accurate even while stationary!
                    LocationTrackingService.refreshBatteryNow(context)
                    val batteryFilter = android.content.IntentFilter().apply {
                        addAction(Intent.ACTION_BATTERY_CHANGED)
                        addAction(Intent.ACTION_POWER_CONNECTED)
                        addAction(Intent.ACTION_POWER_DISCONNECTED)
                    }
                    val batteryRx = object : android.content.BroadcastReceiver() {
                        override fun onReceive(c: Context?, i: Intent?) {
                            LocationTrackingService.refreshBatteryNow(context)
                        }
                    }
                    runCatching {
                        ContextCompat.registerReceiver(context, batteryRx, batteryFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
                    }
                    try {
                        while (true) {
                            LocationTrackingService.refreshBatteryNow(context)
                            delay(45_000L)
                        }
                    } finally {
                        runCatching { context.unregisterReceiver(batteryRx) }
                    }
                }

                launch {
                    LocationTrackingService.myTelemetry.collect { myLoc ->
                        val profileNow = prefs.profileFlow.first()
                        val (liveBat, liveCharging) = LocationTrackingService.readLiveBatterySnapshot(context)
                        val enriched = myLoc.copy(batteryPercent = liveBat, isCharging = liveCharging)
                        val pauseActive = profileNow.locationMode == LocationMode.PAUSED_SURPRISE &&
                            (profileNow.pauseResumeAtEpochMs == 0L || GpsPausePolicy.isPauseActive(profileNow.pauseResumeAtEpochMs, System.currentTimeMillis()))
                        if (profileNow.locationMode == LocationMode.PAUSED_SURPRISE && !pauseActive) {
                            toggleSurprisePause(paused = false)
                        }
                        val safeLoc = if (pauseActive || enriched.mode == LocationMode.PAUSED_SURPRISE) {
                            enriched.copy(latitude = 0.0, longitude = 0.0, placeLabel = "Paused for a surprise", speedMps = 0f, mode = LocationMode.PAUSED_SURPRISE)
                        } else {
                            val fences = parseGeofences(profileNow.savedGeofencesJson)
                            val hit = GeofenceEvaluator.findArrivedGeofence(enriched.latitude, enriched.longitude, fences)
                            val prevFenceId = profileNow.lastArrivedFenceId
                            if (hit != null && hit.id != prevFenceId) {
                                prefs.updateProfile { it.copy(lastArrivedFenceId = hit.id) }
                                relayPushBestEffort(RelayEventType.ARRIVED_SAFELY, hit.name)
                            } else if (hit == null && prevFenceId.isNotBlank()) {
                                prefs.updateProfile { it.copy(lastArrivedFenceId = "") }
                            }
                            if (hit != null) enriched.copy(placeLabel = hit.name) else enriched
                        }
                        syncEngine.pushLiveLocation(safeLoc)
                    }
                }

                if (effectivePartnerUid.isNotBlank()) {
                    launch {
                        syncEngine.observePartnerLiveLocation(effectivePartnerUid).collect { loc ->
                            _partnerTelemetry.value = loc
                            if (loc.latitude != 0.0 || loc.longitude != 0.0) {
                                launch {
                                    weatherClient.fetchWeather(loc.latitude, loc.longitude)?.let {
                                        _partnerWeather.value = it
                                    }
                                }
                            }
                        }
                    }
                }

                // Observe live E2EE WebRTC Call signals (incoming voice/video rings, answers, & dual hangup)
                launch {
                    val notifiedRingingCallIds = LinkedHashSet<String>()
                    syncEngine.observeActiveCalls().collect { signal ->
                        callManager.handleIncomingSignal(signal, myUid)
                        val latestProfile = prefs.profileFlow.first()
                        when {
                            signal.callerUid != myUid && signal.status == "RINGING" -> {
                                if (notifiedRingingCallIds.add(signal.callId)) {
                                    while (notifiedRingingCallIds.size > 24) {
                                        notifiedRingingCallIds.firstOrNull()?.let { notifiedRingingCallIds.remove(it) } ?: break
                                    }
                                    haptics.playPoke(PokePattern.HEARTBEAT)
                                    // Continuous ringtone is owned by LoveSoundEffects.startIncomingCallRing() via callState;
                                    // post silent call heads-up notification to prevent double/triple audio collision!
                                    notifications.notifyIncomingCall(
                                        partnerName = latestProfile.partnerName,
                                        isVideo = signal.callType.equals("VIDEO", ignoreCase = true),
                                        discreet = latestProfile.discreetLockscreenNotifs,
                                        silent = true,
                                    )
                                }
                            }
                            signal.status == "ENDED" || signal.status == "DECLINED" || signal.status == "ANSWERED" -> {
                                notifications.cancelIncomingCallNotification()
                            }
                        }
                    }
                }

                // Fetch initial weather whisper for partner's coordinates
                launch {
                    val cur = _partnerTelemetry.value
                    weatherClient.fetchWeather(cur.latitude, cur.longitude)?.let {
                        _partnerWeather.value = it
                    }
                }

                launch {
                    syncEngine.observeEncryptedCollection("calendar_events", CryptoDomain.CALENDAR).collect { blobs ->
                        val existingIds = db.calendarDao().observeAll().first().map { it.id }.toSet()
                        val latestProfile = prefs.profileFlow.first()
                        blobs.forEach { blob ->
                            runCatching { json.decodeFromString(SyncedCalendarEventDto.serializer(), blob.plaintextJson) }
                                .onSuccess { dto ->
                                    if (dto.deleted) {
                                        db.calendarDao().deleteById(dto.id)
                                        return@onSuccess
                                    }
                                    // Legacy manual BIRTHDAY-category items are superseded by Settings birthdays
                                    if (dto.category.equals("BIRTHDAY", ignoreCase = true)) {
                                        db.calendarDao().deleteById(dto.id)
                                        return@onSuccess
                                    }
                                    val isNewRemote = dto.id !in existingIds && blob.ownerUid != myUid && dto.createdAtEpochMs >= syncStartedAtMs
                                    db.calendarDao().upsert(
                                        CalendarEventEntity(
                                            id = dto.id,
                                            title = dto.title,
                                            dateIso = dto.dateIso,
                                            timeLabel = dto.timeLabel,
                                            category = dto.category,
                                            notes = dto.notes,
                                            createdByUid = dto.createdByUid,
                                            createdAtEpochMs = dto.createdAtEpochMs,
                                        ),
                                    )
                                    if (isNewRemote) {
                                        sfx.playMessageReceived()
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} added a plan",
                                            body = "${dto.title} on ${dto.dateIso}",
                                            route = "calendar",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                        )
                                    }
                                }
                        }
                    }
                }

                launch {
                    syncEngine.observeEncryptedCollection("notes", CryptoDomain.NOTES_TASKS).collect { blobs ->
                        val existingIds = db.notesTasksDao().observeNotes().first().map { it.id }.toSet()
                        val latestProfile = prefs.profileFlow.first()
                        blobs.forEach { blob ->
                            runCatching { json.decodeFromString(SyncedNoteDto.serializer(), blob.plaintextJson) }
                                .onSuccess { dto ->
                                    if (dto.deleted) {
                                        db.notesTasksDao().deleteNote(dto.id)
                                        return@onSuccess
                                    }
                                    val isNewRemote = dto.id !in existingIds && blob.ownerUid != myUid && dto.updatedAtEpochMs >= syncStartedAtMs
                                    db.notesTasksDao().upsertNote(
                                        NoteEntity(
                                            id = dto.id,
                                            title = dto.title,
                                            body = dto.body,
                                            isPinnedFridge = dto.isPinnedFridge,
                                            isPrivate = false,
                                            category = dto.category,
                                            unlockAtEpochMs = dto.unlockAtEpochMs,
                                            updatedAtEpochMs = dto.updatedAtEpochMs,
                                        ),
                                    )
                                    if (isNewRemote) {
                                        sfx.playMessageReceived()
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} shared a note",
                                            body = dto.title,
                                            route = "notes_tasks",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                        )
                                    }
                                }
                        }
                    }
                }

                launch {
                    syncEngine.observeEncryptedCollection("tasks", CryptoDomain.NOTES_TASKS).collect { blobs ->
                        val existingById = db.notesTasksDao().observeTasks().first().associateBy { it.id }
                        val latestProfile = prefs.profileFlow.first()
                        blobs.forEach { blob ->
                            runCatching { json.decodeFromString(SyncedTaskDto.serializer(), blob.plaintextJson) }
                                .onSuccess { dto ->
                                    val prev = existingById[dto.id]
                                    val isNewRemote = prev == null && blob.ownerUid != myUid && dto.createdAtEpochMs >= syncStartedAtMs
                                    val newlyDoneRemote = prev != null && !prev.completed && dto.completed && blob.updatedAtEpochMs >= syncStartedAtMs
                                    db.notesTasksDao().upsertTask(
                                        TaskEntity(
                                            id = dto.id,
                                            title = dto.title,
                                            assignedTo = dto.assignedTo,
                                            dueDateIso = dto.dueDateIso,
                                            recurrence = dto.recurrence,
                                            completed = dto.completed,
                                            thankedByPartner = dto.thankedByPartner,
                                            createdAtEpochMs = dto.createdAtEpochMs,
                                        ),
                                    )
                                    if (isNewRemote) {
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} added a task",
                                            body = dto.title,
                                            route = "notes_tasks",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                        )
                                    } else if (newlyDoneRemote) {
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} completed a task",
                                            body = dto.title,
                                            route = "notes_tasks",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                        )
                                    }
                                }
                        }
                    }
                }

                launch {
                    syncEngine.observeEncryptedCollection("places", CryptoDomain.LOCATION).collect { blobs ->
                        val existingIds = db.placesDao().observeAll().first().map { it.id }.toSet()
                        val latestProfile = prefs.profileFlow.first()
                        blobs.forEach { blob ->
                            runCatching { json.decodeFromString(SyncedPlaceDto.serializer(), blob.plaintextJson) }
                                .onSuccess { dto ->
                                    if (dto.deleted) {
                                        db.placesDao().deleteById(dto.id)
                                        return@onSuccess
                                    }
                                    val isNewRemote = dto.id !in existingIds && blob.ownerUid != myUid && dto.createdAtEpochMs >= syncStartedAtMs
                                    db.placesDao().upsert(
                                        PlaceMemoryEntity(
                                            id = dto.id,
                                            name = dto.name,
                                            city = dto.city,
                                            country = dto.country,
                                            category = dto.category,
                                            latitude = dto.latitude,
                                            longitude = dto.longitude,
                                            visitedDateIso = dto.visitedDateIso,
                                            isWishlist = dto.isWishlist,
                                            rating = dto.rating,
                                            memoryNote = dto.memoryNote,
                                            createdAtEpochMs = dto.createdAtEpochMs,
                                        ),
                                    )
                                    if (isNewRemote) {
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} pinned a place",
                                            body = "${dto.name} · ${dto.city}",
                                            route = "atlas",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                            partnerAvatarPath = latestProfile.partnerAvatarPath,
                                        )
                                    }
                                }
                        }
                    }
                }

                launch {
                    syncEngine.observeEncryptedCollection("health_daily_logs", CryptoDomain.HEALTH).collect { blobs ->
                        val latestProfile = prefs.profileFlow.first()
                        blobs.forEach { blob ->
                            if (blob.ownerUid == myUid) return@forEach
                            runCatching { json.decodeFromString(SyncedHealthLogDto.serializer(), blob.plaintextJson) }
                                .onSuccess { dto ->
                                    // Live-sync shared cycle, period & intimacy records into Room when partner shares FULL
                                    if (blob.sharingLevel == HealthSharingLevel.FULL.name) {
                                        val existing = db.healthDao().getByDate(dto.dateIso)
                                        if (existing == null || dto.updatedAtEpochMs >= existing.updatedAtEpochMs) {
                                            db.healthDao().upsertLog(
                                                HealthDailyLogEntity(
                                                    dateIso = dto.dateIso,
                                                    isPeriodDay = dto.isPeriodDay,
                                                    flowLevel = dto.flowLevel,
                                                    symptomsCsv = dto.symptomsCsv,
                                                    intimacyCount = dto.intimacyCount,
                                                    intimacySessionsJson = dto.intimacySessionsJson,
                                                    notes = dto.notes,
                                                    sharingLevel = blob.sharingLevel,
                                                    updatedAtEpochMs = dto.updatedAtEpochMs,
                                                ),
                                            )
                                        }
                                    }
                                    _partnerHealthHint.value = when {
                                        blob.sharingLevel == HealthSharingLevel.HINTS_ONLY.name ->
                                            if (dto.isPeriodDay) "Care hint: Extra patience, rest, and warm drinks help today." else null
                                        dto.isPeriodDay -> "${latestProfile.partnerName} logged period day (${dto.flowLevel.lowercase()}) on ${dto.dateIso}"
                                        dto.intimacyCount > 0 -> "Shared intimacy logged (${dto.intimacyCount}x on ${dto.dateIso})"
                                        else -> null
                                    }
                                    if (dto.updatedAtEpochMs >= syncStartedAtMs) {
                                        notifications.notifyPartnerActivity(
                                            title = "${latestProfile.partnerName} updated Cycle & care",
                                            body = if (dto.isPeriodDay) "Cycle check-in updated for ${dto.dateIso}" else "Health log updated",
                                            route = "health",
                                            discreet = latestProfile.discreetLockscreenNotifs,
                                            customSoundUri = latestProfile.notificationSoundUri,
                                        )
                                    }
                                }
                        }
                    }
                }

                // Live Bi-Directional Theme & Encrypted Wallpaper Image Sync
                launch {
                    syncEngine.observeEncryptedTheme().collect { themeJson ->
                        runCatching { json.decodeFromString(CustomThemeSpec.serializer(), themeJson) }
                            .onSuccess { remoteTheme ->
                                val local = prefs.themeSpecFlow.first()
                                if (!local.syncedWithPartner) return@onSuccess
                                if (remoteTheme.updatedByUid == myUid && remoteTheme.updatedAtEpochMs <= local.updatedAtEpochMs) return@onSuccess

                                val resolvedWallpapers = remoteTheme.wallpapers.toMutableMap()
                                val wpDir = File(context.filesDir, "wallpapers").apply {
                                    mkdirs()
                                    File(this, ".nomedia").apply { if (!exists()) createNewFile() }
                                }
                                remoteTheme.wallpapers.forEach { (slot, cfg) ->
                                    val blobId = cfg.vaultItemId
                                    if (isSafeBlobId(blobId)) {
                                        val localFile = File(wpDir, "wp_$blobId.jpg")
                                        if (!localFile.exists() || localFile.length() == 0L) {
                                            val bytes = syncEngine.downloadDecryptedBinaryBlob(blobId!!, CryptoDomain.THEME)
                                            if (bytes != null && bytes.isNotEmpty()) {
                                                runCatching { writeBytesAtomically(localFile, bytes) }
                                            }
                                        }
                                        if (localFile.exists() && localFile.length() > 0L) {
                                            resolvedWallpapers[slot] = cfg.copy(localUri = localFile.toURI().toString())
                                        }
                                    }
                                }
                                val merged = remoteTheme.copy(wallpapers = resolvedWallpapers)
                                if (merged != local) {
                                    prefs.saveTheme(merged)
                                    pruneUnusedWallpapers(wpDir, merged.wallpapers.values.map { it.localUri })
                                    if (remoteTheme.updatedByUid.isNotBlank() &&
                                        remoteTheme.updatedByUid != myUid &&
                                        remoteTheme.updatedAtEpochMs >= syncStartedAtMs
                                    ) {
                                        val p = prefs.profileFlow.first()
                                        notifications.notifyPartnerActivity(
                                            title = "${p.partnerName} updated your shared look",
                                            body = "New theme & wallpaper synced automatically",
                                            route = "theme_studio",
                                            discreet = p.discreetLockscreenNotifs,
                                            customSoundUri = p.notificationSoundUri,
                                        )
                                    }
                                }
                            }
                    }
                }

                // Live Synced Partner Mood Status
                launch {
                    syncEngine.observeGameState("mood_state").collect { raw ->
                        runCatching { json.decodeFromString(SyncedMoodStateDto.serializer(), raw) }
                            .onSuccess { state ->
                                lastRemoteMoodMap = state.byUid
                                val partnerEntry = state.byUid.entries.firstOrNull { it.key != myUid }?.value ?: return@onSuccess
                                val p = prefs.profileFlow.first()
                                if (partnerEntry.mood != p.partnerMood || partnerEntry.updatedAtEpochMs > p.partnerMoodUpdatedAtMs) {
                                    val shouldNotify = partnerEntry.updatedAtEpochMs >= syncStartedAtMs && partnerEntry.mood != p.partnerMood
                                    prefs.updateProfile {
                                        it.copy(
                                            partnerMood = partnerEntry.mood,
                                            partnerMoodUpdatedAtMs = partnerEntry.updatedAtEpochMs,
                                        )
                                    }
                                    if (shouldNotify) {
                                        notifications.notifyPartnerActivity(
                                            title = p.partnerName,
                                            body = "Status: ${partnerEntry.mood}",
                                            route = "home",
                                            discreet = p.discreetLockscreenNotifs,
                                            customSoundUri = p.notificationSoundUri,
                                        )
                                    }
                                }
                            }
                    }
                }

                // Live Synced Partner Profile Avatar
                launch {
                    syncEngine.observeGameState("avatar_state").collect { raw ->
                        runCatching { json.decodeFromString(SyncedAvatarStateDto.serializer(), raw) }
                            .onSuccess { state ->
                                lastRemoteAvatarMap = state.byUid
                                val partnerAvatar = state.byUid.entries.firstOrNull { it.key != myUid }?.value ?: return@onSuccess
                                val p = prefs.profileFlow.first()
                                if (isSafeBlobId(partnerAvatar.blobId) &&
                                    (partnerAvatar.blobId != p.partnerAvatarBlobId || p.partnerAvatarPath.isBlank() || !File(p.partnerAvatarPath).exists())
                                ) {
                                    val bytes = syncEngine.downloadDecryptedBinaryBlob(partnerAvatar.blobId, CryptoDomain.THEME)
                                    if (bytes != null && bytes.isNotEmpty()) {
                                        val dir = File(context.filesDir, "avatars").apply {
                                            mkdirs()
                                            File(this, ".nomedia").apply { if (!exists()) createNewFile() }
                                        }
                                        val outFile = File(dir, "partner_avatar_${partnerAvatar.blobId}.jpg")
                                        writeBytesAtomically(outFile, bytes)
                                        val prevPath = p.partnerAvatarPath
                                        prefs.updateProfile {
                                            it.copy(
                                                partnerAvatarPath = outFile.absolutePath,
                                                partnerAvatarBlobId = partnerAvatar.blobId,
                                            )
                                        }
                                        if (prevPath.isNotBlank() && prevPath != outFile.absolutePath) {
                                            runCatching { File(prevPath).delete() }
                                        }
                                    }
                                }
                            }
                    }
                }

                // Live Directional Picture Widgets (Mutex-deduplicated so v2 + legacy collectors never double-download or double-notify!)
                suspend fun applyIncomingPartnerWidget(dto: SyncedWidgetPhotoDto) {
                    if (dto.senderUid.isNotBlank() && dto.senderUid == myUid) return
                    if (!isSafeBlobId(dto.blobId)) return
                    widgetApplyMutex.withLock {
                        val p = prefs.profileFlow.first()
                        if (dto.blobId == p.widgetPhotoBlobId) return@withLock
                        val bytes = syncEngine.downloadDecryptedBinaryBlob(dto.blobId, CryptoDomain.VAULT_SHARED)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val dir = File(context.filesDir, "widget_cache").apply {
                                mkdirs()
                                File(this, ".nomedia").apply { if (!exists()) createNewFile() }
                            }
                            val outFile = File(dir, "wg_${dto.blobId}.jpg")
                            writeBytesAtomically(outFile, bytes)
                            val prevPath = p.widgetPhotoPath
                            prefs.updateProfile {
                                it.copy(
                                    widgetPhotoPath = outFile.absolutePath,
                                    widgetPhotoCaption = dto.caption.ifBlank { dto.overlayText },
                                    widgetPhotoSender = dto.senderName.ifBlank { p.partnerName },
                                    widgetPhotoUpdatedAtMs = dto.createdAtEpochMs,
                                    widgetPhotoBlobId = dto.blobId,
                                )
                            }
                            if (prevPath.isNotBlank() && prevPath != outFile.absolutePath) {
                                runCatching { File(prevPath).delete() }
                            }
                            LovePictureWidget.refreshAll(context)
                            if (dto.vaultItemId.isBlank()) {
                                runCatching {
                                    val archiveId = "wg_${dto.blobId.takeLast(14)}"
                                    if (db.vaultDao().getById(archiveId) == null) {
                                        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
                                        val aad = "vault|${VaultScope.SHARED}|$archiveId".toByteArray(Charsets.UTF_8)
                                        val encFile = bytes.inputStream().use { input ->
                                            vaultStorage.encryptStreamToVault(
                                                source = input,
                                                scope = VaultScope.SHARED,
                                                itemId = archiveId,
                                                fileKey = fileKey,
                                                aad = aad,
                                            )
                                        }
                                        db.vaultDao().upsert(
                                            VaultItemEntity(
                                                id = archiveId,
                                                ownerUid = dto.senderUid.ifBlank { "partner" },
                                                scope = VaultScope.SHARED.name,
                                                albumName = "Widget Snaps",
                                                mimeType = "image/jpeg",
                                                localEncryptedPath = encFile.absolutePath,
                                                wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
                                                caption = dto.caption.ifBlank { dto.overlayText }.ifBlank { "Widget snap from ${dto.senderName.ifBlank { p.partnerName }}" },
                                                sizeBytes = encFile.length(),
                                                createdAtEpochMs = dto.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                            ),
                                        )
                                    }
                                }
                            }
                            if (dto.createdAtEpochMs >= syncStartedAtMs) {
                                sfx.playMessageReceived()
                                haptics.tick()
                                notifications.notifyPartnerActivity(
                                    title = "${dto.senderName.ifBlank { p.partnerName }} updated your Picture Widget",
                                    body = dto.caption.ifBlank { "New photo on your home screen!" },
                                    route = "home",
                                    discreet = p.discreetLockscreenNotifs,
                                    customSoundUri = p.notificationSoundUri,
                                )
                            }
                        }
                    }
                }
                launch {
                    syncEngine.observeGameState("widget_photo_v2").collect { raw ->
                        runCatching { json.decodeFromString(SyncedDirectionalWidgetsDto.serializer(), raw) }
                            .onSuccess { mapDto ->
                                lastRemoteWidgetMap = mapDto.bySenderUid
                                val partnerSnap = mapDto.bySenderUid.entries
                                    .firstOrNull { it.key != myUid }?.value
                                    ?: return@onSuccess
                                applyIncomingPartnerWidget(partnerSnap)
                            }
                    }
                }
                launch {
                    syncEngine.observeGameState("widget_photo").collect { raw ->
                        runCatching { json.decodeFromString(SyncedWidgetPhotoDto.serializer(), raw) }
                            .onSuccess { dto ->
                                if (dto.senderUid != myUid) {
                                    applyIncomingPartnerWidget(dto)
                                }
                            }
                    }
                }

                // Live Synced Pill Schedule & Pill Intakes across BOTH phones
                launch {
                    syncEngine.observeGameState("pill_sync").collect { raw ->
                        runCatching { json.decodeFromString(SyncedPillPackDto.serializer(), raw) }
                            .onSuccess { dto ->
                                if (dto.updatedByUid == myUid) return@onSuccess
                                val p = prefs.profileFlow.first()
                                val existingSchedule = db.healthDao().getPillScheduleOnce()
                                val packStart = dto.packStartDateIso.ifBlank { existingSchedule?.packStartDateIso ?: LocalDate.now().toString() }
                                db.healthDao().upsertPillSchedule(
                                    PillScheduleEntity(
                                        id = "pill_primary",
                                        name = dto.scheduleName.ifBlank { "Daily pill pack" },
                                        packType = dto.packType,
                                        packStartDateIso = packStart,
                                        reminderHour = dto.reminderHour,
                                        reminderMinute = dto.reminderMinute,
                                        partnerBackupNudgeMinutes = dto.partnerBackupNudgeMinutes,
                                        partnerBackupEnabled = dto.partnerBackupEnabled,
                                        pillsRemainingInStock = existingSchedule?.pillsRemainingInStock ?: 28,
                                        urgentAlarmEnabled = dto.urgentAlarmEnabled,
                                        snoozeMinutes = dto.snoozeMinutes,
                                        discreetNotification = dto.discreetNotification,
                                    ),
                                )
                                com.loveconnect.app.feature.health.PillAlarmReceiver.scheduleDailyReminder(
                                    context = context,
                                    hour = dto.reminderHour,
                                    minute = dto.reminderMinute,
                                    pillName = dto.scheduleName.ifBlank { "Daily pill pack" },
                                    urgentAlarm = dto.urgentAlarmEnabled,
                                    snoozeMinutes = dto.snoozeMinutes,
                                    discreet = dto.discreetNotification,
                                )
                                if (dto.intakesByDateIso[LocalDate.now().toString()] == true) {
                                    com.loveconnect.app.feature.health.PillAlarmReceiver.cancelActiveAlarmNotification(context)
                                }
                                if (existingSchedule?.packStartDateIso != packStart || dto.intakesByDateIso.isEmpty()) {
                                    db.healthDao().clearAllPillIntakes()
                                }
                                dto.intakesByDateIso.forEach { (dateIso, taken) ->
                                    db.healthDao().upsertPillIntake(
                                        PillIntakeEntity(
                                            dateIso = dateIso,
                                            scheduleId = "pill_primary",
                                            taken = taken,
                                            takenAtEpochMs = if (taken) dto.updatedAtEpochMs else null,
                                        ),
                                    )
                                }
                                if (dto.updatedAtEpochMs >= syncStartedAtMs) {
                                    val todayTaken = dto.intakesByDateIso[LocalDate.now().toString()] == true
                                    notifications.notifyPartnerActivity(
                                        title = "${p.partnerName} · Daily pill",
                                        body = if (todayTaken) "Logged today's pill!" else "Updated daily pill schedule",
                                        route = "health",
                                        discreet = p.discreetLockscreenNotifs,
                                        customSoundUri = p.notificationSoundUri,
                                        partnerAvatarPath = p.partnerAvatarPath,
                                    )
                                }
                            }
                    }
                }

                // Live Synced Shared Living Bloom Companion
                launch {
                    syncEngine.observeGameState("bloom_state").collect { raw ->
                        runCatching { json.decodeFromString(SyncedBloomStateDto.serializer(), raw) }
                            .onSuccess { dto ->
                                val cur = prefs.profileFlow.first().bloomPoints
                                if (dto.points > cur) {
                                    prefs.updateProfile { it.copy(bloomPoints = dto.points) }
                                }
                            }
                    }
                }

                // Live Global Daily Question & Love Coupons Sync + Partner Notifications
                launch {
                    syncEngine.observeGameState("daily_question").collect { raw ->
                        val prevCount = parseDailyQuestionState(prefs.profileFlow.first().dailyQuestionStateJson).answersByUid.size
                        mergeRemoteDailyQuestion(raw)
                        val after = parseDailyQuestionState(prefs.profileFlow.first().dailyQuestionStateJson)
                        if (after.answersByUid.size > prevCount && after.answersByUid.keys.any { it != myUid }) {
                            val p = prefs.profileFlow.first()
                            notifications.notifyPartnerActivity(
                                title = "${p.partnerName} answered today's question",
                                body = if (after.answersByUid.size >= 2) "Both answers are unlocked!" else "Answer now to unlock both!",
                                route = "rituals",
                                discreet = p.discreetLockscreenNotifs,
                                customSoundUri = p.notificationSoundUri,
                            )
                        }
                    }
                }
                launch {
                    syncEngine.observeGameState("love_coupons").collect { raw ->
                        val prev = parseLoveCoupons(prefs.profileFlow.first().loveCouponsJson)
                        mergeRemoteLoveCoupons(raw)
                        val after = parseLoveCoupons(prefs.profileFlow.first().loveCouponsJson)
                        val newlyRedeemed = after.firstOrNull { c ->
                            c.redeemed && prev.firstOrNull { it.id == c.id }?.redeemed == false && c.redeemedBy != prefs.profileFlow.first().myName
                        }
                        if (newlyRedeemed != null) {
                            val p = prefs.profileFlow.first()
                            notifications.notifyPartnerActivity(
                                title = "${p.partnerName} redeemed a love coupon!",
                                body = newlyRedeemed.title,
                                route = "rituals",
                                discreet = p.discreetLockscreenNotifs,
                                customSoundUri = p.notificationSoundUri,
                            )
                        }
                    }
                }

                // Live Cross-Phone E2EE Shared Vault & Chat Media Sync
                launch {
                    syncEngine.observeDeletedVaultIds().collect { ids ->
                        if (ids.isNotEmpty()) {
                            deletedVaultIdSet.addAll(ids)
                            ids.forEach { id ->
                                db.vaultDao().getById(id)?.let { existing ->
                                    runCatching { File(existing.localEncryptedPath).delete() }
                                    db.vaultDao().deleteById(id)
                                }
                            }
                        }
                    }
                }

                launch {
                    syncEngine.observeSharedVaultItems().collect { remoteItems ->
                        val shreddedIds = prefs.profileFlow.first().shreddedViewOnceIdsCsv
                            .split(',').filter { it.isNotBlank() }.toSet()
                        deletedVaultIdSet.addAll(shreddedIds)
                        remoteItems.forEach { dto ->
                            runCatching {
                                if (dto.id in deletedVaultIdSet || (dto.viewOnce && dto.id in shreddedIds)) return@runCatching
                                val scopeEnum = runCatching { VaultScope.valueOf(dto.scope) }
                                    .getOrDefault(VaultScope.SHARED)
                                val canonicalFile = vaultStorage.blobFileFor(scopeEnum, dto.id)
                                val existing = db.vaultDao().getById(dto.id)
                                val albumName = if (dto.viewOnce) VIEW_ONCE_ALBUM_SENTINEL else dto.albumName
                                val keyChanged = existing != null && existing.wrappedFileKeyB64 != dto.wrappedFileKeyB64
                                if (keyChanged && canonicalFile.exists()) {
                                    runCatching { canonicalFile.delete() }
                                }
                                val entity = VaultItemEntity(
                                    id = dto.id,
                                    ownerUid = dto.ownerUid,
                                    scope = dto.scope,
                                    albumName = albumName,
                                    mimeType = dto.mimeType,
                                    localEncryptedPath = if (!keyChanged) {
                                        existing?.localEncryptedPath?.takeIf { File(it).exists() } ?: canonicalFile.absolutePath
                                    } else canonicalFile.absolutePath,
                                    driveFileId = dto.driveFileId ?: existing?.driveFileId,
                                    wrappedFileKeyB64 = dto.wrappedFileKeyB64,
                                    caption = dto.caption,
                                    sizeBytes = if (!keyChanged && canonicalFile.exists() && canonicalFile.length() > 0L) canonicalFile.length() else dto.sizeBytes,
                                    createdAtEpochMs = dto.createdAtEpochMs,
                                )
                                db.vaultDao().upsert(entity)
                                if (keyChanged || !canonicalFile.exists() || canonicalFile.length() == 0L) {
                                    launch {
                                        runCatching { ensureVaultItemDownloaded(entity) }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sync shared 5 TB Google Family Drive folder ID E2EE between both phones
                launch {
                    syncEngine.observeGameState("drive_folder").collect { remoteFolderId ->
                        val clean = remoteFolderId.trim()
                        if (GoogleDriveVaultStore.isValidDriveId(clean)) {
                            val cur = prefs.profileFlow.first()
                            if (cur.driveSharedFolderId != clean) {
                                prefs.updateProfile { it.copy(driveSharedFolderId = clean) }
                            }
                        }
                    }
                }

                // Live E2EE Synced TikTok-Style Chat Streak across both phones
                launch {
                    syncEngine.observeGameState("chat_streak").collect { raw ->
                        runCatching { json.decodeFromString(ChatStreakState.serializer(), raw) }
                            .onSuccess { remote ->
                                prefs.updateProfile { p ->
                                    val merged = ChatStreakEngine.merge(parseChatStreak(p.chatStreakJson), remote)
                                    p.copy(chatStreakJson = json.encodeToString(ChatStreakState.serializer(), merged))
                                }
                            }
                    }
                }

                // Live Partner Online/Offline Presence, Typing Indicator & E2EE Delivered/Seen Receipts
                if (effectivePartnerUid.isNotBlank()) {
                    launch {
                        syncEngine.observePartnerPresence(effectivePartnerUid).collect { pState ->
                            _partnerPresence.value = pState
                            _partnerTypingInChat.value = pState.typingInChat
                            partnerTypingTimeoutJob?.cancel()
                            if (pState.typingInChat) {
                                partnerTypingTimeoutJob = launch {
                                    delay(6_500L)
                                    _partnerTypingInChat.value = false
                                }
                            }
                        }
                    }
                }
                // Live E2EE Synced Pinned Chat Messages
                launch {
                    syncEngine.observeGameState("chat_pins").collect { raw ->
                        runCatching { json.decodeFromString(SyncedPinnedMessagesDto.serializer(), raw) }
                            .onSuccess { dto ->
                                val cleanCsv = dto.pinnedIds.filter { it.isNotBlank() }.distinct().take(25).joinToString(",")
                                prefs.updateProfile { p ->
                                    if (p.pinnedMessageIdsCsv != cleanCsv) p.copy(pinnedMessageIdsCsv = cleanCsv) else p
                                }
                            }
                    }
                }
                // Live E2EE Synced Settings Birthdays across both phones
                launch {
                    syncEngine.observeGameState("birthdays_sync").collect { raw ->
                        runCatching { json.decodeFromString(SyncedBirthdaysDto.serializer(), raw) }
                            .onSuccess { dto ->
                                lastRemoteBirthdayMap = dto.byUid
                                val myEntry = dto.byUid[myUid]
                                val partnerEntry = dto.byUid.entries.firstOrNull { it.key != myUid }
                                prefs.updateProfile { p ->
                                    var next = p
                                    if (partnerEntry != null && next.partnerBirthdayIso != partnerEntry.value.trim()) {
                                        next = next.copy(partnerBirthdayIso = partnerEntry.value.trim())
                                    }
                                    if (myEntry != null && next.myBirthdayIso.isBlank() && myEntry.isNotBlank()) {
                                        next = next.copy(myBirthdayIso = myEntry.trim())
                                    }
                                    next
                                }
                            }
                    }
                }
                launch {
                    syncEngine.observeGameState("chat_receipts").collect { raw ->
                        runCatching { json.decodeFromString(SyncedChatReceiptsDto.serializer(), raw) }
                            .onSuccess { dto ->
                                val merged = cachedChatReceipts.toMutableMap()
                                dto.byUid.forEach { (uid, entry) ->
                                    val prev = merged[uid]
                                    merged[uid] = ChatReceiptEntryDto(
                                        lastDeliveredEpochMs = maxOf(prev?.lastDeliveredEpochMs ?: 0L, entry.lastDeliveredEpochMs),
                                        lastSeenEpochMs = maxOf(prev?.lastSeenEpochMs ?: 0L, entry.lastSeenEpochMs),
                                    )
                                }
                                cachedChatReceipts = merged
                                val partnerEntry = merged.entries.firstOrNull { it.key != myUid }?.value
                                if (partnerEntry != null) {
                                    _partnerChatReceipt.value = PartnerChatReceiptState(
                                        lastDeliveredEpochMs = partnerEntry.lastDeliveredEpochMs,
                                        lastSeenEpochMs = partnerEntry.lastSeenEpochMs,
                                    )
                                }
                            }
                    }
                }
                launch {
                    syncEngine.observeGameState("chat_reactions").collect { raw ->
                        runCatching { json.decodeFromString(SyncedChatReactionsDto.serializer(), raw) }
                            .onSuccess { dto ->
                                if (dto.reactions.isEmpty()) return@onSuccess
                                cachedChatReactions = cachedChatReactions + dto.reactions
                                dto.reactions.forEach { (msgId, rx) ->
                                    db.messageDao().setReaction(msgId, rx.takeIf { it.isNotBlank() })
                                }
                            }
                    }
                }

                // Live Canonical Bi-Directional Cycle & Care Snapshot Sync across both partners
                launch {
                    syncEngine.observeGameState("cycle_care_sync").collect { raw ->
                        runCatching { json.decodeFromString(SyncedCycleCareSnapshotDto.serializer(), raw) }
                            .onSuccess { snap ->
                                if (snap.updatedByUid == myUid) return@onSuccess
                                val localLogs = db.healthDao().observeAllLogs().first()
                                val localLatestMs = localLogs.maxOfOrNull { it.updatedAtEpochMs } ?: 0L
                                if (snap.updatedAtEpochMs > 0L && snap.updatedAtEpochMs <= localLatestMs) {
                                    return@onSuccess
                                }
                                val p = prefs.profileFlow.first()
                                // Replace period days cleanly with authoritative partner set so old starter dates never linger!
                                db.healthDao().clearAllPeriodDays()
                                snap.dailyLogs.forEach { dto ->
                                    val existing = db.healthDao().getByDate(dto.dateIso)
                                    val shouldPeriod = dto.dateIso in snap.periodDatesIso || dto.isPeriodDay
                                    db.healthDao().upsertLog(
                                        HealthDailyLogEntity(
                                            dateIso = dto.dateIso,
                                            isPeriodDay = shouldPeriod,
                                            flowLevel = if (shouldPeriod) dto.flowLevel.ifBlank { FlowLevel.LIGHT.name } else FlowLevel.NONE.name,
                                            symptomsCsv = dto.symptomsCsv,
                                            intimacyCount = maxOf(dto.intimacyCount, existing?.intimacyCount ?: 0),
                                            intimacySessionsJson = if (dto.intimacyCount >= (existing?.intimacyCount ?: 0)) dto.intimacySessionsJson else (existing?.intimacySessionsJson ?: "[]"),
                                            notes = dto.notes.ifBlank { existing?.notes.orEmpty() },
                                            sharingLevel = HealthSharingLevel.FULL.name,
                                            updatedAtEpochMs = maxOf(dto.updatedAtEpochMs, snap.updatedAtEpochMs),
                                        ),
                                    )
                                }
                                snap.periodDatesIso.forEach { iso ->
                                    val ex = db.healthDao().getByDate(iso)
                                    if (ex == null || !ex.isPeriodDay) {
                                        db.healthDao().upsertLog(
                                            (ex ?: HealthDailyLogEntity(dateIso = iso, updatedAtEpochMs = snap.updatedAtEpochMs)).copy(
                                                isPeriodDay = true,
                                                flowLevel = ex?.flowLevel?.takeIf { it != FlowLevel.NONE.name } ?: FlowLevel.MEDIUM.name,
                                                updatedAtEpochMs = snap.updatedAtEpochMs,
                                            ),
                                        )
                                    }
                                }
                                if (snap.updatedAtEpochMs >= syncStartedAtMs) {
                                    notifications.notifyPartnerActivity(
                                        title = "${p.partnerName} updated Cycle & care",
                                        body = "Cycle calendar & daily logs synced live",
                                        route = "health",
                                        discreet = p.discreetLockscreenNotifs,
                                        customSoundUri = p.notificationSoundUri,
                                    )
                                }
                            }
                    }
                }

                // Live E2EE Synced Vault Drive File IDs (allows partner backfill to sync driveFileId back cleanly!)
                launch {
                    syncEngine.observeGameState("vault_drive_ids").collect { raw ->
                        runCatching { json.decodeFromString(vaultDriveIdsMapSerializer, raw) }
                            .onSuccess { idMap ->
                                idMap.forEach { (vaultId, driveId) ->
                                    if (GoogleDriveVaultStore.isValidDriveId(driveId)) {
                                        val existing = db.vaultDao().getById(vaultId)
                                        if (existing != null && existing.driveFileId.isNullOrBlank()) {
                                            db.vaultDao().upsert(existing.copy(driveFileId = driveId))
                                        }
                                    }
                                }
                            }
                    }
                }

                // Live E2EE Synced Couple Companion Dog Pet across both phones
                launch {
                    syncEngine.observeGameState("pet_dog").collect { raw ->
                        runCatching { json.decodeFromString(CouplePetState.serializer(), raw) }
                            .onSuccess { remote ->
                                var prevPetSnapshot = CouplePetState()
                                var mergedSnapshot = remote
                                var partnerNameSnap = "Partner"
                                var discreetSnap = true
                                var notifUriSnap = ""
                                prefs.updateProfile { p ->
                                    prevPetSnapshot = parseCouplePet(p.couplePetJson)
                                    mergedSnapshot = CouplePetEngine.merge(prevPetSnapshot, remote)
                                    partnerNameSnap = p.partnerName
                                    discreetSnap = p.discreetLockscreenNotifs
                                    notifUriSnap = p.notificationSoundUri
                                    p.copy(couplePetJson = json.encodeToString(CouplePetState.serializer(), mergedSnapshot))
                                }
                                val isFromPartner = if (remote.lastActionByUid.isNotBlank()) {
                                    remote.lastActionByUid != myUid
                                } else {
                                    remote.lastActionByName.isNotBlank() &&
                                        !remote.lastActionByName.equals(prefs.profileFlow.first().myName, ignoreCase = true)
                                }
                                if (remote.lastActionEpochMs > prevPetSnapshot.lastActionEpochMs &&
                                    remote.lastActionEpochMs >= syncStartedAtMs &&
                                    isFromPartner
                                ) {
                                    val isNewDelivery = remote.lastDeliveryEpochMs > prevPetSnapshot.lastDeliveryEpochMs &&
                                        remote.lastDeliveryNote.isNotBlank() &&
                                        remote.lastDeliveryFromUid != myUid
                                    sfx.playPetHappy()
                                    haptics.lightTap()
                                    val bubbleLine = if (isNewDelivery) {
                                        "Paw-mail from ${remote.lastDeliveryFromName.ifBlank { partnerNameSnap }}: \"${remote.lastDeliveryNote}\""
                                    } else {
                                        "${remote.lastActionSummary}!"
                                    }
                                    emitPetPulse(
                                        trigger = if (isNewDelivery) "love_delivery" else "partner_pet_care",
                                        customLine = bubbleLine,
                                        animAction = if (isNewDelivery) "delivery" else "celebrate",
                                    )
                                    notifications.notifyPartnerActivity(
                                        title = if (isNewDelivery) "${mergedSnapshot.name} brought you paw-mail!" else "${mergedSnapshot.name} is wagging!",
                                        body = if (isNewDelivery) {
                                            "${remote.lastDeliveryFromName.ifBlank { partnerNameSnap }}: ${remote.lastDeliveryNote}"
                                        } else {
                                            remote.lastActionSummary.ifBlank { "$partnerNameSnap played with ${mergedSnapshot.name}" }
                                        },
                                        route = "home",
                                        discreet = discreetSnap,
                                        customSoundUri = notifUriSnap,
                                    )
                                }
                            }
                    }
                }
            }
        }
    }

    suspend fun publishLivePairingCode(code: String): Result<Unit> {
        return syncEngine.publishPairingOffer(code).map { }
    }

    fun observeLivePairingAccepted(code: String): Flow<PairingHandshakeResult> =
        syncEngine.observePairingOfferClaimed(code)

    suspend fun completePairing(
        myName: String,
        partnerName: String,
        startDateIso: String,
        partnerCode: String,
        partnerPubKeyFingerprint: String?,
        isClaimingRemoteCode: Boolean = false,
    ): Result<Unit> = runCatching {
        if (syncEngine.isFirebaseConfigured && isClaimingRemoteCode) {
            val res = syncEngine.claimPairingOffer(partnerCode, partnerPubKeyFingerprint).getOrThrow()
            finalizePairedProfile(myName, partnerName, startDateIso, res)
            return@runCatching
        }

        val localKeys = keyStore.getOrCreateMyIdentity()
        val peerKeys = CoupleCryptoEngine.generateIdentityKeyPair()
        val seal = CoupleCryptoEngine.computeSafetySeal(localKeys.publicKey, peerKeys.publicKey)
        val coupleId = "cpl_${partnerCode.replace("-", "").lowercase()}"
        prefs.updateProfile {
            it.copy(
                myName = myName.ifBlank { "You" },
                partnerName = partnerName.ifBlank { "Partner" },
                coupleId = coupleId,
                isPaired = true,
                relationshipStartIso = startDateIso,
                safetySealWords = seal.words.joinToString(" · "),
            )
        }
        ensureStarterDataIfEmpty()
    }

    suspend fun finalizePairedProfile(
        myName: String,
        partnerName: String,
        startDateIso: String,
        handshake: PairingHandshakeResult,
    ) {
        prefs.updateProfile {
            it.copy(
                myName = myName.ifBlank { "You" },
                partnerName = partnerName.ifBlank { "Partner" },
                coupleId = handshake.coupleId,
                partnerUid = handshake.partnerUid,
                isPaired = true,
                relationshipStartIso = startDateIso,
                safetySealWords = handshake.keyMaterial.safetySeal.words.joinToString(" · "),
            )
        }
        ensureStarterDataIfEmpty()
        startLiveSyncIfPaired(handshake.partnerUid)
    }

    suspend fun updateMyMood(mood: String) {
        val clean = mood.trim().take(36)
        val now = System.currentTimeMillis()
        prefs.updateProfile { it.copy(myMood = clean) }
        showTopToast("Status set to \"$clean\"")
        val uid = syncEngine.currentUid ?: "me"
        val curP = prefs.profileFlow.first()
        val mergedMap = lastRemoteMoodMap.toMutableMap().apply {
            if (curP.partnerUid.isNotBlank() && curP.partnerMood.isNotBlank() && !containsKey(curP.partnerUid)) {
                put(curP.partnerUid, MoodEntryDto(mood = curP.partnerMood, updatedAtEpochMs = curP.partnerMoodUpdatedAtMs))
            }
            put(uid, MoodEntryDto(mood = clean, updatedAtEpochMs = now))
        }
        lastRemoteMoodMap = mergedMap
        val payload = SyncedMoodStateDto(byUid = mergedMap)
        syncScope.launch {
            syncEngine.pushGameState("mood_state", json.encodeToString(SyncedMoodStateDto.serializer(), payload))
        }
    }

    suspend fun growBloom(delta: Int = 2) {
        val uid = syncEngine.currentUid ?: "me"
        var nextPts = 0
        prefs.updateProfile { p ->
            nextPts = (p.bloomPoints + delta).coerceAtMost(9999)
            p.copy(bloomPoints = nextPts)
        }
        syncScope.launch {
            syncEngine.pushGameState(
                "bloom_state",
                json.encodeToString(
                    SyncedBloomStateDto.serializer(),
                    SyncedBloomStateDto(points = nextPts, lastUpdatedByUid = uid, updatedAtEpochMs = System.currentTimeMillis()),
                ),
            )
        }
    }

    suspend fun saveTheme(spec: CustomThemeSpec) {
        val uid = syncEngine.currentUid ?: "me"
        val stamped = spec.copy(updatedByUid = uid, updatedAtEpochMs = System.currentTimeMillis())
        prefs.saveTheme(stamped)
        if (!stamped.syncedWithPartner) return
        themePushJob?.cancel()
        themePushJob = syncScope.launch {
            delay(450L)
            syncEngine.pushEncryptedTheme(json.encodeToString(CustomThemeSpec.serializer(), stamped))
        }
    }

    /**
     * Persists a picked wallpaper permanently inside private app storage (zero expiring content:// URIs),
     * encrypts & uploads it to RTDB media_blobs so BOTH phones always sync custom wallpapers reliably!
     */
    suspend fun saveWallpaperFromUri(slot: SurfaceSlot, sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        themePushJob?.cancel()
        runCatching {
            val bytes = prepareExifOrientedPhotoBytes(maxDim = 1280, quality = 80) {
                context.contentResolver.openInputStream(sourceUri)
            }
            val blobId = "wp_${slot.name.lowercase()}_${System.currentTimeMillis()}"
            val wpDir = File(context.filesDir, "wallpapers").apply {
                mkdirs()
                File(this, ".nomedia").apply { if (!exists()) createNewFile() }
            }
            val localFile = File(wpDir, "wp_$blobId.jpg")
            writeBytesAtomically(localFile, bytes)

            val current = prefs.themeSpecFlow.first()
            val prevCfg = current.wallpapers[slot] ?: SurfaceWallpaperConfig()
            val updatedMap = current.wallpapers.toMutableMap()
            updatedMap[slot] = prevCfg.copy(
                vaultItemId = blobId,
                localUri = localFile.toURI().toString(),
            )
            val stamped = current.copy(
                wallpapers = updatedMap,
                syncedWithPartner = true,
                updatedByUid = syncEngine.currentUid ?: "me",
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            prefs.saveTheme(stamped)
            pruneUnusedWallpapers(wpDir, stamped.wallpapers.values.map { it.localUri })
            if (syncEngine.isFirebaseConfigured) {
                syncEngine.uploadEncryptedBinaryBlob(blobId, bytes, CryptoDomain.THEME)
                syncEngine.pushEncryptedTheme(json.encodeToString(CustomThemeSpec.serializer(), stamped))
            }
            showTopToast("Wallpaper synced for both phones")
        }
    }

    /**
     * Stages a picked wallpaper into private app storage without mutating DataStore or pushing to
     * partner yet, so Theme Studio can respect Settings Edit -> Cancel / Save.
     */
    suspend fun stageWallpaperFromUri(slot: SurfaceSlot, sourceUri: Uri): Result<SurfaceWallpaperConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = prepareExifOrientedPhotoBytes(maxDim = 1280, quality = 80) {
                context.contentResolver.openInputStream(sourceUri)
            }
            val blobId = "wp_${slot.name.lowercase()}_${System.currentTimeMillis()}"
            val wpDir = File(context.filesDir, "wallpapers").apply {
                mkdirs()
                File(this, ".nomedia").apply { if (!exists()) createNewFile() }
            }
            val localFile = File(wpDir, "wp_$blobId.jpg")
            writeBytesAtomically(localFile, bytes)
            SurfaceWallpaperConfig(
                vaultItemId = blobId,
                localUri = localFile.toURI().toString(),
            )
        }
    }

    /**
     * Persists a drafted theme spec, uploads any newly staged wallpaper blobs if synced with
     * partner, prunes unused wallpaper files, and saves the theme atomically.
     */
    suspend fun saveThemeAndUploadStagedWallpapers(
        spec: CustomThemeSpec,
        stagedBlobIds: Set<String> = emptySet(),
    ) = withContext(Dispatchers.IO) {
        val wpDir = File(context.filesDir, "wallpapers").apply {
            mkdirs()
            File(this, ".nomedia").apply { if (!exists()) createNewFile() }
        }
        val stamped = spec.copy(
            updatedByUid = syncEngine.currentUid ?: "me",
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        prefs.saveTheme(stamped)
        pruneUnusedWallpapers(wpDir, stamped.wallpapers.values.map { it.localUri })
        if (stamped.syncedWithPartner && syncEngine.isFirebaseConfigured) {
            stamped.wallpapers.values.forEach { cfg ->
                val blobId = cfg.vaultItemId
                if (!blobId.isNullOrBlank() && blobId in stagedBlobIds && !cfg.localUri.isNullOrBlank()) {
                    val file = runCatching { File(java.net.URI(cfg.localUri!!)) }.getOrNull()
                    if (file != null && file.exists()) {
                        runCatching {
                            syncEngine.uploadEncryptedBinaryBlob(blobId, file.readBytes(), CryptoDomain.THEME)
                        }
                    }
                }
            }
            syncEngine.pushEncryptedTheme(json.encodeToString(CustomThemeSpec.serializer(), stamped))
        }
    }

    // --- Pokes ---

    suspend fun sendPoke(pattern: PokePattern, whisper: String = "") {
        haptics.playPoke(pattern)
        sfx.playPoke(pattern)
        val now = System.currentTimeMillis()
        db.quotesAndPokesDao().upsertPoke(
            PokeHistoryEntity(
                id = UUID.randomUUID().toString(),
                senderUid = syncEngine.currentUid ?: "me",
                isFromMe = true,
                patternId = pattern.id,
                whisperNote = whisper.trim(),
                createdAtEpochMs = now,
            ),
        )
        syncEngine.pushLivePoke(pattern, whisper.trim())
        relayPushBestEffort(RelayEventType.POKE, pattern.id)
        growBloom(2)
        syncScope.launch { awardPetPassiveXp(3) }
        emitPetPulse(trigger = "poke_sent", animAction = "hop")
        val partner = prefs.profileFlow.first().partnerName
        showTopToast("Sent ${pattern.label.lowercase()} to $partner")
    }

    fun triggerCelebration(title: String, subtitle: String) {
        haptics.playPoke(PokePattern.HEARTBEAT)
        sfx.playCelebration()
        _celebrationEvents.tryEmit(CelebrationEvent(title = title, subtitle = subtitle))
    }

    // --- AI Quotes ---

    suspend fun generateFreshQuote(voice: QuoteVoice, daysTogether: Long, partnerName: String): SavedQuoteEntity {
        val recent = db.quotesAndPokesDao().observeQuotes().first().map { it.text }.toSet()
        val generated = aiQuotes.generateQuote(
            voice = voice,
            daysTogether = daysTogether,
            partnerName = partnerName,
            avoidRecent = recent,
        )
        val entity = SavedQuoteEntity(
            id = UUID.randomUUID().toString(),
            text = generated.text,
            voice = voice.name,
            source = generated.source,
            isFavorite = false,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.quotesAndPokesDao().upsertQuote(entity)
        return entity
    }

    suspend fun toggleQuoteFavorite(id: String, favorite: Boolean) {
        db.quotesAndPokesDao().setQuoteFavorite(id, favorite)
    }

    // --- E2EE Messaging ---

    suspend fun sendTextMessage(
        text: String,
        msgType: String = "text",
        vaultItemId: String? = null,
        viewOnce: Boolean = false,
        replyToId: String? = null,
        replyToSender: String? = null,
        replyToSnippet: String? = null,
        isBumped: Boolean = false,
    ) {
        if (text.isBlank() && vaultItemId == null) return
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val myUid = syncEngine.currentUid ?: "me"
        db.messageDao().upsert(
            MessageEntity(
                id = id,
                senderUid = myUid,
                isFromMe = true,
                msgType = msgType,
                bodyText = text.trim(),
                vaultItemId = vaultItemId,
                viewOnce = viewOnce,
                replyToId = replyToId,
                isSynced = !syncEngine.isFirebaseConfigured,
                createdAtEpochMs = now,
            ),
        )
        haptics.tick()
        sfx.playMessageSent()

        val dto = SyncedMessageDto(
            id = id,
            senderUid = myUid,
            msgType = msgType,
            bodyText = text.trim(),
            vaultItemId = vaultItemId,
            viewOnce = viewOnce,
            replyToId = replyToId,
            replyToSender = replyToSender,
            replyToSnippet = replyToSnippet,
            isBumped = isBumped,
            createdAtEpochMs = now,
        )

        if (syncEngine.isFirebaseConfigured) {
            if (!isDeviceOnline()) {
                haptics.error()
                updateOutgoingChatState(
                    messageId = id,
                    status = ChatSendStatus.FAILED,
                    progress = 0f,
                    errorReason = "No internet connection",
                    retryAction = {
                        syncEngine.pushEncryptedMessage(dto)
                        updateOutgoingChatState(id, ChatSendStatus.SENT)
                        db.messageDao().markSynced(id)
                    },
                )
                return
            }
            updateOutgoingChatState(id, ChatSendStatus.SENDING, progress = 0.45f)
            runCatching {
                syncEngine.pushEncryptedMessage(dto)
                updateOutgoingChatState(id, ChatSendStatus.SENT)
            }.onFailure { err ->
                haptics.error()
                updateOutgoingChatState(
                    messageId = id,
                    status = ChatSendStatus.FAILED,
                    progress = 0f,
                    errorReason = if (!isDeviceOnline()) "No internet connection" else (err.message ?: "Send failed"),
                    retryAction = {
                        syncEngine.pushEncryptedMessage(dto)
                        updateOutgoingChatState(id, ChatSendStatus.SENT)
                        db.messageDao().markSynced(id)
                    },
                )
                return
            }
        }

        syncScope.launch {
            recordChatStreakActivity(myUid, now)
            awardPetPassiveXp(2)
            growBloom(1)
        }
        emitPetPulse(trigger = "message_sent", animAction = "hop")
        val pushPreview = when (msgType) {
            "gif", "gif_vault" -> "Sent a GIF"
            "photo" -> "Sent a photo"
            "video" -> "Sent a video"
            "voice" -> text.substringBefore("|").ifBlank { "Voice message" }
            "file" -> "Sent file: ${text.trim().take(60)}"
            "call_log" -> "Call update"
            else -> text.trim().take(140)
        }
        if (msgType != "call_log") {
            relayPushBestEffort(RelayEventType.CHAT_MESSAGE, pushPreview)
        }
    }

    suspend fun editTextMessage(messageId: String, newText: String) {
        val trimmed = newText.trim()
        if (trimmed.isBlank()) return
        val existing = db.messageDao().getById(messageId) ?: return
        if (!existing.isFromMe || (existing.msgType != "text" && existing.msgType != "bump")) return
        val editedAt = System.currentTimeMillis()
        db.messageDao().updateBodyText(messageId, trimmed, editedAt)
        haptics.tick()
        syncScope.launch {
            val recentEdits = db.messageDao().observeAll().first()
                .filter { it.editedAtEpochMs > 0L }
                .takeLast(30)
                .associate { it.id to SyncedChatEditEntry(it.bodyText, it.editedAtEpochMs) }
                .toMutableMap()
            recentEdits[messageId] = SyncedChatEditEntry(trimmed, editedAt)
            syncEngine.pushGameState(
                "chat_edits",
                json.encodeToString(SyncedChatEditsMap.serializer(), SyncedChatEditsMap(recentEdits)),
            )
        }
        showTopToast("Message updated")
    }

    suspend fun sendVoiceMessage(audioFile: File, durationMs: Long) {
        if (!audioFile.exists() || audioFile.length() == 0L) return
        val durationSec = ((durationMs + 500L) / 1000L).coerceAtLeast(1L)
        val durationLabel = "%d:%02d".format(durationSec / 60L, durationSec % 60L)
        val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val scope = VaultScope.SHARED
        val aad = "vault|$scope|$itemId".toByteArray(Charsets.UTF_8)
        val encryptedFile = withContext(Dispatchers.IO) {
            audioFile.inputStream().use { input ->
                vaultStorage.encryptStreamToVault(
                    source = input,
                    scope = scope,
                    itemId = itemId,
                    fileKey = fileKey,
                    aad = aad,
                )
            }
        }
        runCatching { audioFile.delete() }
        val item = VaultItemEntity(
            id = itemId,
            ownerUid = syncEngine.currentUid ?: "me",
            scope = scope.name,
            albumName = "Voice Notes",
            mimeType = "audio/mp4",
            localEncryptedPath = encryptedFile.absolutePath,
            wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
            caption = "Voice note ($durationLabel)",
            durationMs = durationMs,
            sizeBytes = encryptedFile.length(),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.vaultDao().upsert(item)
        val pendingMsgId = UUID.randomUUID().toString()
        val msgBody = "Voice message · $durationLabel|$durationMs"
        val now = System.currentTimeMillis()
        val myUid = syncEngine.currentUid ?: "me"
        db.messageDao().upsert(
            MessageEntity(
                id = pendingMsgId,
                senderUid = myUid,
                isFromMe = true,
                msgType = "voice",
                bodyText = msgBody,
                vaultItemId = item.id,
                isSynced = false,
                createdAtEpochMs = now,
            ),
        )
        if (!isDeviceOnline()) {
            haptics.error()
            updateOutgoingChatState(
                messageId = pendingMsgId,
                status = ChatSendStatus.FAILED,
                errorReason = "No internet connection",
                retryAction = {
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.5f)
                    val s = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = false)
                    syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = "voice", bodyText = msgBody, vaultItemId = s.id, createdAtEpochMs = now))
                    db.messageDao().markSynced(pendingMsgId)
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
                },
            )
            return
        }
        updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.45f)
        runCatching {
            val syncedItem = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = false)
            updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.85f)
            syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = "voice", bodyText = msgBody, vaultItemId = syncedItem.id, createdAtEpochMs = now))
            db.messageDao().markSynced(pendingMsgId)
            updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
            haptics.tick()
            sfx.playMessageSent()
            relayPushBestEffort(RelayEventType.CHAT_MESSAGE, "Voice message · $durationLabel")
        }.onFailure { err ->
            haptics.error()
            updateOutgoingChatState(
                messageId = pendingMsgId,
                status = ChatSendStatus.FAILED,
                errorReason = if (!isDeviceOnline()) "No internet connection" else (err.message ?: "Upload failed"),
                retryAction = {
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.5f)
                    val s = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = false)
                    syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = "voice", bodyText = msgBody, vaultItemId = s.id, createdAtEpochMs = now))
                    db.messageDao().markSynced(pendingMsgId)
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
                },
            )
        }
    }

    suspend fun getPlayableVoiceBytes(vaultItemId: String): ByteArray? = withContext(Dispatchers.IO) {
        val item = db.vaultDao().getById(vaultItemId) ?: return@withContext null
        val ready = runCatching { ensureVaultItemDownloaded(item) }.getOrDefault(item)
        val encFile = File(ready.localEncryptedPath)
        if (!encFile.exists() || encFile.length() == 0L) return@withContext null
        runCatching { decryptVaultImageToRam(ready) }.getOrNull()
    }

    suspend fun bumpMessage(original: MessageEntity) {
        if (original.viewOnce) {
            showTopToast("View-once media cannot be bumped")
            return
        }
        val profile = prefs.profileFlow.first()
        val senderLabel = if (original.isFromMe) profile.myName else profile.partnerName
        val bumpType = if (original.msgType == "text" || original.msgType == "bump") "bump" else original.msgType
        val snippet = when (original.msgType) {
            "gif", "gif_vault" -> "GIF"
            "photo" -> "Photo"
            "video" -> "Video"
            else -> original.bodyText.take(120)
        }
        sendTextMessage(
            text = original.bodyText.ifBlank { snippet },
            msgType = bumpType,
            vaultItemId = original.vaultItemId,
            viewOnce = false,
            replyToId = original.id,
            replyToSender = senderLabel,
            replyToSnippet = snippet,
            isBumped = true,
        )
        showTopToast("Message bumped")
    }

    suspend fun togglePinMessage(msgId: String) {
        if (msgId.isBlank()) return
        val myUid = syncEngine.currentUid ?: "me"
        var pinnedNow = false
        var updatedList: List<String> = emptyList()
        prefs.updateProfile { p ->
            val current = p.pinnedMessageIdsCsv.split(',').filter { it.isNotBlank() }.toMutableList()
            if (msgId in current) {
                current.remove(msgId)
                pinnedNow = false
            } else {
                current.add(0, msgId)
                pinnedNow = true
            }
            updatedList = current.distinct().take(25)
            p.copy(pinnedMessageIdsCsv = updatedList.joinToString(","))
        }
        haptics.lightTap()
        showTopToast(if (pinnedNow) "Pinned to chat info" else "Message unpinned")
        syncScope.launch {
            syncEngine.pushGameState(
                "chat_pins",
                json.encodeToString(
                    SyncedPinnedMessagesDto.serializer(),
                    SyncedPinnedMessagesDto(
                        pinnedIds = updatedList,
                        updatedByUid = myUid,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                ),
            )
        }
    }

    suspend fun saveCustomReactionEmojis(emojis: List<String>) {
        val encoded = ChatLinkAndPresenceHelper.encodeCustomReactions(emojis)
        prefs.updateProfile { it.copy(customReactionEmojisCsv = encoded) }
        haptics.tick()
        showTopToast("Quick reactions saved")
    }

    suspend fun sendGifMessage(gifUrl: String, label: String) {
        sendTextMessage(text = "$gifUrl|$label", msgType = "gif")
    }

    /**
     * Encrypts and sends a GIF, sticker, or image inserted straight from the Android keyboard
     * (Gboard, Samsung Keyboard, SwiftKey) or clipboard without flattening animated GIF frames!
     * Returns true if sent as an animated GIF/WebP, false if sent as a compressed static photo.
     */
    suspend fun sendKeyboardMediaBytes(
        rawBytes: ByteArray,
        mimeType: String,
        viewOnce: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        if (rawBytes.isEmpty()) return@withContext false
        val lowerMime = mimeType.lowercase(java.util.Locale.US)
        val isAnimated = lowerMime == "image/gif" || lowerMime == "image/webp"
        val payloadBytes = if (isAnimated) {
            rawBytes
        } else {
            prepareExifOrientedPhotoBytes { rawBytes.inputStream() }
        }
        val finalMime = if (isAnimated) mimeType else "image/jpeg"
        val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val scope = VaultScope.SHARED
        val aad = "vault|$scope|$itemId".toByteArray(Charsets.UTF_8)
        val encryptedFile = payloadBytes.inputStream().use { input ->
            vaultStorage.encryptStreamToVault(
                source = input,
                scope = scope,
                itemId = itemId,
                fileKey = fileKey,
                aad = aad,
            )
        }
        val item = VaultItemEntity(
            id = itemId,
            ownerUid = syncEngine.currentUid ?: "me",
            scope = scope.name,
            albumName = if (viewOnce) VIEW_ONCE_ALBUM_SENTINEL else if (isAnimated) "Chat GIFs" else "Chat Media",
            mimeType = finalMime,
            localEncryptedPath = encryptedFile.absolutePath,
            wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
            caption = if (isAnimated) "Keyboard GIF" else "",
            sizeBytes = encryptedFile.length(),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.vaultDao().upsert(item)
        val pendingMsgId = UUID.randomUUID().toString()
        val msgType = if (isAnimated) "gif_vault" else "photo"
        val msgBody = if (isAnimated) "Animated GIF" else "Photo (${item.sizeBytes / 1024} KB)"
        val now = System.currentTimeMillis()
        val myUid = syncEngine.currentUid ?: "me"
        db.messageDao().upsert(
            MessageEntity(
                id = pendingMsgId,
                senderUid = myUid,
                isFromMe = true,
                msgType = msgType,
                bodyText = msgBody,
                vaultItemId = item.id,
                viewOnce = viewOnce,
                isSynced = false,
                createdAtEpochMs = now,
            ),
        )
        if (!isDeviceOnline()) {
            haptics.error()
            updateOutgoingChatState(
                messageId = pendingMsgId,
                status = ChatSendStatus.FAILED,
                errorReason = "No internet connection",
                retryAction = {
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.55f)
                    val s = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = viewOnce)
                    syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = msgType, bodyText = msgBody, vaultItemId = s.id, viewOnce = viewOnce, createdAtEpochMs = now))
                    db.messageDao().markSynced(pendingMsgId)
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
                },
            )
            return@withContext isAnimated
        }
        updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.45f)
        runCatching {
            val syncedItem = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = viewOnce)
            updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.85f)
            syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = msgType, bodyText = msgBody, vaultItemId = syncedItem.id, viewOnce = viewOnce, createdAtEpochMs = now))
            db.messageDao().markSynced(pendingMsgId)
            updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
            haptics.tick()
            sfx.playMessageSent()
            relayPushBestEffort(RelayEventType.CHAT_MESSAGE, if (isAnimated) "Sent a GIF" else "Sent a photo")
        }.onFailure { err ->
            haptics.error()
            updateOutgoingChatState(
                messageId = pendingMsgId,
                status = ChatSendStatus.FAILED,
                errorReason = if (!isDeviceOnline()) "No internet connection" else (err.message ?: "Upload failed"),
                retryAction = {
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENDING, 0.55f)
                    val s = syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = viewOnce)
                    syncEngine.pushEncryptedMessage(SyncedMessageDto(id = pendingMsgId, senderUid = myUid, msgType = msgType, bodyText = msgBody, vaultItemId = s.id, viewOnce = viewOnce, createdAtEpochMs = now))
                    db.messageDao().markSynced(pendingMsgId)
                    updateOutgoingChatState(pendingMsgId, ChatSendStatus.SENT)
                },
            )
        }
        isAnimated
    }

    /**
     * Computes actual on-device encrypted vault disk footprint in bytes strictly for visible vault items
     * (excluding `.nomedia` markers and hidden view-once blobs).
     */
    suspend fun computeLocalVaultDiskBytes(activeItemPaths: Set<String>): Long = withContext(Dispatchers.IO) {
        runCatching {
            activeItemPaths.sumOf { path ->
                val f = File(path)
                if (f.exists() && f.isFile) f.length() else 0L
            }
        }.getOrDefault(0L)
    }

    suspend fun reactToMessage(id: String, reaction: String?) {
        db.messageDao().setReaction(id, reaction)
        haptics.lightTap()
        if (reaction != null) sfx.playReactionPop()
        syncScope.launch {
            syncEngine.pushMessageReaction(id, reaction)
            // Seed from Room + cached reactions before writing so cold-start or concurrent reactions
            // never clobber prior reactions on other messages!
            val updated = LinkedHashMap<String, String>()
            db.messageDao().observeAll().first()
                .filter { !it.reaction.isNullOrBlank() }
                .takeLast(60)
                .forEach { m -> updated[m.id] = m.reaction.orEmpty() }
            updated.putAll(cachedChatReactions)
            updated.remove(id)
            updated[id] = reaction.orEmpty()
            while (updated.size > 80) {
                val oldestKey = updated.keys.firstOrNull() ?: break
                updated.remove(oldestKey)
            }
            cachedChatReactions = updated
            syncEngine.pushGameState(
                "chat_reactions",
                json.encodeToString(
                    SyncedChatReactionsDto.serializer(),
                    SyncedChatReactionsDto(
                        reactions = updated,
                        updatedByUid = syncEngine.currentUid ?: "me",
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                ),
            )
        }
    }

    suspend fun markViewOnceOpened(id: String, vaultItemId: String? = null) {
        db.messageDao().markViewed(id, System.currentTimeMillis())
        if (!vaultItemId.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                prefs.updateProfile { p ->
                    val ids = p.shreddedViewOnceIdsCsv.split(',').filter { it.isNotBlank() }.toMutableList()
                    if (vaultItemId !in ids) ids.add(vaultItemId)
                    p.copy(shreddedViewOnceIdsCsv = ids.takeLast(200).joinToString(","))
                }
                db.vaultDao().getById(vaultItemId)?.let { item ->
                    runCatching { File(item.localEncryptedPath).delete() }
                    db.vaultDao().deleteById(item.id)
                }
                syncEngine.deleteEncryptedMediaBlob(vaultItemId)
            }
        }
    }

    // --- Encrypted Private & Shared Vault (Zero Device Gallery Leaks + Cross-Phone E2EE + 5 TB Drive) ---

    /**
     * Stream-based EXIF-aware bounded JPEG preparation:
     *  - Never loads an unbounded raw image into heap (prevents OOM on 48MP photos).
     *  - Reads EXIF orientation and rotates upright before re-encoding (prevents sideways portraits).
     */
    private fun prepareExifOrientedPhotoBytes(
        maxDim: Int = 1600,
        quality: Int = 85,
        openStream: () -> InputStream?,
    ): ByteArray {
        val orientation = runCatching {
            openStream()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val openedBounds = openStream()?.use {
            BitmapFactory.decodeStream(it, null, bounds)
            true
        } ?: false
        check(openedBounds && bounds.outWidth > 0 && bounds.outHeight > 0) { "Could not read image bounds" }

        var sample = 1
        val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
        while (srcMax > 0 && srcMax / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val decoded = openStream()?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not decode image stream")

        return try {
            val matrix = Matrix()
            val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
            if (scale < 1f) matrix.postScale(scale, scale)
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            }
            val finalBmp = if (!matrix.isIdentity) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else decoded
            try {
                val baos = ByteArrayOutputStream()
                finalBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                baos.toByteArray()
            } finally {
                if (finalBmp !== decoded) finalBmp.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    suspend fun decodeScaledBitmapOffMain(bytes: ByteArray, maxDim: Int = 2048): Bitmap? = withContext(Dispatchers.Default) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
            while (srcMax > 0 && srcMax / (sample * 2) >= maxDim) {
                sample *= 2
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    private suspend fun syncVaultItemToPartnerAndDrive(
        item: VaultItemEntity,
        encryptedFile: File,
        explicitDriveToken: String? = null,
        viewOnce: Boolean = false,
    ): VaultItemEntity = withContext(Dispatchers.IO) {
        val scopeEnum = runCatching { VaultScope.valueOf(item.scope) }.getOrDefault(VaultScope.SHARED)
        val profile = prefs.profileFlow.first()

        // 1. Optional 5 TB Shared Google Family Drive encrypted blob upload (skipped for ephemeral View-Once!)
        var driveFileId = item.driveFileId
        val driveToken = if (viewOnce) null else {
            explicitDriveToken ?: if (profile.driveConnected) GoogleDriveAuthHelper.tryGetSilentAccessToken(context) else null
        }
        if (!driveToken.isNullOrBlank() && encryptedFile.exists()) {
            runCatching {
                var folderId = profile.driveSharedFolderId
                if (scopeEnum != VaultScope.PRIVATE_MINE && folderId.isBlank()) {
                    folderId = blobStore.findOrCreateSharedVaultFolder(driveToken)
                    prefs.updateProfile { it.copy(driveSharedFolderId = folderId, driveConnected = true) }
                    if (profile.partnerGoogleEmail.isNotBlank()) {
                        runCatching { blobStore.shareFolderWithPartner(folderId, profile.partnerGoogleEmail, driveToken) }
                    }
                    syncEngine.pushGameState("drive_folder", folderId)
                }
                val uploadedId = blobStore.uploadEncryptedBlob(
                    encryptedFile = encryptedFile,
                    scope = scopeEnum,
                    oauthAccessToken = driveToken,
                    sharedFolderId = folderId.takeIf { it.isNotBlank() },
                )
                driveFileId = uploadedId
            }
        }

        val updatedItem = if (driveFileId != item.driveFileId) {
            item.copy(driveFileId = driveFileId).also { db.vaultDao().upsert(it) }
        } else item

        // 2. For SHARED / FOR_PARTNER items, push E2EE metadata to Firestore + opaque .lcvault chunks (<= 2.2 MB) to RTDB
        if (scopeEnum == VaultScope.SHARED || scopeEnum == VaultScope.FOR_PARTNER) {
            val inlineCipherBytes = if (encryptedFile.exists() && encryptedFile.length() in 1L..2_200_000L) {
                runCatching { encryptedFile.readBytes() }.getOrNull()
            } else null
            syncEngine.pushSharedVaultItem(
                dto = SyncedVaultItemDto(
                    id = updatedItem.id,
                    ownerUid = updatedItem.ownerUid,
                    scope = updatedItem.scope,
                    albumName = updatedItem.albumName,
                    mimeType = updatedItem.mimeType,
                    wrappedFileKeyB64 = updatedItem.wrappedFileKeyB64,
                    driveFileId = updatedItem.driveFileId,
                    caption = updatedItem.caption,
                    sizeBytes = updatedItem.sizeBytes,
                    viewOnce = viewOnce,
                    createdAtEpochMs = updatedItem.createdAtEpochMs,
                ),
                encryptedBlobBytes = inlineCipherBytes,
            )
        }
        updatedItem
    }

    suspend fun getVaultItemById(id: String): VaultItemEntity? = withContext(Dispatchers.IO) {
        db.vaultDao().getById(id)
    }

    suspend fun ensureVaultItemDownloaded(
        item: VaultItemEntity,
        explicitDriveToken: String? = null,
    ): VaultItemEntity {
        val existingDeferred = inFlightDownloads[item.id]
        if (existingDeferred != null && existingDeferred.isActive) {
            return existingDeferred.await()
        }
        val deferred = syncScope.async(Dispatchers.IO) {
            val currentFile = File(item.localEncryptedPath)
            if (currentFile.exists() && currentFile.length() > 0L) return@async item

            val scopeEnum = runCatching { VaultScope.valueOf(item.scope) }.getOrDefault(VaultScope.SHARED)
            val target = vaultStorage.blobFileFor(scopeEnum, item.id)
            if (target.exists() && target.length() > 0L) {
                val fixed = item.copy(localEncryptedPath = target.absolutePath, sizeBytes = target.length())
                db.vaultDao().upsert(fixed)
                return@async fixed
            }

            // First try instant E2EE RTDB media_blobs relay (atomic unique tmp + fsync + move)
            val rtdbBytes = syncEngine.downloadEncryptedMediaBlob(item.id)
            if (rtdbBytes != null && rtdbBytes.isNotEmpty()) {
                val tmp = File.createTempFile("${target.name}.", ".dl", target.parentFile)
                try {
                    FileOutputStream(tmp).use { fos ->
                        fos.write(rtdbBytes)
                        fos.flush()
                        fos.fd.sync()
                    }
                    try {
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: Exception) {
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                } catch (t: Throwable) {
                    runCatching { tmp.delete() }
                    throw t
                }
                val updated = item.copy(localEncryptedPath = target.absolutePath, sizeBytes = target.length())
                db.vaultDao().upsert(updated)
                return@async updated
            }

            // Fallback to 5 TB Shared Google Family Drive (already atomic inside GoogleDriveVaultStore)
            val remoteDriveId = item.driveFileId
            if (!remoteDriveId.isNullOrBlank()) {
                val token = explicitDriveToken ?: GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
                if (!token.isNullOrBlank()) {
                    blobStore.downloadEncryptedBlob(remoteDriveId, target, token)
                    val updated = item.copy(localEncryptedPath = target.absolutePath, sizeBytes = target.length())
                    db.vaultDao().upsert(updated)
                    return@async updated
                }
            }
            item
        }
        val raced = inFlightDownloads.putIfAbsent(item.id, deferred)
        if (raced != null && raced.isActive) {
            deferred.cancel()
            return raced.await()
        }
        return try {
            deferred.await()
        } finally {
            inFlightDownloads.remove(item.id, deferred)
        }
    }

    suspend fun connectGoogleDriveVault(
        accessToken: String,
        partnerEmail: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val profile = prefs.profileFlow.first()
            val folderId = profile.driveSharedFolderId.ifBlank {
                blobStore.findOrCreateSharedVaultFolder(accessToken)
            }
            val cleanEmail = partnerEmail.trim().ifBlank { profile.partnerGoogleEmail }
            if (cleanEmail.isNotBlank()) {
                runCatching { blobStore.shareFolderWithPartner(folderId, cleanEmail, accessToken) }
            }
            prefs.updateProfile {
                it.copy(
                    driveConnected = true,
                    driveSharedFolderId = folderId,
                    partnerGoogleEmail = cleanEmail,
                )
            }
            syncEngine.pushGameState("drive_folder", folderId)
            maybeAutoRestoreFromCloudDrive(accessToken)
            folderId
        }
    }

    /**
     * If this is a fresh device (0 messages, 0 notes, 0 calendar events locally),
     * automatically restores 100% of the couple's encrypted Cloud Drive snapshot.
     */
    suspend fun maybeAutoRestoreFromCloudDrive(explicitDriveToken: String? = null) = withContext(Dispatchers.IO) {
        runCatching {
            val msgs = db.messageDao().observeAll().first()
            val notes = db.notesTasksDao().observeNotes().first()
            val events = db.calendarDao().observeAll().first()
            if (msgs.isEmpty() && notes.isEmpty() && events.isEmpty()) {
                restoreFromCloudBackup(explicitDriveToken).onSuccess { res ->
                    if (res.messagesRestored + res.notesRestored + res.calendarRestored + res.vaultItemsRestored > 0) {
                        showTopToast("Restored your full Love Connect history from Cloud Drive!")
                    }
                }
            }
        }
    }

    /**
     * Full encrypted snapshot of all 11 Room tables + profile/theme/pet/streak/rituals uploaded to
     * Cloud Drive (`loveconnect-backup-v1.lcbackup`), followed by safe Firebase RTDB/Firestore pruning
     * ONLY after the Cloud Drive upload succeeds.
     */
    suspend fun createAndUploadCloudBackup(
        explicitDriveToken: String? = null,
        runPruneAfter: Boolean = true,
    ): Result<CloudBackupResult> = withContext(Dispatchers.IO) {
        runCatching {
            val profile = prefs.profileFlow.first()
            val token = explicitDriveToken ?: GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
            require(!token.isNullOrBlank()) { "Cloud Drive sign-in needed to back up." }

            val material = keyStore.loadPairedMaterial()
                ?: error("Pair with your partner before creating an encrypted backup.")

            // 1. Backfill any pending Vault media first so all items have a driveFileId
            val mediaRes = syncAllPendingVaultItemsToDrive(explicitDriveToken = token).getOrDefault(0 to 0)
            val refreshedProfile = prefs.profileFlow.first()
            val folderId = refreshedProfile.driveSharedFolderId.ifBlank {
                blobStore.findOrCreateSharedVaultFolder(token).also { fid ->
                    prefs.updateProfile { it.copy(driveSharedFolderId = fid, driveConnected = true) }
                    if (refreshedProfile.partnerGoogleEmail.isNotBlank()) {
                        runCatching { blobStore.shareFolderWithPartner(fid, refreshedProfile.partnerGoogleEmail, token) }
                    }
                    syncEngine.pushGameState("drive_folder", fid)
                }
            }

            // 2. Snapshot all 11 Room tables + preferences
            val now = System.currentTimeMillis()
            val themeSpec = prefs.themeSpecFlow.first()
            val snapshot = CloudBackupSnapshot(
                version = 1,
                createdAtEpochMs = now,
                profile = ProfileBackupDto(
                    myName = refreshedProfile.myName,
                    partnerName = refreshedProfile.partnerName,
                    relationshipStartIso = refreshedProfile.relationshipStartIso,
                    monthEndPolicy = refreshedProfile.monthEndPolicy.name,
                    myBirthdayIso = refreshedProfile.myBirthdayIso,
                    partnerBirthdayIso = refreshedProfile.partnerBirthdayIso,
                    customReactionEmojisCsv = refreshedProfile.customReactionEmojisCsv,
                    pinnedMessageIdsCsv = refreshedProfile.pinnedMessageIdsCsv,
                    bloomPoints = refreshedProfile.bloomPoints,
                    chatStreakJson = refreshedProfile.chatStreakJson,
                    couplePetJson = refreshedProfile.couplePetJson,
                    dailyQuestionStreak = refreshedProfile.dailyQuestionStreak,
                    dailyQuestionStateJson = refreshedProfile.dailyQuestionStateJson,
                    dailyQuestionHistoryJson = refreshedProfile.dailyQuestionHistoryJson,
                    loveCouponsJson = refreshedProfile.loveCouponsJson,
                    dateWheelConfigJson = refreshedProfile.dateWheelConfigJson,
                    savedGeofencesJson = refreshedProfile.savedGeofencesJson,
                    suppressOvulationOnPills = refreshedProfile.suppressOvulationOnPills,
                ),
                themeJson = json.encodeToString(CustomThemeSpec.serializer(), themeSpec),
                messages = db.messageDao().observeAll().first().map { MessageBackupDto.from(it) },
                vaultItems = db.vaultDao().observeAll().first().map { VaultItemBackupDto.from(it) },
                calendarEvents = db.calendarDao().observeAll().first().map { CalendarEventBackupDto.from(it) },
                healthLogs = db.healthDao().observeAllLogs().first().map { HealthLogBackupDto.from(it) },
                pillSchedule = db.healthDao().getPillScheduleOnce()?.let { PillScheduleBackupDto.from(it) },
                pillIntakes = db.healthDao().getAllPillIntakesOnce().map { PillIntakeBackupDto.from(it) },
                notes = db.notesTasksDao().observeNotes().first().map { NoteBackupDto.from(it) },
                tasks = db.notesTasksDao().observeTasks().first().map { TaskBackupDto.from(it) },
                places = db.placesDao().observeAll().first().map { PlaceMemoryBackupDto.from(it) },
                savedQuotes = db.quotesAndPokesDao().observeQuotes().first().map { SavedQuoteBackupDto.from(it) },
                pokeHistory = db.quotesAndPokesDao().observePokes().first().map { PokeHistoryBackupDto.from(it) },
            )

            // 3. AEAD-encrypt with couple key and upload/update rolling backup file in Cloud Drive
            val plainJson = json.encodeToString(CloudBackupSnapshot.serializer(), snapshot)
            val cipherEnvelope = CoupleCryptoEngine.encryptString(
                plaintext = plainJson,
                keyBytes = material.keyFor(CryptoDomain.VAULT_SHARED),
                aadContext = "${material.coupleId}|FULL_BACKUP|v1",
            )
            val tempBackup = File(context.cacheDir, "lc_backup_upload_${UUID.randomUUID()}.lcbackup")
            val backupFileId = try {
                tempBackup.writeText(cipherEnvelope, Charsets.UTF_8)
                blobStore.upsertEncryptedBackup(
                    backupFile = tempBackup,
                    oauthAccessToken = token,
                    sharedFolderId = folderId,
                )
            } finally {
                runCatching { tempBackup.delete() }
            }

            prefs.updateProfile { it.copy(lastCloudBackupEpochMs = now, driveConnected = true) }

            // 4. ONLY after verified Cloud Drive backup succeeds: prune old delivered media blobs (>3d) & old Firestore messages (>30d)
            var prunedBlobs = 0
            var prunedMsgs = 0
            if (runPruneAfter) {
                val backedUpIds = snapshot.vaultItems
                    .filter { !it.driveFileId.isNullOrBlank() }
                    .map { it.id }
                    .toSet()
                prunedBlobs = syncEngine.pruneSyncedMediaBlobs(
                    backedUpVaultIds = backedUpIds,
                    olderThanEpochMs = now - 3L * 86_400_000L,
                )
                prunedMsgs = syncEngine.pruneOldSyncedMessages(
                    olderThanEpochMs = now - 30L * 86_400_000L,
                )
            }

            CloudBackupResult(
                backupFileId = backupFileId,
                mediaUploadedNow = mediaRes.first,
                prunedMediaBlobs = prunedBlobs,
                prunedOldMessages = prunedMsgs,
                backedUpAtEpochMs = now,
            )
        }
    }

    /**
     * Downloads, decrypts, and restores 100% of chats, vault index, calendar, cycle/pills, notes,
     * tasks, places, quotes, pokes, profile, theme, Mochi pet, and streak from Cloud Drive.
     */
    suspend fun restoreFromCloudBackup(
        explicitDriveToken: String? = null,
    ): Result<CloudRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val profile = prefs.profileFlow.first()
            val token = explicitDriveToken ?: GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
            require(!token.isNullOrBlank()) { "Cloud Drive sign-in needed to restore backup." }

            val material = keyStore.loadPairedMaterial()
                ?: error("Pair with your partner first so your encryption key can decrypt the backup.")
            val folderId = profile.driveSharedFolderId.ifBlank {
                blobStore.findOrCreateSharedVaultFolder(token)
            }
            val backupFileId = blobStore.findBackupFileId(token, folderId)
                ?: error("No Cloud Drive backup found yet.")

            val tempFile = File(context.cacheDir, "lc_backup_restore_${UUID.randomUUID()}.lcbackup")
            val envelope = try {
                blobStore.downloadEncryptedBlob(backupFileId, tempFile, token)
                tempFile.readText(Charsets.UTF_8)
            } finally {
                runCatching { tempFile.delete() }
            }

            val plainJson = CoupleCryptoEngine.decryptString(
                encodedEnvelope = envelope,
                keyBytes = material.keyFor(CryptoDomain.VAULT_SHARED),
                aadContext = "${material.coupleId}|FULL_BACKUP|v1",
            )
            val snap = json.decodeFromString(CloudBackupSnapshot.serializer(), plainJson)

            // Restore all 11 Room tables
            snap.messages.forEach { db.messageDao().upsert(it.toEntity()) }
            snap.vaultItems.forEach { dto ->
                val existing = db.vaultDao().getById(dto.id)
                val entity = dto.toEntity()
                // Preserve existing local file path if already downloaded on this device
                db.vaultDao().upsert(
                    if (existing != null && File(existing.localEncryptedPath).exists()) {
                        entity.copy(localEncryptedPath = existing.localEncryptedPath)
                    } else entity,
                )
            }
            snap.calendarEvents.forEach { db.calendarDao().upsert(it.toEntity()) }
            snap.healthLogs.forEach { db.healthDao().upsertLog(it.toEntity()) }
            snap.pillSchedule?.let { db.healthDao().upsertPillSchedule(it.toEntity()) }
            snap.pillIntakes.forEach { db.healthDao().upsertPillIntake(it.toEntity()) }
            snap.notes.forEach { db.notesTasksDao().upsertNote(it.toEntity()) }
            snap.tasks.forEach { db.notesTasksDao().upsertTask(it.toEntity()) }
            snap.places.forEach { db.placesDao().upsert(it.toEntity()) }
            snap.savedQuotes.forEach { db.quotesAndPokesDao().upsertQuote(it.toEntity()) }
            snap.pokeHistory.forEach { db.quotesAndPokesDao().upsertPoke(it.toEntity()) }

            if (snap.themeJson.isNotBlank()) {
                runCatching {
                    val themeSpec = json.decodeFromString(CustomThemeSpec.serializer(), snap.themeJson)
                    prefs.saveTheme(themeSpec)
                }
            }
            prefs.updateProfile { cur ->
                cur.copy(
                    myName = cur.myName.takeIf { it != "You" } ?: snap.profile.myName,
                    partnerName = cur.partnerName.takeIf { it != "Partner" } ?: snap.profile.partnerName,
                    relationshipStartIso = snap.profile.relationshipStartIso,
                    monthEndPolicy = runCatching { MonthEndPolicy.valueOf(snap.profile.monthEndPolicy) }.getOrDefault(cur.monthEndPolicy),
                    myBirthdayIso = snap.profile.myBirthdayIso.ifBlank { cur.myBirthdayIso },
                    partnerBirthdayIso = snap.profile.partnerBirthdayIso.ifBlank { cur.partnerBirthdayIso },
                    customReactionEmojisCsv = snap.profile.customReactionEmojisCsv.ifBlank { cur.customReactionEmojisCsv },
                    pinnedMessageIdsCsv = snap.profile.pinnedMessageIdsCsv.ifBlank { cur.pinnedMessageIdsCsv },
                    bloomPoints = maxOf(cur.bloomPoints, snap.profile.bloomPoints),
                    chatStreakJson = snap.profile.chatStreakJson.ifBlank { cur.chatStreakJson },
                    couplePetJson = snap.profile.couplePetJson.ifBlank { cur.couplePetJson },
                    dailyQuestionStreak = maxOf(cur.dailyQuestionStreak, snap.profile.dailyQuestionStreak),
                    dailyQuestionStateJson = snap.profile.dailyQuestionStateJson.ifBlank { cur.dailyQuestionStateJson },
                    dailyQuestionHistoryJson = snap.profile.dailyQuestionHistoryJson.ifBlank { cur.dailyQuestionHistoryJson },
                    loveCouponsJson = snap.profile.loveCouponsJson.ifBlank { cur.loveCouponsJson },
                    dateWheelConfigJson = snap.profile.dateWheelConfigJson.ifBlank { cur.dateWheelConfigJson },
                    savedGeofencesJson = snap.profile.savedGeofencesJson.ifBlank { cur.savedGeofencesJson },
                    suppressOvulationOnPills = snap.profile.suppressOvulationOnPills,
                    lastCloudBackupEpochMs = snap.createdAtEpochMs,
                    driveSharedFolderId = folderId,
                    driveConnected = true,
                )
            }

            CloudRestoreResult(
                messagesRestored = snap.messages.size,
                vaultItemsRestored = snap.vaultItems.size,
                calendarRestored = snap.calendarEvents.size,
                notesRestored = snap.notes.size,
                healthLogsRestored = snap.healthLogs.size,
                placesRestored = snap.places.size,
            )
        }
    }

    /** Returns Pair(vaultBytesInFilesDir, tempCacheBytesInCacheDir). */
    fun calculateLocalStorageUsage(): Pair<Long, Long> {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return dirSize(context.filesDir) to dirSize(context.cacheDir)
    }

    /** Safely clears temporary files in cacheDir (excluding active update APKs) without touching Vault or DB. */
    fun clearTempCache(): Long {
        var freed = 0L
        context.cacheDir?.listFiles()?.forEach { child ->
            if (child.name == "updates") return@forEach
            val bytes = child.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (runCatching { child.deleteRecursively() }.getOrDefault(false)) {
                freed += bytes
            }
        }
        return freed
    }

    /**
     * Single-flight (Mutex-guarded) Drive backfill: uploads EVERY non-View-Once vault item missing a
     * `driveFileId` to the couple's 5 TB Shared Family Drive folder, persists it in Room, and broadcasts
     * the updated vaultId -> driveFileId map E2EE over RTDB game state so both phones hit 100% backup!
     * Returns Pair(uploadedNow, remainingUnbacked).
     */
    suspend fun syncAllPendingVaultItemsToDrive(
        explicitDriveToken: String? = null,
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        driveBackfillMutex.withLock {
            runCatching {
                val profile = prefs.profileFlow.first()
                val myUid = syncEngine.currentUid ?: "me"
                val token = explicitDriveToken ?: GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
                require(!token.isNullOrBlank()) { "Google Drive sign-in needed to back up remaining items." }

                val folderId = profile.driveSharedFolderId.ifBlank {
                    blobStore.findOrCreateSharedVaultFolder(token).also { fid ->
                        prefs.updateProfile { it.copy(driveSharedFolderId = fid, driveConnected = true) }
                        if (profile.partnerGoogleEmail.isNotBlank()) {
                            runCatching { blobStore.shareFolderWithPartner(fid, profile.partnerGoogleEmail, token) }
                        }
                        syncEngine.pushGameState("drive_folder", fid)
                    }
                }

                val allItemsBefore = db.vaultDao().observeAll().first()
                val allPending = allItemsBefore.filter {
                    it.albumName != VIEW_ONCE_ALBUM_SENTINEL && it.driveFileId.isNullOrBlank()
                }
                var uploadedCount = 0
                val syncedDriveIds = allItemsBefore
                    .filter { it.albumName != VIEW_ONCE_ALBUM_SENTINEL && !it.driveFileId.isNullOrBlank() }
                    .associate { it.id to it.driveFileId!! }
                    .toMutableMap()

                allPending.forEach { item ->
                    runCatching {
                        val ensured = ensureVaultItemDownloaded(item, explicitDriveToken = token)
                        val localFile = File(ensured.localEncryptedPath)
                        if (localFile.exists() && localFile.length() > 0L) {
                            val scopeEnum = runCatching { VaultScope.valueOf(ensured.scope) }.getOrDefault(VaultScope.SHARED)
                            val uploadedId = blobStore.uploadEncryptedBlob(
                                encryptedFile = localFile,
                                scope = scopeEnum,
                                oauthAccessToken = token,
                                sharedFolderId = if (scopeEnum == VaultScope.PRIVATE_MINE) null else folderId,
                            )
                            val updated = ensured.copy(driveFileId = uploadedId)
                            db.vaultDao().upsert(updated)
                            syncedDriveIds[updated.id] = uploadedId
                            // Only owner may write directly to Firestore vault doc; partner items sync via E2EE vault_drive_ids map below
                            if ((scopeEnum == VaultScope.SHARED || scopeEnum == VaultScope.FOR_PARTNER) && updated.ownerUid == myUid) {
                                syncEngine.pushSharedVaultItem(
                                    dto = SyncedVaultItemDto(
                                        id = updated.id,
                                        ownerUid = updated.ownerUid,
                                        scope = updated.scope,
                                        albumName = updated.albumName,
                                        mimeType = updated.mimeType,
                                        wrappedFileKeyB64 = updated.wrappedFileKeyB64,
                                        driveFileId = updated.driveFileId,
                                        caption = updated.caption,
                                        sizeBytes = updated.sizeBytes,
                                        viewOnce = false,
                                        createdAtEpochMs = updated.createdAtEpochMs,
                                    ),
                                    encryptedBlobBytes = null,
                                )
                            }
                            uploadedCount++
                        }
                    }
                }
                if (uploadedCount > 0 && syncedDriveIds.isNotEmpty()) {
                    syncEngine.pushGameState(
                        "vault_drive_ids",
                        json.encodeToString(vaultDriveIdsMapSerializer, syncedDriveIds),
                    )
                }
                val remaining = db.vaultDao().observeAll().first().count {
                    it.albumName != VIEW_ONCE_ALBUM_SENTINEL && it.driveFileId.isNullOrBlank()
                }
                uploadedCount to remaining
            }
        }
    }

    suspend fun importMediaToEncryptedVault(
        sourceUri: Uri,
        scope: VaultScope,
        albumName: String = "Moments",
        caption: String = "",
        viewOnce: Boolean = false,
        explicitMimeType: String? = null,
    ): VaultItemEntity = withContext(Dispatchers.IO) {
        val mime = explicitMimeType ?: context.contentResolver.getType(sourceUri) ?: "image/jpeg"
        val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val aad = "vault|$scope|$itemId".toByteArray(Charsets.UTF_8)

        val encryptedFile = if (mime.startsWith("image/") && mime != "image/gif" && mime != "image/webp") {
            val readyBytes = prepareExifOrientedPhotoBytes { context.contentResolver.openInputStream(sourceUri) }
            readyBytes.inputStream().use { input ->
                vaultStorage.encryptStreamToVault(
                    source = input,
                    scope = scope,
                    itemId = itemId,
                    fileKey = fileKey,
                    aad = aad,
                )
            }
        } else {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                vaultStorage.encryptStreamToVault(
                    source = input,
                    scope = scope,
                    itemId = itemId,
                    fileKey = fileKey,
                    aad = aad,
                )
            } ?: error("Could not read selected media stream")
        }

        val item = VaultItemEntity(
            id = itemId,
            ownerUid = syncEngine.currentUid ?: "me",
            scope = scope.name,
            albumName = if (viewOnce) VIEW_ONCE_ALBUM_SENTINEL else albumName.ifBlank { "Moments" },
            mimeType = mime,
            localEncryptedPath = encryptedFile.absolutePath,
            wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
            caption = caption.trim(),
            sizeBytes = encryptedFile.length(),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.vaultDao().upsert(item)
        syncVaultItemToPartnerAndDrive(item, encryptedFile, viewOnce = viewOnce)
    }

    suspend fun decryptVaultImageToRam(item: VaultItemEntity): ByteArray = withContext(Dispatchers.IO) {
        val ready = ensureVaultItemDownloaded(item)
        val key = Base64.decode(ready.wrappedFileKeyB64, Base64.NO_WRAP)
        val aad = "vault|${ready.scope}|${ready.id}".toByteArray(Charsets.UTF_8)
        vaultStorage.decryptToMemoryBytes(File(ready.localEncryptedPath), key, aad)
    }

    /**
     * Extracts a video thumbnail directly from the encrypted Vault file via a seekable Tink
     * StreamingAead `MediaDataSource` (zero temp files in cacheDir, zero 25 MB RAM limit).
     */
    suspend fun extractVaultVideoThumbnail(item: VaultItemEntity, maxDim: Int = 640): Bitmap? = withContext(Dispatchers.IO) {
        val ready = runCatching { ensureVaultItemDownloaded(item) }.getOrDefault(item)
        val file = File(ready.localEncryptedPath)
        if (!file.exists() || file.length() == 0L || !vaultStorage.isContainedInVault(file)) {
            return@withContext null
        }
        val (fileKey, aad) = vaultDecryptionParams(ready)
        val mmr = MediaMetadataRetriever()
        var decChannel: java.nio.channels.SeekableByteChannel? = null
        try {
            val openedDec = vaultStorage.openSeekableDecryptingChannel(file, fileKey, aad)
            decChannel = openedDec
            val plaintextSize = openedDec.size()
            val dataSource = object : MediaDataSource() {
                @Synchronized
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (size == 0) return 0
                    if (position < 0L || position >= plaintextSize) return -1
                    openedDec.position(position)
                    val toRead = minOf(size.toLong(), plaintextSize - position).toInt()
                    val bb = ByteBuffer.wrap(buffer, offset, toRead)
                    var spins = 0
                    var readCount: Int
                    while (true) {
                        readCount = openedDec.read(bb)
                        if (readCount != 0) break
                        spins++
                        if (spins > 64) return -1
                    }
                    return if (readCount < 0) -1 else readCount
                }

                override fun getSize(): Long = plaintextSize

                override fun close() {
                    runCatching { openedDec.close() }
                }
            }
            mmr.setDataSource(dataSource)
            val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mmr.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxDim, maxDim)
            } else {
                mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            primary ?: mmr.getFrameAtTime(-1L)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { mmr.release() }
            runCatching { decChannel?.close() }
        }
    }

    fun vaultDecryptionParams(item: VaultItemEntity): Pair<ByteArray, ByteArray> {
        val key = Base64.decode(item.wrappedFileKeyB64, Base64.NO_WRAP)
        val aad = "vault|${item.scope}|${item.id}".toByteArray(Charsets.UTF_8)
        return key to aad
    }

    suspend fun exportVaultItemToGallery(item: VaultItemEntity): Uri? = withContext(Dispatchers.IO) {
        val (key, aad) = vaultDecryptionParams(item)
        val ext = if (item.mimeType.startsWith("video/")) "mp4" else "jpg"
        vaultStorage.exportToDeviceGallery(
            encryptedFile = File(item.localEncryptedPath),
            fileKey = key,
            aad = aad,
            displayName = "LoveConnect_${item.id}.$ext",
            mimeType = item.mimeType,
        )
    }

    suspend fun capturePhotoToEncryptedVault(
        tempPhotoFile: File,
        scope: VaultScope,
        caption: String = "",
        sendToChat: Boolean = false,
        viewOnce: Boolean = false,
    ): VaultItemEntity = withContext(Dispatchers.IO) {
        val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val aad = "vault|$scope|$itemId".toByteArray(Charsets.UTF_8)
        try {
            val readyBytes = prepareExifOrientedPhotoBytes { tempPhotoFile.inputStream() }
            val encryptedFile = readyBytes.inputStream().use { input ->
                vaultStorage.encryptStreamToVault(
                    source = input,
                    scope = scope,
                    itemId = itemId,
                    fileKey = fileKey,
                    aad = aad,
                )
            }
            val localItem = VaultItemEntity(
                id = itemId,
                ownerUid = syncEngine.currentUid ?: "me",
                scope = scope.name,
                albumName = if (viewOnce) VIEW_ONCE_ALBUM_SENTINEL else if (sendToChat) "Camera Moments" else "In-App Camera",
                mimeType = "image/jpeg",
                localEncryptedPath = encryptedFile.absolutePath,
                wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
                caption = caption.trim(),
                sizeBytes = encryptedFile.length(),
                createdAtEpochMs = System.currentTimeMillis(),
            )
            db.vaultDao().upsert(localItem)
            // Push E2EE vault item + encrypted .lcvault chunks BEFORE sending chat bubble so partner decrypts instantly!
            val syncedItem = syncVaultItemToPartnerAndDrive(localItem, encryptedFile, viewOnce = viewOnce)
            if (sendToChat) {
                sendTextMessage(
                    text = caption.trim().ifBlank { "Captured private photo (${syncedItem.sizeBytes / 1024} KB)" },
                    msgType = "photo",
                    vaultItemId = syncedItem.id,
                    viewOnce = viewOnce,
                )
            }
            // Immediately shred plaintext temporary camera capture once safely encrypted
            runCatching { tempPhotoFile.delete() }
            syncedItem
        } catch (t: Throwable) {
            throw t
        }
    }

    /**
     * Sends an edited/filtered photo (JPEG bytes) to Chat, Partner's Home Screen Picture Widget,
     * Vault, or both Chat + Widget simultaneously!
     */
    suspend fun sendEditedPhoto(
        renderedJpegBytes: ByteArray,
        scope: VaultScope,
        caption: String,
        overlayText: String = "",
        filterId: String = "normal",
        sendToChat: Boolean,
        sendToWidget: Boolean,
        viewOnce: Boolean = false,
    ): VaultItemEntity? = withContext(Dispatchers.IO) {
        val profile = prefs.profileFlow.first()
        var savedVault: VaultItemEntity? = null

        // ALWAYS save into Encrypted Shared Vault (even widget-only snaps!) so photos never disappear when replaced.
        val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
        val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val aad = "vault|$scope|$itemId".toByteArray(Charsets.UTF_8)
        val encryptedFile = renderedJpegBytes.inputStream().use { input ->
            vaultStorage.encryptStreamToVault(
                source = input,
                scope = scope,
                itemId = itemId,
                fileKey = fileKey,
                aad = aad,
            )
        }
        val albumLabel = when {
            viewOnce -> VIEW_ONCE_ALBUM_SENTINEL
            sendToWidget && sendToChat -> "Widget & Chat"
            sendToWidget -> "Widget Snaps"
            sendToChat -> "Camera Moments"
            else -> "In-App Camera"
        }
        val localItem = VaultItemEntity(
            id = itemId,
            ownerUid = syncEngine.currentUid ?: "me",
            scope = scope.name,
            albumName = albumLabel,
            mimeType = "image/jpeg",
            localEncryptedPath = encryptedFile.absolutePath,
            wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
            caption = caption.trim().ifBlank { overlayText.trim() },
            sizeBytes = encryptedFile.length(),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.vaultDao().upsert(localItem)
        val syncedItem = syncVaultItemToPartnerAndDrive(localItem, encryptedFile, viewOnce = viewOnce)
        if (sendToChat) {
            sendTextMessage(
                text = caption.trim().ifBlank { "Photo (${syncedItem.sizeBytes / 1024} KB)" },
                msgType = "photo",
                vaultItemId = syncedItem.id,
                viewOnce = viewOnce,
            )
        }
        savedVault = syncedItem

        if (sendToWidget) {
            val now = System.currentTimeMillis()
            val myUid = syncEngine.currentUid ?: "me"
            val blobId = "wg_${now}_${UUID.randomUUID().toString().take(6)}"
            // Directional widget rule: sending a widget snap updates ONLY partner's widget
            // (never overwrites sender's own widget!) while still archiving canonically to Shared Vault above.
            if (syncEngine.isFirebaseConfigured) {
                syncEngine.uploadEncryptedBinaryBlob(blobId, renderedJpegBytes, CryptoDomain.VAULT_SHARED)
                val dto = SyncedWidgetPhotoDto(
                    blobId = blobId,
                    senderUid = myUid,
                    senderName = profile.myName,
                    caption = caption.trim(),
                    overlayText = overlayText.trim(),
                    filterId = filterId,
                    createdAtEpochMs = now,
                    vaultItemId = syncedItem.id,
                )
                val mergedMap = lastRemoteWidgetMap.toMutableMap().apply {
                    put(myUid, dto)
                }
                lastRemoteWidgetMap = mergedMap
                syncEngine.pushGameState(
                    "widget_photo_v2",
                    json.encodeToString(SyncedDirectionalWidgetsDto.serializer(), SyncedDirectionalWidgetsDto(bySenderUid = mergedMap)),
                )
                // Also write legacy key for backward compatibility with partners not yet on v1.0.5
                syncEngine.pushGameState("widget_photo", json.encodeToString(SyncedWidgetPhotoDto.serializer(), dto))
            }
            growBloom(3)
        }
        showTopToast(
            when {
                sendToWidget && sendToChat -> "Sent to ${profile.partnerName}'s Chat, Widget & Vault!"
                sendToWidget -> "Sent to ${profile.partnerName}'s Widget & saved to Vault!"
                sendToChat -> "Photo sent to ${profile.partnerName}"
                else -> "Saved to private gallery"
            },
        )
        savedVault
    }

    suspend fun exportVaultFileToDownloads(
        item: VaultItemEntity,
        preferredFileName: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ensured = ensureVaultItemDownloaded(item)
            val encFile = File(ensured.localEncryptedPath)
            require(encFile.exists() && encFile.length() > 0L) { "File is still syncing from partner or Cloud Drive" }
            val (key, aad) = vaultDecryptionParams(ensured)
            val plainBytes = vaultStorage.decryptToMemoryBytes(encFile, key, aad)
            val safeName = (preferredFileName?.takeIf { it.isNotBlank() } ?: ensured.caption.ifBlank { "LoveConnect_${ensured.id}" })
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim()
                .ifBlank { "LoveConnect_${ensured.id}" }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(android.provider.MediaStore.Downloads.MIME_TYPE, ensured.mimeType.ifBlank { "application/octet-stream" })
                    put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Love Connect")
                    put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create file in Downloads")
                context.contentResolver.openOutputStream(uri)?.use { it.write(plainBytes) }
                values.clear()
                values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "Love Connect").apply { mkdirs() }
                File(dir, safeName).writeBytes(plainBytes)
            }
            safeName
        }
    }

    suspend fun sendFileMessage(sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(sourceUri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            var displayName = "attachment"
            context.contentResolver.query(sourceUri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                }
            }
            val itemId = UUID.randomUUID().toString().replace("-", "").take(16)
            val fileKey = CoupleCryptoEngine.generateRandomKeyBytes(32)
            val aad = "vault|${VaultScope.SHARED}|$itemId".toByteArray(Charsets.UTF_8)
            val encryptedFile = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                vaultStorage.encryptStreamToVault(
                    source = input,
                    scope = VaultScope.SHARED,
                    itemId = itemId,
                    fileKey = fileKey,
                    aad = aad,
                )
            } ?: error("Could not read selected file")

            val localItem = VaultItemEntity(
                id = itemId,
                ownerUid = syncEngine.currentUid ?: "me",
                scope = VaultScope.SHARED.name,
                albumName = "Files",
                mimeType = mime,
                localEncryptedPath = encryptedFile.absolutePath,
                wrappedFileKeyB64 = Base64.encodeToString(fileKey, Base64.NO_WRAP),
                caption = displayName,
                sizeBytes = encryptedFile.length(),
                createdAtEpochMs = System.currentTimeMillis(),
            )
            db.vaultDao().upsert(localItem)
            val syncedItem = syncVaultItemToPartnerAndDrive(localItem, encryptedFile, viewOnce = false)
            sendTextMessage(
                text = displayName,
                msgType = "file",
                vaultItemId = syncedItem.id,
                viewOnce = false,
            )
        }
    }

    suspend fun deleteVaultItem(item: VaultItemEntity) = withContext(Dispatchers.IO) {
        deletedVaultIdSet.add(item.id)
        prefs.updateProfile { p ->
            val set = p.shreddedViewOnceIdsCsv.split(',').filter { it.isNotBlank() }.toMutableSet()
            set.add(item.id)
            p.copy(shreddedViewOnceIdsCsv = set.toList().takeLast(500).joinToString(","))
        }
        runCatching { File(item.localEncryptedPath).delete() }
        db.vaultDao().deleteById(item.id)
        syncEngine.deleteSharedVaultItem(item.id)
        val dId = item.driveFileId
        if (!dId.isNullOrBlank()) {
            val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
            if (!token.isNullOrBlank()) {
                runCatching { blobStore.deleteBlob(dId, token) }
            }
        }
    }

    // --- Health, Period, Ovulation, Pills & Daily Intimacy Counter ---

    suspend fun adjustDailyIntimacyCount(
        dateIso: String,
        delta: Int,
        protection: ProtectionMethod = ProtectionMethod.NONE,
        note: String = "",
    ) = withContext(Dispatchers.IO) {
        val existing = db.healthDao().getByDate(dateIso) ?: HealthDailyLogEntity(
            dateIso = dateIso,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        val currentSessions = runCatching {
            json.decodeFromString(ListSerializer(IntimacySession.serializer()), existing.intimacySessionsJson)
        }.getOrDefault(emptyList()).toMutableList()

        val newCount = (existing.intimacyCount + delta).coerceAtLeast(0)
        if (delta > 0) {
            repeat(delta) {
                currentSessions += IntimacySession(
                    id = UUID.randomUUID().toString(),
                    timestampEpochMs = System.currentTimeMillis(),
                    protection = protection,
                    note = note.trim(),
                )
            }
        } else if (delta < 0 && currentSessions.isNotEmpty()) {
            repeat((-delta).coerceAtMost(currentSessions.size)) {
                currentSessions.removeAt(currentSessions.lastIndex)
            }
        }

        val updated = existing.copy(
            intimacyCount = newCount,
            intimacySessionsJson = json.encodeToString(ListSerializer(IntimacySession.serializer()), currentSessions),
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        db.healthDao().upsertLog(updated)
        haptics.tick()
        pushHealthLogIfShared(updated)
    }

    suspend fun updatePeriodLog(
        dateIso: String,
        isPeriodDay: Boolean,
        flowLevel: FlowLevel,
        symptoms: Set<String>,
        notes: String = "",
    ) = withContext(Dispatchers.IO) {
        val existing = db.healthDao().getByDate(dateIso) ?: HealthDailyLogEntity(
            dateIso = dateIso,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        val updated = existing.copy(
            isPeriodDay = isPeriodDay,
            flowLevel = if (isPeriodDay) flowLevel.name else FlowLevel.NONE.name,
            symptomsCsv = symptoms.joinToString(","),
            notes = notes.trim(),
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        db.healthDao().upsertLog(updated)
        haptics.tick()
        pushHealthLogIfShared(updated)
    }

    private suspend fun pushHealthLogIfShared(entity: HealthDailyLogEntity) {
        val level = prefs.profileFlow.first().healthSharingLevel
        if (level == HealthSharingLevel.PRIVATE) return
        val uid = syncEngine.currentUid ?: return
        val dto = if (level == HealthSharingLevel.HINTS_ONLY) {
            // Strip sensitive clinical/intimacy details when partner visibility is Care Hints Only
            SyncedHealthLogDto(
                dateIso = entity.dateIso,
                isPeriodDay = entity.isPeriodDay,
                flowLevel = FlowLevel.NONE.name,
                symptomsCsv = "",
                intimacyCount = 0,
                intimacySessionsJson = "[]",
                notes = "",
                updatedAtEpochMs = entity.updatedAtEpochMs,
            )
        } else {
            SyncedHealthLogDto(
                dateIso = entity.dateIso,
                isPeriodDay = entity.isPeriodDay,
                flowLevel = entity.flowLevel,
                symptomsCsv = entity.symptomsCsv,
                intimacyCount = entity.intimacyCount,
                intimacySessionsJson = entity.intimacySessionsJson,
                notes = entity.notes,
                updatedAtEpochMs = entity.updatedAtEpochMs,
            )
        }
        syncEngine.pushEncryptedRecord(
            collection = "health_daily_logs",
            docId = "${uid}_${entity.dateIso}",
            domain = CryptoDomain.HEALTH,
            plaintextJson = json.encodeToString(SyncedHealthLogDto.serializer(), dto),
            sharingLevel = level.name,
        )
        if (level == HealthSharingLevel.FULL) {
            pushCycleCareSnapshot()
        }
    }

    private suspend fun pushCycleCareSnapshot() {
        val level = prefs.profileFlow.first().healthSharingLevel
        if (level != HealthSharingLevel.FULL) return
        val uid = syncEngine.currentUid ?: "me"
        val sharedLogs = db.healthDao().observeAllLogs().first()
            .filter { it.sharingLevel != HealthSharingLevel.PRIVATE.name }
        val periodDates = sharedLogs.filter { it.isPeriodDay }
            .map { it.dateIso }
            .sortedDescending()
            .take(90)
            .toSet()
        val nowMs = System.currentTimeMillis()
        // Enforce strict plaintext size budget (< 5,200 UTF-8 bytes) so base64-encrypted cipherPayload
        // NEVER exceeds RTDB database.rules.json's 8,192-char limit even after months of logging!
        var limit = minOf(sharedLogs.size, 32)
        var encodedPayload = ""
        while (limit >= 0) {
            val recent = sharedLogs.take(limit).map { e ->
                SyncedHealthLogDto(
                    dateIso = e.dateIso,
                    isPeriodDay = e.isPeriodDay,
                    flowLevel = e.flowLevel,
                    symptomsCsv = e.symptomsCsv.take(80),
                    intimacyCount = e.intimacyCount,
                    intimacySessionsJson = e.intimacySessionsJson.take(260),
                    notes = e.notes.take(120),
                    updatedAtEpochMs = e.updatedAtEpochMs,
                )
            }
            val snap = SyncedCycleCareSnapshotDto(
                periodDatesIso = periodDates,
                dailyLogs = recent,
                updatedByUid = uid,
                updatedAtEpochMs = nowMs,
            )
            encodedPayload = json.encodeToString(SyncedCycleCareSnapshotDto.serializer(), snap)
            if (encodedPayload.toByteArray(Charsets.UTF_8).size <= 5_200 || limit == 0) break
            limit = (limit - 4).coerceAtLeast(0)
        }
        syncEngine.pushGameState("cycle_care_sync", encodedPayload)
    }

    suspend fun togglePillTaken(dateIso: String, scheduleId: String, currentlyTaken: Boolean) = withContext(Dispatchers.IO) {
        db.healthDao().upsertPillIntake(
            PillIntakeEntity(
                dateIso = dateIso,
                scheduleId = scheduleId,
                taken = !currentlyTaken,
                takenAtEpochMs = if (!currentlyTaken) System.currentTimeMillis() else null,
            ),
        )
        haptics.tick()
        if (!currentlyTaken) {
            if (dateIso == LocalDate.now().toString()) {
                com.loveconnect.app.feature.health.PillAlarmReceiver.cancelActiveAlarmNotification(context)
            }
            sfx.playCelebration()
            syncScope.launch { awardPetPassiveXp(5) }
            emitPetPulse(trigger = "pill_logged", animAction = "celebrate")
            showTopToast("Pill logged for $dateIso")
        }
        pushPillSyncState()
    }

    suspend fun togglePillIntake(dateIso: String, taken: Boolean) = withContext(Dispatchers.IO) {
        val schedule = db.healthDao().getPillScheduleOnce()
        db.healthDao().upsertPillIntake(
            PillIntakeEntity(
                dateIso = dateIso,
                scheduleId = schedule?.id ?: "pill_primary",
                taken = taken,
                takenAtEpochMs = if (taken) System.currentTimeMillis() else null,
            ),
        )
        if (taken) {
            if (dateIso == LocalDate.now().toString()) {
                com.loveconnect.app.feature.health.PillAlarmReceiver.cancelActiveAlarmNotification(context)
            }
            sfx.playCelebration()
            syncScope.launch { awardPetPassiveXp(5) }
        }
        pushPillSyncState()
    }

    suspend fun savePillSchedule(schedule: PillScheduleEntity) = withContext(Dispatchers.IO) {
        db.healthDao().upsertPillSchedule(schedule)
        com.loveconnect.app.feature.health.PillAlarmReceiver.scheduleDailyReminder(
            context = context,
            hour = schedule.reminderHour,
            minute = schedule.reminderMinute,
            pillName = schedule.name,
            urgentAlarm = schedule.urgentAlarmEnabled,
            snoozeMinutes = schedule.snoozeMinutes,
            discreet = schedule.discreetNotification,
        )
        pushPillSyncState()
        val use24 = runCatching { prefs.profileFlow.first().use24HourTime }.getOrDefault(false)
        val formattedTime = com.loveconnect.core.common.time.LoveTimeFormatter.formatHourMinute(schedule.reminderHour, schedule.reminderMinute, use24)
        showTopToast(
            if (schedule.urgentAlarmEnabled) "Priority pill alarm set for $formattedTime"
            else "Pill reminder set for $formattedTime",
        )
    }

    /**
     * Clears inaccurate starter period dates and seeds her exact real last period start date,
     * syncing immediately to both phones.
     */
    suspend fun resetAndSetPeriodStart(startDateIso: String, durationDays: Int = 5) = withContext(Dispatchers.IO) {
        val start = runCatching { LocalDate.parse(startDateIso) }.getOrNull() ?: return@withContext
        db.healthDao().clearAllPeriodDays()
        val now = System.currentTimeMillis()
        for (offset in 0 until durationDays.coerceIn(1, 10)) {
            val d = start.plusDays(offset.toLong()).toString()
            val existing = db.healthDao().getByDate(d) ?: HealthDailyLogEntity(dateIso = d, updatedAtEpochMs = now)
            val updated = existing.copy(
                isPeriodDay = true,
                flowLevel = if (offset <= 1) FlowLevel.MEDIUM.name else FlowLevel.LIGHT.name,
                updatedAtEpochMs = now,
            )
            db.healthDao().upsertLog(updated)
            pushHealthLogIfShared(updated)
        }
        haptics.tick()
        showTopToast("Cycle start updated to $startDateIso")
    }

    suspend fun resetPillPackIntakes(newStartDateIso: String) = withContext(Dispatchers.IO) {
        db.healthDao().clearAllPillIntakes()
        val cur = db.healthDao().getPillScheduleOnce() ?: PillScheduleEntity(
            id = "pill_primary",
            name = "Daily pill pack",
            packType = PillPackType.PACK_21_7.name,
            packStartDateIso = newStartDateIso,
            reminderHour = 21,
            reminderMinute = 0,
        )
        savePillSchedule(cur.copy(packStartDateIso = newStartDateIso))
    }

    private suspend fun pushPillSyncState() {
        val level = prefs.profileFlow.first().healthSharingLevel
        if (level == HealthSharingLevel.PRIVATE) return
        val schedule = db.healthDao().getPillScheduleOnce() ?: return
        val intakes = db.healthDao().getAllPillIntakesOnce()
            .sortedByDescending { it.dateIso }
            .take(40)
            .associate { it.dateIso to it.taken }
        val dto = SyncedPillPackDto(
            scheduleName = schedule.name,
            packType = schedule.packType,
            packStartDateIso = schedule.packStartDateIso,
            reminderHour = schedule.reminderHour,
            reminderMinute = schedule.reminderMinute,
            partnerBackupNudgeMinutes = schedule.partnerBackupNudgeMinutes,
            partnerBackupEnabled = schedule.partnerBackupEnabled,
            urgentAlarmEnabled = schedule.urgentAlarmEnabled,
            snoozeMinutes = schedule.snoozeMinutes,
            discreetNotification = schedule.discreetNotification,
            intakesByDateIso = intakes,
            updatedByUid = syncEngine.currentUid ?: "me",
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        syncEngine.pushGameState("pill_sync", json.encodeToString(SyncedPillPackDto.serializer(), dto))
    }

    suspend fun setSuppressOvulationOnPills(enabled: Boolean) {
        prefs.updateProfile { it.copy(suppressOvulationOnPills = enabled) }
        haptics.tick()
    }

    suspend fun updateHealthSharing(level: HealthSharingLevel) {
        prefs.updateProfile { it.copy(healthSharingLevel = level) }
        syncScope.launch {
            if (level != HealthSharingLevel.PRIVATE) {
                pushPillSyncState()
                if (level == HealthSharingLevel.FULL) pushCycleCareSnapshot()
            }
        }
    }

    // --- Calendar, Notes, Tasks, Places ---

    suspend fun addCalendarEvent(title: String, dateIso: String, timeLabel: String, category: String, notes: String) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val uid = syncEngine.currentUid ?: "me"
        db.calendarDao().upsert(
            CalendarEventEntity(
                id = id,
                title = title.trim(),
                dateIso = dateIso,
                timeLabel = timeLabel.trim(),
                category = category,
                notes = notes.trim(),
                createdByUid = uid,
                createdAtEpochMs = now,
            ),
        )
        syncEngine.pushEncryptedRecord(
            collection = "calendar_events",
            docId = id,
            domain = CryptoDomain.CALENDAR,
            plaintextJson = json.encodeToString(
                SyncedCalendarEventDto.serializer(),
                SyncedCalendarEventDto(
                    id = id,
                    title = title.trim(),
                    dateIso = dateIso,
                    timeLabel = timeLabel.trim(),
                    category = category,
                    notes = notes.trim(),
                    createdByUid = uid,
                    createdAtEpochMs = now,
                ),
            ),
        )
        syncScope.launch {
            if (prefs.profileFlow.first().googleCalendarConnected) {
                val token = com.loveconnect.app.util.GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
                if (!token.isNullOrBlank()) {
                    googleCalendarClient.upsertLoveConnectEvent(
                        accessToken = token,
                        loveConnectId = id,
                        title = title.trim(),
                        dateIso = dateIso,
                        timeLabel = timeLabel.trim(),
                        notes = notes.trim(),
                    )
                }
            }
        }
    }

    suspend fun saveNote(
        title: String,
        body: String,
        category: String,
        isPinnedFridge: Boolean,
        isPrivate: Boolean,
        unlockAtEpochMs: Long? = null,
    ) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        db.notesTasksDao().upsertNote(
            NoteEntity(
                id = id,
                title = title.trim(),
                body = body.trim(),
                isPinnedFridge = isPinnedFridge,
                isPrivate = isPrivate,
                category = category,
                unlockAtEpochMs = unlockAtEpochMs,
                updatedAtEpochMs = now,
            ),
        )
        if (!isPrivate) {
            syncEngine.pushEncryptedRecord(
                collection = "notes",
                docId = id,
                domain = CryptoDomain.NOTES_TASKS,
                plaintextJson = json.encodeToString(
                    SyncedNoteDto.serializer(),
                    SyncedNoteDto(
                        id = id,
                        title = title.trim(),
                        body = body.trim(),
                        isPinnedFridge = isPinnedFridge,
                        category = category,
                        unlockAtEpochMs = unlockAtEpochMs,
                        updatedAtEpochMs = now,
                    ),
                ),
            )
        }
    }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) {
        db.notesTasksDao().deleteNote(id)
        haptics.lightTap()
        val tombstone = json.encodeToString(
            SyncedNoteDto.serializer(),
            SyncedNoteDto(
                id = id,
                title = "",
                body = "",
                deleted = true,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        // Keep compact deleted=true tombstone in Firestore so offline partner always removes it on reconnect
        syncEngine.updateEncryptedRecord("notes", id, CryptoDomain.NOTES_TASKS, tombstone)
        showTopToast("Note deleted")
    }

    suspend fun deleteCalendarEvent(id: String) = deleteCalendarEventInternal(id, pushRemote = true, silent = false)

    private suspend fun deleteCalendarEventInternal(
        id: String,
        pushRemote: Boolean,
        silent: Boolean,
    ) = withContext(Dispatchers.IO) {
        db.calendarDao().deleteById(id)
        if (pushRemote) {
            syncScope.launch {
                if (prefs.profileFlow.first().googleCalendarConnected) {
                    val token = com.loveconnect.app.util.GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
                    if (!token.isNullOrBlank()) {
                        googleCalendarClient.deleteEventByLoveConnectId(token, id)
                    }
                }
            }
            val tombstone = json.encodeToString(
                SyncedCalendarEventDto.serializer(),
                SyncedCalendarEventDto(
                    id = id,
                    title = "",
                    dateIso = "",
                    deleted = true,
                    createdAtEpochMs = System.currentTimeMillis(),
                ),
            )
            syncEngine.updateEncryptedRecord("calendar_events", id, CryptoDomain.CALENDAR, tombstone)
        }
        if (!silent) showTopToast("Plan removed")
    }

    suspend fun addTask(title: String, assignedTo: String, dueDateIso: String?, recurrence: String) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val entity = TaskEntity(
            id = id,
            title = title.trim(),
            assignedTo = assignedTo,
            dueDateIso = dueDateIso,
            recurrence = recurrence,
            completed = false,
            createdAtEpochMs = now,
        )
        db.notesTasksDao().upsertTask(entity)
        pushTaskRecord(entity, isUpdate = false)
    }

    suspend fun toggleTaskCompleted(id: String, completed: Boolean) {
        db.notesTasksDao().setTaskCompleted(id, completed)
        haptics.tick()
        if (completed) {
            triggerCelebration("Task checked off", "Another thing tackled together")
        }
        db.notesTasksDao().observeTasks().first().firstOrNull { it.id == id }?.let { pushTaskRecord(it, isUpdate = true) }
    }

    suspend fun thankPartnerForTask(id: String) {
        db.notesTasksDao().markTaskThanked(id)
        haptics.playPoke(PokePattern.GENTLE_TAP)
        db.notesTasksDao().observeTasks().first().firstOrNull { it.id == id }?.let { pushTaskRecord(it, isUpdate = true) }
    }

    private suspend fun pushTaskRecord(entity: TaskEntity, isUpdate: Boolean) {
        val serialized = json.encodeToString(
            SyncedTaskDto.serializer(),
            SyncedTaskDto(
                id = entity.id,
                title = entity.title,
                assignedTo = entity.assignedTo,
                dueDateIso = entity.dueDateIso,
                recurrence = entity.recurrence,
                completed = entity.completed,
                thankedByPartner = entity.thankedByPartner,
                createdAtEpochMs = entity.createdAtEpochMs,
            ),
        )
        if (isUpdate) {
            syncEngine.updateEncryptedRecord(
                collection = "tasks",
                docId = entity.id,
                domain = CryptoDomain.NOTES_TASKS,
                plaintextJson = serialized,
            )
        } else {
            syncEngine.pushEncryptedRecord(
                collection = "tasks",
                docId = entity.id,
                domain = CryptoDomain.NOTES_TASKS,
                plaintextJson = serialized,
            )
        }
    }

    suspend fun addPlace(
        name: String,
        city: String,
        country: String,
        category: String,
        lat: Double,
        lng: Double,
        visitedDateIso: String,
        isWishlist: Boolean,
        rating: Int,
        memoryNote: String,
    ) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val clampedRating = rating.coerceIn(1, 5)
        db.placesDao().upsert(
            PlaceMemoryEntity(
                id = id,
                name = name.trim(),
                city = city.trim(),
                country = country.trim(),
                category = category,
                latitude = lat,
                longitude = lng,
                visitedDateIso = visitedDateIso,
                isWishlist = isWishlist,
                rating = clampedRating,
                memoryNote = memoryNote.trim(),
                createdAtEpochMs = now,
            ),
        )
        syncEngine.pushEncryptedRecord(
            collection = "places",
            docId = id,
            domain = CryptoDomain.LOCATION,
            plaintextJson = json.encodeToString(
                SyncedPlaceDto.serializer(),
                SyncedPlaceDto(
                    id = id,
                    name = name.trim(),
                    city = city.trim(),
                    country = country.trim(),
                    category = category,
                    latitude = lat,
                    longitude = lng,
                    visitedDateIso = visitedDateIso,
                    isWishlist = isWishlist,
                    rating = clampedRating,
                    memoryNote = memoryNote.trim(),
                    createdAtEpochMs = now,
                ),
            ),
        )
    }

    suspend fun deletePlace(placeId: String) {
        db.placesDao().deleteById(placeId)
        prefs.updateProfile { it.copy(placesSeededOnce = true) }
        haptics.tick()
        val tombstoneJson = json.encodeToString(
            SyncedPlaceDto.serializer(),
            SyncedPlaceDto(
                id = placeId,
                name = "",
                city = "",
                latitude = 0.0,
                longitude = 0.0,
                visitedDateIso = "",
                createdAtEpochMs = System.currentTimeMillis(),
                deleted = true,
            ),
        )
        syncEngine.updateEncryptedRecord(
            collection = "places",
            docId = placeId,
            domain = CryptoDomain.LOCATION,
            plaintextJson = tombstoneJson,
        )
        showTopToast("Place removed")
    }

    suspend fun setPreciseTrackingEnabled(enabled: Boolean) {
        prefs.updateProfile { it.copy(preciseTrackingEnabled = enabled) }
        haptics.tick()
        if (LocationTrackingService.hasForegroundLocationPermission(context)) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = LocationTrackingService.ACTION_SET_PRECISE_MODE
                putExtra(LocationTrackingService.EXTRA_PRECISE_ENABLED, enabled)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
        showTopToast(if (enabled) "Precise smooth live tracking on" else "Normal accurate tracking on")
    }

    fun requestLiveWatchBoost() {
        _partnerTelemetry.value = _partnerTelemetry.value.copy(
            mode = LocationMode.LIVE_WATCH,
            accuracyMeters = 3.2f,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        haptics.tick()
        syncScope.launch {
            relayPushBestEffort(RelayEventType.LIVE_WATCH_PING, "boost")
        }
    }

    suspend fun toggleSurprisePause(paused: Boolean, durationMinutes: Int? = null) {
        if (paused) {
            val profile = prefs.profileFlow.first()
            val mins = durationMinutes ?: profile.defaultPauseMinutes
            val now = System.currentTimeMillis()
            val resumeAt = GpsPausePolicy.computeResumeAtEpochMs(now, mins)
            prefs.updateProfile {
                it.copy(
                    locationMode = LocationMode.PAUSED_SURPRISE,
                    pauseResumeAtEpochMs = resumeAt,
                )
            }
            val delayMs = (resumeAt - now).coerceAtLeast(1_000L)
            GpsAutoResumeWorker.schedule(context, delayMs)
            gpsAutoResumeJob?.cancel()
            gpsAutoResumeJob = syncScope.launch {
                delay(delayMs)
                val latest = prefs.profileFlow.first()
                if (latest.locationMode == LocationMode.PAUSED_SURPRISE &&
                    latest.pauseResumeAtEpochMs > 0L &&
                    System.currentTimeMillis() >= latest.pauseResumeAtEpochMs - 1_500L
                ) {
                    toggleSurprisePause(paused = false)
                }
            }
            // Immediately push zeroed coordinates with honest surprise label
            val zeroed = LocationTrackingService.myTelemetry.value.copy(
                latitude = 0.0,
                longitude = 0.0,
                speedMps = 0f,
                placeLabel = "Paused for a surprise",
                mode = LocationMode.PAUSED_SURPRISE,
                updatedAtEpochMs = now,
            )
            syncScope.launch { syncEngine.pushLiveLocation(zeroed) }
            runCatching { context.stopService(Intent(context, LocationTrackingService::class.java)) }
        } else {
            gpsAutoResumeJob?.cancel()
            GpsAutoResumeWorker.cancel(context)
            prefs.updateProfile {
                it.copy(locationMode = LocationMode.AMBIENT, pauseResumeAtEpochMs = 0L)
            }
            val canStartLocationFgs = LocationTrackingService.hasBackgroundLocationPermission(context) ||
                (isProcessInForeground() && LocationTrackingService.hasForegroundLocationPermission(context))
            if (canStartLocationFgs) {
                val i = Intent(context, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_START_AMBIENT
                }
                runCatching { ContextCompat.startForegroundService(context, i) }
            }
        }
    }

    private fun isProcessInForeground(): Boolean = runCatching {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
            info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }.getOrDefault(false)

    suspend fun updateDefaultPauseMinutes(minutes: Int) {
        prefs.updateProfile { it.copy(defaultPauseMinutes = minutes) }
    }

    // --- WebRTC Voice & Video Calls ($0 P2P Encrypted) ---

    fun startCall(callType: CallType) {
        syncScope.launch {
            val profile = prefs.profileFlow.first()
            callManager.startOutgoingCall(
                callType = callType,
                workerBaseUrl = profile.pushRelayBaseUrl,
                coupleId = profile.coupleId,
                partnerUid = profile.partnerUid,
                onNotifyPartnerPush = { callId, type ->
                    relayPushBestEffort(RelayEventType.INCOMING_CALL, "${type.name}:$callId")
                },
            )
        }
    }

    fun acceptIncomingCall() {
        syncScope.launch {
            val profile = prefs.profileFlow.first()
            callManager.acceptIncomingCall(profile.pushRelayBaseUrl, profile.coupleId)
        }
    }

    fun endOrDeclineCall() {
        val id = callState.value.callId
        notifications.cancelIncomingCallNotification()
        callManager.endOrDeclineCall()
        if (id.isNotBlank()) {
            syncScope.launch { relayPushBestEffort(RelayEventType.CALL_ENDED, id) }
        }
    }

    // --- Live E2EE Co-op Mini-Game, Daily Couple Question & Love Coupons Sync ---

    fun defaultLoveCoupons(): List<LoveCouponItem> = listOf(
        LoveCouponItem("cpn_massage", "15-min shoulder massage", "Redeem anytime for an unhurried massage with zero complaints."),
        LoveCouponItem("cpn_foodrun", "Late-night craving run", "You pick the snack or meal; I handle the pickup or cooking."),
        LoveCouponItem("cpn_movie", "Movie night veto", "Full executive pick of tonight's movie and snacks."),
        LoveCouponItem("cpn_chore", "Chore skip pass", "Hand over any one household chore for the day."),
        LoveCouponItem("cpn_coffee", "Surprise coffee delivery", "Iced or hot favorite drink delivered right to your desk."),
    )

    fun parseLoveCoupons(rawJson: String): List<LoveCouponItem> {
        if (rawJson.isBlank()) return defaultLoveCoupons()
        return runCatching {
            json.decodeFromString(ListSerializer(LoveCouponItem.serializer()), rawJson)
        }.getOrDefault(defaultLoveCoupons()).ifEmpty { defaultLoveCoupons() }
    }

    suspend fun saveAndSyncLoveCoupons(coupons: List<LoveCouponItem>) {
        val encoded = json.encodeToString(ListSerializer(LoveCouponItem.serializer()), coupons)
        prefs.updateProfile { it.copy(loveCouponsJson = encoded) }
        pushCoopGameState("love_coupons", encoded)
    }

    suspend fun mergeRemoteLoveCoupons(rawJson: String) {
        val remote = runCatching {
            json.decodeFromString(ListSerializer(LoveCouponItem.serializer()), rawJson)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val local = parseLoveCoupons(prefs.profileFlow.first().loveCouponsJson)
        val mergedById = LinkedHashMap<String, LoveCouponItem>()
        (local + remote).forEach { item ->
            val existing = mergedById[item.id]
            mergedById[item.id] = if (existing == null) {
                item
            } else {
                existing.copy(
                    redeemed = existing.redeemed || item.redeemed,
                    redeemedBy = existing.redeemedBy.ifBlank { item.redeemedBy },
                    redeemedAtEpochMs = maxOf(existing.redeemedAtEpochMs, item.redeemedAtEpochMs),
                    createdAtEpochMs = maxOf(existing.createdAtEpochMs, item.createdAtEpochMs),
                )
            }
        }
        val mergedList = mergedById.values.sortedByDescending { it.createdAtEpochMs }
        val encoded = json.encodeToString(ListSerializer(LoveCouponItem.serializer()), mergedList)
        prefs.updateProfile { it.copy(loveCouponsJson = encoded) }
    }

    fun parseDailyQuestionState(rawJson: String): DailyQuestionSyncState {
        if (rawJson.isBlank()) return DailyQuestionSyncState(dateIso = LocalDate.now().toString())
        return runCatching {
            json.decodeFromString(DailyQuestionSyncState.serializer(), rawJson)
        }.getOrDefault(DailyQuestionSyncState(dateIso = LocalDate.now().toString()))
    }

    suspend fun mergeRemoteDailyQuestion(rawJson: String) {
        val remote = runCatching {
            json.decodeFromString(DailyQuestionSyncState.serializer(), rawJson)
        }.getOrNull() ?: return
        val profile = prefs.profileFlow.first()
        val local = parseDailyQuestionState(profile.dailyQuestionStateJson)
        val today = LocalDate.now()
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1).toString()

        if (remote.dateIso < local.dateIso) return

        val mergedAnswers = if (remote.dateIso == local.dateIso) {
            local.answersByUid + remote.answersByUid
        } else {
            remote.answersByUid
        }
        val prevLastCompleted = maxOf(local.lastCompletedDateIso, remote.lastCompletedDateIso)
        val baseStreak = maxOf(local.streak, remote.streak)
        val bothToday = remote.dateIso == todayIso && mergedAnswers.size >= 2
        val (nextStreak, nextLastCompleted) = if (bothToday && prevLastCompleted != todayIso) {
            val incremented = if (prevLastCompleted == yesterdayIso) baseStreak + 1 else 1
            incremented to todayIso
        } else {
            baseStreak to prevLastCompleted
        }
        val mergedHistory = mergeDailyQHistory(
            parseDailyQHistory(profile.dailyQuestionHistoryJson),
            remote.history,
        )
        val mergedState = DailyQuestionSyncState(
            dateIso = remote.dateIso,
            promptIndex = remote.promptIndex,
            answersByUid = mergedAnswers,
            streak = nextStreak,
            lastCompletedDateIso = nextLastCompleted,
            history = mergedHistory.take(6),
        )
        val encoded = json.encodeToString(DailyQuestionSyncState.serializer(), mergedState)
        val encodedHistory = json.encodeToString(ListSerializer(DailyQuestionHistoryEntry.serializer()), mergedHistory)
        prefs.updateProfile {
            it.copy(
                dailyQuestionStateJson = encoded,
                dailyQuestionStreak = nextStreak,
                dailyQuestionHistoryJson = encodedHistory,
            )
        }
        if (mergedAnswers.size > remote.answersByUid.size) {
            pushCoopGameState("daily_question", encoded)
        }
    }

    fun parseDailyQHistory(rawJson: String): List<DailyQuestionHistoryEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(DailyQuestionHistoryEntry.serializer()), rawJson)
        }.getOrDefault(emptyList())
    }

    private fun mergeDailyQHistory(
        local: List<DailyQuestionHistoryEntry>,
        remote: List<DailyQuestionHistoryEntry>,
    ): List<DailyQuestionHistoryEntry> {
        val byDate = LinkedHashMap<String, DailyQuestionHistoryEntry>()
        (local + remote).forEach { entry ->
            val prev = byDate[entry.dateIso]
            byDate[entry.dateIso] = if (prev == null) {
                entry
            } else {
                prev.copy(
                    questionText = prev.questionText.ifBlank { entry.questionText },
                    answersByUid = prev.answersByUid + entry.answersByUid,
                )
            }
        }
        return byDate.values.sortedByDescending { it.dateIso }.take(120)
    }

    suspend fun submitDailyQuestionAnswer(answer: String, promptIndex: Int, questionText: String = "") {
        val uid = syncEngine.currentUid ?: "me"
        val today = LocalDate.now()
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1).toString()
        val profile = prefs.profileFlow.first()
        val existing = parseDailyQuestionState(profile.dailyQuestionStateJson)
        val baseAnswers = if (existing.dateIso == todayIso) existing.answersByUid else emptyMap()
        val updatedAnswers = baseAnswers + (uid to answer.trim())
        val unlockedBoth = updatedAnswers.size >= 2
        val (nextStreak, nextLastCompleted) = if (unlockedBoth && existing.lastCompletedDateIso != todayIso) {
            val incremented = if (existing.lastCompletedDateIso == yesterdayIso) maxOf(1, existing.streak + 1) else 1
            incremented to todayIso
        } else {
            existing.streak to existing.lastCompletedDateIso
        }
        val currentEntry = DailyQuestionHistoryEntry(
            dateIso = todayIso,
            promptIndex = promptIndex,
            questionText = questionText,
            answersByUid = updatedAnswers,
        )
        val mergedHistory = mergeDailyQHistory(
            parseDailyQHistory(profile.dailyQuestionHistoryJson),
            listOf(currentEntry),
        )
        val nextState = DailyQuestionSyncState(
            dateIso = todayIso,
            promptIndex = promptIndex,
            answersByUid = updatedAnswers,
            streak = nextStreak,
            lastCompletedDateIso = nextLastCompleted,
            history = mergedHistory.take(6),
        )
        val encoded = json.encodeToString(DailyQuestionSyncState.serializer(), nextState)
        val encodedHistory = json.encodeToString(ListSerializer(DailyQuestionHistoryEntry.serializer()), mergedHistory)
        prefs.updateProfile {
            it.copy(
                dailyQuestionStateJson = encoded,
                dailyQuestionStreak = nextStreak,
                dailyQuestionHistoryJson = encodedHistory,
            )
        }
        pushCoopGameState("daily_question", encoded)
        if (unlockedBoth) {
            triggerCelebration("Both answers unlocked!", "Day $nextStreak streak together")
        } else {
            sfx.playMessageSent()
            haptics.tick()
        }
    }

    fun defaultDateWheelSlices(): List<DateWheelSlice> = listOf(
        DateWheelSlice("Ramen & walk", 0xFFD98B9AL),
        DateWheelSlice("Cook together", 0xFF473742L),
        DateWheelSlice("Cozy movie", 0xFFE6C9A8L),
        DateWheelSlice("Dessert run", 0xFF2D3944L),
        DateWheelSlice("Sunset drive", 0xFFC46D82L),
        DateWheelSlice("Game night", 0xFF39463EL),
        DateWheelSlice("Coffee date", 0xFFD8A878L),
        DateWheelSlice("Picnic spot", 0xFF3A303BL),
    )

    fun parseDateWheelSlices(rawJson: String): List<DateWheelSlice> {
        if (rawJson.isBlank()) return defaultDateWheelSlices()
        return runCatching {
            json.decodeFromString(DateWheelSyncState.serializer(), rawJson).slices
        }.getOrNull()?.takeIf { it.size >= 2 } ?: defaultDateWheelSlices()
    }

    suspend fun saveAndSyncDateWheel(slices: List<DateWheelSlice>) {
        val clean = slices.filter { it.label.isNotBlank() }.take(12)
        if (clean.size < 2) return
        val dto = DateWheelSyncState(slices = clean, updatedAtEpochMs = System.currentTimeMillis())
        val encoded = json.encodeToString(DateWheelSyncState.serializer(), dto)
        prefs.updateProfile { it.copy(dateWheelConfigJson = encoded) }
        pushCoopGameState("date_wheel", encoded)
        haptics.tick()
        showTopToast("Date wheel saved & synced")
    }

    suspend fun mergeRemoteDateWheel(rawJson: String) {
        val remote = runCatching {
            json.decodeFromString(DateWheelSyncState.serializer(), rawJson)
        }.getOrNull() ?: return
        if (remote.slices.size < 2) return
        val localRaw = prefs.profileFlow.first().dateWheelConfigJson
        val localTs = runCatching {
            json.decodeFromString(DateWheelSyncState.serializer(), localRaw).updatedAtEpochMs
        }.getOrDefault(0L)
        if (remote.updatedAtEpochMs >= localTs) {
            prefs.updateProfile { it.copy(dateWheelConfigJson = rawJson) }
        }
    }

    suspend fun pushCoopGameState(gameType: String, stateJson: String) {
        syncEngine.pushGameState(gameType, stateJson)
    }

    fun observeCoopGameState(gameType: String): Flow<String> =
        syncEngine.observeGameState(gameType)

    // --- Saved Geofences (Arrived Safely) ---

    fun parseGeofences(rawJson: String): List<SavedGeofence> = runCatching {
        json.decodeFromString(ListSerializer(SavedGeofence.serializer()), rawJson)
    }.getOrDefault(emptyList())

    suspend fun saveGeofence(name: String, lat: Double, lng: Double, radiusMeters: Float = 150f): Boolean {
        if ((lat == 0.0 && lng == 0.0) || lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
        val trimmed = name.trim()
        if (trimmed.isBlank()) return false
        val current = parseGeofences(prefs.profileFlow.first().savedGeofencesJson).toMutableList()
        current.add(
            SavedGeofence(
                id = UUID.randomUUID().toString().take(10),
                name = trimmed,
                latitude = lat,
                longitude = lng,
                radiusMeters = radiusMeters.coerceIn(50f, 1000f),
            ),
        )
        val encoded = json.encodeToString(ListSerializer(SavedGeofence.serializer()), current)
        prefs.updateProfile { it.copy(savedGeofencesJson = encoded) }
        return true
    }

    suspend fun removeGeofence(id: String) {
        val updated = parseGeofences(prefs.profileFlow.first().savedGeofencesJson).filterNot { it.id == id }
        val encoded = json.encodeToString(ListSerializer(SavedGeofence.serializer()), updated)
        prefs.updateProfile { it.copy(savedGeofencesJson = encoded) }
    }

    // --- Profile, Settings & Private Avatar Storage (EXIF-upright, <= 320px, synced live E2EE) ---

    suspend fun saveAvatarFromUri(uri: Uri, isPartner: Boolean): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "avatars").apply {
                mkdirs()
                File(this, ".nomedia").apply { if (!exists()) createNewFile() }
            }
            val bytes = prepareExifOrientedPhotoBytes(maxDim = 320, quality = 86) {
                context.contentResolver.openInputStream(uri)
            }
            val ts = System.currentTimeMillis()
            val prefix = if (isPartner) "partner_avatar_" else "my_avatar_"
            val outFile = File(dir, "$prefix$ts.jpg")
            writeBytesAtomically(outFile, bytes)

            val prevProfile = prefs.profileFlow.first()
            val previousPath = if (isPartner) prevProfile.partnerAvatarPath else prevProfile.myAvatarPath
            val myUid = syncEngine.currentUid ?: "me"
            val blobId = "av_${myUid.take(8)}_$ts"

            prefs.updateProfile {
                if (isPartner) it.copy(partnerAvatarPath = outFile.absolutePath)
                else it.copy(myAvatarPath = outFile.absolutePath, myAvatarBlobId = blobId)
            }
            if (previousPath.isNotBlank() && previousPath != outFile.absolutePath) {
                runCatching { File(previousPath).delete() }
            }

            // Sync YOUR avatar live E2EE to your partner's phone so both see each other on Home, Chat & Atlas!
            if (!isPartner && syncEngine.isFirebaseConfigured) {
                syncEngine.uploadEncryptedBinaryBlob(blobId, bytes, CryptoDomain.THEME)
                val mergedAvatars = lastRemoteAvatarMap.toMutableMap().apply {
                    if (prevProfile.partnerUid.isNotBlank() && prevProfile.partnerAvatarBlobId.isNotBlank() && !containsKey(prevProfile.partnerUid)) {
                        put(prevProfile.partnerUid, AvatarEntryDto(blobId = prevProfile.partnerAvatarBlobId, updatedAtEpochMs = ts - 1))
                    }
                    put(myUid, AvatarEntryDto(blobId = blobId, updatedAtEpochMs = ts))
                }
                lastRemoteAvatarMap = mergedAvatars
                val payload = SyncedAvatarStateDto(byUid = mergedAvatars)
                syncEngine.pushGameState("avatar_state", json.encodeToString(SyncedAvatarStateDto.serializer(), payload))
            }
            showTopToast(if (isPartner) "Updated partner photo" else "Profile photo updated & synced")
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun saveBirthdays(myBirthdayIso: String, partnerBirthdayIso: String) {
        val cleanMyBday = myBirthdayIso.trim()
        val cleanPartnerBday = partnerBirthdayIso.trim()
        prefs.updateProfile {
            it.copy(myBirthdayIso = cleanMyBday, partnerBirthdayIso = cleanPartnerBday)
        }
        pushBirthdaysToSync(cleanMyBday, cleanPartnerBday)
    }

    private suspend fun pushBirthdaysToSync(cleanMyBday: String, cleanPartnerBday: String) {
        if (!syncEngine.isFirebaseConfigured) return
        val myUid = syncEngine.currentUid ?: "me"
        val curP = prefs.profileFlow.first()
        val merged = lastRemoteBirthdayMap.toMutableMap().apply {
            put(myUid, cleanMyBday)
            if (curP.partnerUid.isNotBlank()) {
                put(curP.partnerUid, cleanPartnerBday)
            }
        }
        lastRemoteBirthdayMap = merged
        syncScope.launch {
            syncEngine.pushGameState(
                "birthdays_sync",
                json.encodeToString(
                    SyncedBirthdaysDto.serializer(),
                    SyncedBirthdaysDto(byUid = merged, updatedAtEpochMs = System.currentTimeMillis()),
                ),
            )
        }
    }

    suspend fun updateSettingsProfile(
        myName: String,
        partnerName: String,
        startDateIso: String,
        monthEndPolicy: MonthEndPolicy,
        defaultPauseMinutes: Int,
        vaultBiometricLock: Boolean,
        flagSecureVault: Boolean,
        quietHoursEnabled: Boolean,
        discreetLockscreenNotifs: Boolean,
        paperGrainEnabled: Boolean,
        soundEffectsEnabled: Boolean = true,
        hapticsEnabled: Boolean = true,
        sfxPack: SfxSoundPack = SfxSoundPack.SOFT_CHIMES,
        callRingtoneUri: String = "",
        notificationSoundUri: String = "",
        showBloomCompanion: Boolean = true,
        use24HourTime: Boolean = false,
        showPetCompanion: Boolean = true,
        screenTapEffectsEnabled: Boolean = true,
        myBirthdayIso: String = "",
        partnerBirthdayIso: String = "",
    ) {
        val cleanMyBday = myBirthdayIso.trim()
        val cleanPartnerBday = partnerBirthdayIso.trim()
        prefs.updateProfile {
            it.copy(
                myName = myName.ifBlank { "You" },
                partnerName = partnerName.ifBlank { "Partner" },
                relationshipStartIso = startDateIso,
                monthEndPolicy = monthEndPolicy,
                defaultPauseMinutes = defaultPauseMinutes,
                vaultBiometricLock = vaultBiometricLock,
                flagSecureVault = flagSecureVault,
                quietHoursEnabled = quietHoursEnabled,
                discreetLockscreenNotifs = discreetLockscreenNotifs,
                paperGrainEnabled = paperGrainEnabled,
                soundEffectsEnabled = soundEffectsEnabled,
                hapticsEnabled = hapticsEnabled,
                sfxPack = sfxPack,
                callRingtoneUri = callRingtoneUri,
                notificationSoundUri = notificationSoundUri,
                showBloomCompanion = showBloomCompanion,
                use24HourTime = use24HourTime,
                showPetCompanion = showPetCompanion,
                screenTapEffectsEnabled = screenTapEffectsEnabled,
                myBirthdayIso = cleanMyBday,
                partnerBirthdayIso = cleanPartnerBday,
            )
        }
        pushBirthdaysToSync(cleanMyBday, cleanPartnerBday)
        LovePictureWidget.refreshAll(context)
    }

    // --- TikTok-Style Chat Streak & Shared Couple Companion Dog ---

    private suspend fun recordChatStreakActivity(senderUid: String, epochMs: Long) {
        val today = LocalDate.now()
        var prevDays = 0
        var updatedState = ChatStreakState()
        var encoded = ""
        prefs.updateProfile { p ->
            val prev = parseChatStreak(p.chatStreakJson)
            prevDays = prev.currentDays
            updatedState = ChatStreakEngine.recordMessage(prev, senderUid, today, epochMs)
            encoded = json.encodeToString(ChatStreakState.serializer(), updatedState)
            p.copy(chatStreakJson = encoded)
        }
        syncEngine.pushGameState("chat_streak", encoded)
        if (updatedState.currentDays > prevDays && updatedState.currentDays in setOf(3, 7, 14, 30, 50, 100, 200, 365)) {
            sfx.playStreakSpark()
            _celebrationEvents.tryEmit(
                CelebrationEvent(
                    title = "${updatedState.currentDays}-day Chat Streak!",
                    subtitle = ChatStreakEngine.tierForDays(updatedState.currentDays).title,
                ),
            )
        }
    }

    suspend fun rekindleChatStreak() {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val myUid = syncEngine.currentUid ?: "me"
        var didRestore = false
        var restored = ChatStreakState()
        var encoded = ""
        prefs.updateProfile { p ->
            val prev = parseChatStreak(p.chatStreakJson)
            val next = ChatStreakEngine.requestRekindle(prev, myUid, today, now)
            if (next.currentDays > prev.currentDays) {
                didRestore = true
                restored = next
                encoded = json.encodeToString(ChatStreakState.serializer(), next)
                p.copy(chatStreakJson = encoded)
            } else p
        }
        if (didRestore) {
            syncEngine.pushGameState("chat_streak", encoded)
            sfx.playStreakSpark()
            haptics.playPoke(PokePattern.HEARTBEAT)
            _celebrationEvents.tryEmit(
                CelebrationEvent(
                    title = "Flame rekindled! ${restored.currentDays} days",
                    subtitle = "Your streak is glowing bright again",
                ),
            )
            emitPetPulse(trigger = "streak_rekindle", customLine = "Yay! Our flame is burning bright again!", animAction = "celebrate")
        }
    }

    private suspend fun awardPetPassiveXp(xp: Int) {
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            val next = CouplePetEngine.awardPassiveCoupleXp(cur, xp)
            encoded = json.encodeToString(CouplePetState.serializer(), next)
            p.copy(couplePetJson = encoded)
        }
        syncEngine.pushGameState("pet_dog", encoded)
    }

    suspend fun feedCouplePet(treatName: String = "strawberry biscuit"): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.feedTreat(cur, myUid, p.myName, treatName)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(outcome, encoded, sfxAction = "treat", customLine = "Nom nom! Best $treatName ever! (+${outcome.xpGained} XP)")
        return outcome
    }

    suspend fun feedCouplePetTreat(treat: PetTreat): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.feedSpecificTreat(cur, myUid, p.myName, treat)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(outcome, encoded, sfxAction = "treat", customLine = "${treat.reactionLine} (+${outcome.xpGained} XP)")
        return outcome
    }

    suspend fun petCouplePet(): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.petBelly(cur, myUid, p.myName)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(outcome, encoded, sfxAction = "happy", customLine = "Hehe belly rubs!! Tail on turbo! (+${outcome.xpGained} XP)")
        return outcome
    }

    suspend fun recordCouplePetBellyCombo(comboCount: Int): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.recordBellyCombo(cur, myUid, p.myName, comboCount)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(
            outcome,
            encoded,
            sfxAction = "happy",
            customLine = "HEHE! ${comboCount}x belly rub bliss! (+${outcome.xpGained} XP)",
        )
        return outcome
    }

    suspend fun recordCouplePetFetchScore(score: Int): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.recordFetchScore(cur, myUid, p.myName, score)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(
            outcome,
            encoded,
            sfxAction = "bark",
            customLine = "Caught $score hearts!! Best Fetch game ever! (+${outcome.xpGained} XP)",
        )
        return outcome
    }

    suspend fun sendCouplePetLoveDelivery(note: String): CouplePetEngine.CareOutcome? {
        val clean = note.trim().take(120)
        if (clean.isBlank()) return null
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        var partnerNameSnap = "Partner"
        prefs.updateProfile { p ->
            partnerNameSnap = p.partnerName
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.sendLoveDelivery(cur, myUid, p.myName, clean)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(
            outcome,
            encoded,
            sfxAction = "happy",
            customLine = "Sprinting your paw-mail to $partnerNameSnap! (+${outcome.xpGained} XP)",
        )
        showTopToast("${outcome.state.name} delivered your note to $partnerNameSnap")
        return outcome
    }

    suspend fun playCouplePetTrick(trick: PetTrick): CouplePetEngine.CareOutcome {
        val myUid = syncEngine.currentUid ?: "me"
        lateinit var outcome: CouplePetEngine.CareOutcome
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            outcome = CouplePetEngine.playTrick(cur, myUid, p.myName, trick)
            encoded = json.encodeToString(CouplePetState.serializer(), outcome.state)
            p.copy(couplePetJson = encoded)
        }
        broadcastPetOutcome(outcome, encoded, sfxAction = "bark", customLine = trick.reactionLine)
        return outcome
    }

    suspend fun customizeCouplePet(
        name: String,
        coatId: String,
        accessoryId: String = "",
        headwearId: String? = null,
        neckwearId: String? = null,
        eyewearId: String? = null,
    ) {
        val now = System.currentTimeMillis()
        var encoded = ""
        prefs.updateProfile { p ->
            val cur = parseCouplePet(p.couplePetJson)
            val resolved = CouplePetEngine.resolveEquippedSlots(cur)
            val nextHead = headwearId ?: resolved.headwear?.id.orEmpty()
            val nextNeck = neckwearId ?: resolved.neckwear?.id.orEmpty()
            val nextEye = eyewearId ?: resolved.eyewearAura?.id.orEmpty()
            val primaryLegacy = accessoryId.ifBlank {
                nextHead.ifBlank { nextNeck.ifBlank { nextEye.ifBlank { "none" } } }
            }
            val updated = cur.copy(
                name = name.trim().take(18).ifBlank { cur.name },
                coatId = coatId,
                equippedAccessoryId = primaryLegacy,
                equippedHeadwearId = nextHead,
                equippedNeckwearId = nextNeck,
                equippedEyewearId = nextEye,
                adoptedAtEpochMs = if (cur.adoptedAtEpochMs > 0L) cur.adoptedAtEpochMs else now,
                anchorEpochMs = if (cur.anchorEpochMs > 0L) cur.anchorEpochMs else now,
                updatedAtEpochMs = now,
            )
            encoded = json.encodeToString(CouplePetState.serializer(), updated)
            p.copy(couplePetJson = encoded)
        }
        syncEngine.pushGameState("pet_dog", encoded)
        sfx.playPetBark()
        haptics.lightTap()
        emitPetPulse(trigger = "pet_style", customLine = "Woof! Look at my fresh new outfit!", animAction = "spin")
    }

    private suspend fun broadcastPetOutcome(
        outcome: CouplePetEngine.CareOutcome,
        encodedState: String,
        sfxAction: String,
        customLine: String,
    ) {
        syncEngine.pushGameState("pet_dog", encodedState)
        growBloom(2)
        when (sfxAction) {
            "treat" -> sfx.playPetTreat()
            "happy" -> sfx.playPetHappy()
            else -> sfx.playPetBark()
        }
        haptics.lightTap()
        emitPetPulse(
            trigger = "pet_care",
            customLine = customLine,
            animAction = if (sfxAction == "treat") "treat" else if (sfxAction == "bark") "spin" else "rub",
        )
        val evolved = outcome.evolvedTo
        if (evolved != null) {
            sfx.playCelebration()
            haptics.playPoke(PokePattern.HEARTBEAT)
            _celebrationEvents.tryEmit(
                CelebrationEvent(
                    title = "${outcome.state.name} grew up!",
                    subtitle = "Now a ${evolved.title} · ${evolved.perkSummary}",
                ),
            )
        } else if (outcome.triggeredCoopBonus) {
            sfx.playCelebration()
            haptics.playPoke(PokePattern.HEARTBEAT)
            _celebrationEvents.tryEmit(
                CelebrationEvent(
                    title = "Co-parent harmony bonus!",
                    subtitle = "Both of you cared for ${outcome.state.name} today (+25 XP)",
                ),
            )
        }
    }
}
