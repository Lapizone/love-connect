package com.loveconnect.app.feature.chat

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.loveconnect.app.data.ChatOutgoingState
import com.loveconnect.app.data.ChatSendStatus
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.feature.camera.PhotoEditorSurface
import com.loveconnect.app.feature.camera.decodeUprightBitmapFromStream
import com.loveconnect.core.common.chat.ChatLinkAndPresenceHelper
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.common.streak.ChatStreakState
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.crypto.TinkStreamingAeadDataSource
import com.loveconnect.core.database.entity.MessageEntity
import com.loveconnect.core.database.entity.VaultItemEntity
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveEmptyState
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import com.loveconnect.core.network.gif.GifFeedCategory
import com.loveconnect.core.network.gif.GifMediaItem
import com.loveconnect.core.network.gif.MemeGifSearchClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sin

private const val MAX_KEYBOARD_MEDIA_BYTES = 12 * 1024 * 1024 // 12 MB ceiling for Gboard/IME GIFs

private object ChatMediaThumbCache {
    private val cache = android.util.LruCache<String, ImageBitmap>(40)
    fun get(id: String): ImageBitmap? = cache.get(id)
    fun put(id: String, bmp: ImageBitmap) {
        cache.put(id, bmp)
    }
}

private object ChatScrollMemory {
    var anchorKey: String? = null
    var anchorOffset: Int = 0
    var wasAtBottom: Boolean = true
    var lastSeenNewestMsgId: String? = null
}

private sealed interface ChatTimelineItem {
    val stableKey: String
    data class DayDivider(val dateIso: String, val label: String) : ChatTimelineItem {
        override val stableKey: String = "day_$dateIso"
    }
    data class Bubble(val message: MessageEntity) : ChatTimelineItem {
        override val stableKey: String = message.id
    }
}

private fun readCappedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val n = stream.read(buf)
        if (n <= 0) break
        total += n
        if (total > maxBytes) return null
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenCamera: () -> Unit,
    onSetFlagSecure: (Boolean) -> Unit = {},
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val use24Hour = LocalUse24HourTime.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    val messages by repository.messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val streakState by repository.chatStreakFlow.collectAsStateWithLifecycle(initialValue = ChatStreakState())
    val partnerTyping by repository.partnerTypingInChat.collectAsStateWithLifecycle()
    val partnerPresence by repository.partnerPresence.collectAsStateWithLifecycle()
    val partnerReceipt by repository.partnerChatReceipt.collectAsStateWithLifecycle()
    val vaultItems by repository.vaultAllFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val vaultById = remember(vaultItems) { vaultItems.associateBy { it.id } }
    val messagesById = remember(messages) { messages.associateBy { it.id } }
    val pinnedIds = remember(profile.pinnedMessageIdsCsv) {
        profile.pinnedMessageIdsCsv.split(',').filter { it.isNotBlank() }
    }
    val pinnedIdSet = remember(pinnedIds) { pinnedIds.toSet() }
    val customReactions = remember(profile.customReactionEmojisCsv) {
        ChatLinkAndPresenceHelper.parseCustomReactions(profile.customReactionEmojisCsv)
    }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val lastMyMessageId = remember(messages) { messages.lastOrNull { it.isFromMe }?.id }

    // Build WhatsApp-style calendar day divider list (refreshes automatically past midnight & updates presence!)
    var minuteTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            minuteTick++
        }
    }
    val presenceSummary = remember(partnerPresence, minuteTick) {
        ChatLinkAndPresenceHelper.evaluatePresence(
            online = partnerPresence.online,
            lastSeenEpochMs = partnerPresence.lastSeenEpochMs,
            nowMs = System.currentTimeMillis(),
        )
    }
    val today = remember(messages.size, minuteTick) { LocalDate.now() }
    val timelineItems = remember(messages, today) {
        buildList<ChatTimelineItem>(messages.size + 8) {
            var lastDate: LocalDate? = null
            messages.forEach { msg ->
                val msgDate = LoveTimeFormatter.localDateForEpoch(msg.createdAtEpochMs)
                if (msgDate != lastDate) {
                    add(
                        ChatTimelineItem.DayDivider(
                            dateIso = msgDate.toString(),
                            label = LoveTimeFormatter.formatChatDayDivider(msgDate, today),
                        ),
                    )
                    lastDate = msgDate
                }
                add(ChatTimelineItem.Bubble(msg))
            }
        }
    }
    val reversedTimeline = remember(timelineItems) { timelineItems.asReversed() }

    val composerState = rememberTextFieldState()
    var composerText by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<MessageEntity?>(null) }

    val callState by repository.callState.collectAsStateWithLifecycle()
    val voiceRecorder = remember(context) { VoiceMessageRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var recordingAmp by remember { mutableFloatStateOf(0.15f) }
    var activeVoicePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingVoiceMsgId by remember { mutableStateOf<String?>(null) }
    var voicePlayProgress by remember { mutableFloatStateOf(0f) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && voiceRecorder.start()) {
            isRecordingVoice = true
            recordingElapsedMs = 0L
        } else if (!granted) {
            repository.showTopToast("Microphone permission needed for voice messages", isError = true)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            recordingAmp = voiceRecorder.currentAmplitudeNormalized()
            delay(85L)
        }
    }

    LaunchedEffect(playingVoiceMsgId) {
        while (playingVoiceMsgId != null) {
            val mp = activeVoicePlayer
            if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                val dur = runCatching { mp.duration }.getOrDefault(1).coerceAtLeast(1)
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                voicePlayProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(80L)
        }
        voicePlayProgress = 0f
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            runCatching {
                activeVoicePlayer?.stop()
                activeVoicePlayer?.release()
            }
            activeVoicePlayer = null
        }
    }

    // Broadcast real-time typing status to partner when composer has text (auto-clears after 3.5s idle or screen exit)
    val currentDraftText = composerText
    LaunchedEffect(currentDraftText) {
        if (currentDraftText.isNotBlank()) {
            repository.setMyChatTyping(true)
            delay(3_500L)
            repository.setMyChatTyping(false)
        } else {
            repository.setMyChatTyping(false)
        }
    }
    DisposableEffect(Unit) {
        onDispose { repository.setMyChatTyping(false) }
    }
    var viewOnceEnabled by remember { mutableStateOf(false) }
    var showGifTray by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var composerExpanded by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchMatchCursor by remember { mutableIntStateOf(0) }
    var showStreakSheet by remember { mutableStateOf(false) }
    var viewingFile by remember { mutableStateOf<Pair<VaultItemEntity, String>?>(null) }
    val outgoingChatStates by repository.outgoingChatStates.collectAsStateWithLifecycle()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                repository.sendFileMessage(uri)
                    .onSuccess {
                        repository.showTopToast("Sent file to ${profile.partnerName}")
                    }
                    .onFailure { err ->
                        repository.showTopToast(err.message ?: "Could not send file", isError = true)
                    }
            }
        }
    }
    var gifCategory by remember { mutableStateOf(GifFeedCategory.REACTION_GIFS) }
    var gifSearchQuery by remember { mutableStateOf("") }
    var gifRefreshNonce by remember { mutableIntStateOf(0) }
    var gifItems by remember { mutableStateOf<List<GifMediaItem>>(emptyList()) }
    var gifLoading by remember { mutableStateOf(false) }

    var viewingMediaMsg by remember { mutableStateOf<MessageEntity?>(null) }
    var reactingMessageId by remember { mutableStateOf<String?>(null) }
    var customPickerTargetMsgId by remember { mutableStateOf<String?>(null) }
    var replyingToMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var showPartnerInfoSheet by remember { mutableStateOf(false) }
    var expandedTimestampMessageId by remember { mutableStateOf<String?>(null) }
    var editingGalleryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var burstEmoji by remember { mutableStateOf<String?>(null) }
    var unreadWhileScrolledUp by remember { mutableIntStateOf(0) }
    var lastObservedMsgId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1_800L)
            highlightedMessageId = null
        }
    }

    val latestViewOnce by rememberUpdatedState(viewOnceEnabled)
    val latestPartnerName by rememberUpdatedState(profile.partnerName)

    val listState = rememberLazyListState()
    var hasPositionedInitial by remember { mutableStateOf(false) }
    val typingOffset = if (partnerTyping) 1 else 0
    val isNearBottom by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex <= 1
        }
    }

    fun reversedListIndexForMessageId(targetId: String): Int {
        val idx = reversedTimeline.indexOfFirst { it is ChatTimelineItem.Bubble && it.message.id == targetId }
        return if (idx < 0) -1 else idx + typingOffset
    }

    // Persist exact scroll position while user reads history so re-entering Chat resumes right where they left off
    LaunchedEffect(listState, reversedTimeline, messages.lastOrNull()?.id, partnerTyping) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (firstIdx, firstOff) ->
                if (!hasPositionedInitial || reversedTimeline.isEmpty()) return@collect
                val offset = if (partnerTyping) 1 else 0
                val atBottom = firstIdx <= offset && firstOff <= 48
                ChatScrollMemory.wasAtBottom = atBottom
                ChatScrollMemory.anchorKey = reversedTimeline.getOrNull((firstIdx - offset).coerceAtLeast(0))?.stableKey
                ChatScrollMemory.anchorOffset = firstOff
                ChatScrollMemory.lastSeenNewestMsgId = messages.lastOrNull()?.id
            }
    }

    // Open at latest message (index 0 in reverseLayout) or restore saved reading position if unchanged
    LaunchedEffect(reversedTimeline.size, messages.lastOrNull()?.id) {
        val newest = messages.lastOrNull() ?: return@LaunchedEffect
        val isFirstLoad = lastObservedMsgId == null
        val isNewMessage = lastObservedMsgId != newest.id
        lastObservedMsgId = newest.id

        if (isFirstLoad) {
            val canRestore = !ChatScrollMemory.wasAtBottom &&
                ChatScrollMemory.anchorKey != null &&
                ChatScrollMemory.lastSeenNewestMsgId == newest.id
            val restoredIdx = if (canRestore) {
                reversedTimeline.indexOfFirst { it.stableKey == ChatScrollMemory.anchorKey }
            } else -1
            if (restoredIdx >= 0) {
                listState.scrollToItem(restoredIdx + (if (partnerTyping) 1 else 0), ChatScrollMemory.anchorOffset)
            } else {
                listState.scrollToItem(0, 0)
                unreadWhileScrolledUp = 0
                ChatScrollMemory.wasAtBottom = true
                repository.markChatReadUpTo(newest.createdAtEpochMs)
            }
            hasPositionedInitial = true
        } else if (isNewMessage) {
            if (isNearBottom || newest.isFromMe) {
                listState.animateScrollToItem(0)
                unreadWhileScrolledUp = 0
                ChatScrollMemory.wasAtBottom = true
                repository.markChatReadUpTo(newest.createdAtEpochMs)
            } else {
                unreadWhileScrolledUp += 1
            }
        }
    }

    // Clear unread dot & badge as soon as user scrolls back to the latest messages
    LaunchedEffect(isNearBottom, messages.lastOrNull()?.createdAtEpochMs) {
        if (isNearBottom) {
            unreadWhileScrolledUp = 0
            val newestTs = messages.lastOrNull()?.createdAtEpochMs ?: System.currentTimeMillis()
            repository.markChatReadUpTo(newestTs)
        }
    }

    // Load live real Meme GIFs & Reaction GIFs whenever tray opens, category switches, or user types a search!
    LaunchedEffect(showGifTray, gifCategory, gifSearchQuery, gifRefreshNonce) {
        if (!showGifTray) return@LaunchedEffect
        val q = gifSearchQuery.trim()
        if (q.isNotEmpty()) {
            delay(300L)
        }
        gifLoading = true
        gifItems = runCatching {
            if (q.isNotEmpty()) repository.gifSearch.search(q)
            else repository.gifSearch.loadCategory(gifCategory)
        }.getOrDefault(MemeGifSearchClient.NOTO_ANIMATED_STICKERS)
        gifLoading = false
    }

    var partnerBmp by remember(profile.partnerAvatarPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(profile.partnerAvatarPath) {
        partnerBmp = if (profile.partnerAvatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(profile.partnerAvatarPath)
                if (f.exists()) runCatching { BitmapFactory.decodeFile(profile.partnerAvatarPath)?.asImageBitmap() }.getOrNull() else null
            }
        } else null
    }

    // Rich keyboard GIF / Sticker / Image receiver (Gboard, Samsung Keyboard, SwiftKey, Clipboard paste!)
    val keyboardMediaReceiver = remember {
        ReceiveContentListener { transferableContent ->
            val clipData = transferableContent.clipEntry.clipData
            var consumedMedia = false
            for (i in 0 until clipData.itemCount) {
                val uri = clipData.getItemAt(i)?.uri ?: continue
                val resolvedMime = context.contentResolver.getType(uri)
                    ?: (0 until clipData.description.mimeTypeCount).firstNotNullOfOrNull { idx ->
                        clipData.description.getMimeType(idx)?.takeIf { it.startsWith("image/") }
                    }
                    ?: continue
                if (!resolvedMime.startsWith("image/")) continue

                // Open the OS ParcelFileDescriptor synchronously while the IME temporary URI grant is active,
                // then stream-read off the Main thread to prevent ANRs or permission expiration races!
                val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                if (pfd != null) {
                    consumedMedia = true
                    val isViewOnce = latestViewOnce
                    val job = scope.launch {
                        val bytes = withContext(Dispatchers.IO) {
                            runCatching {
                                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                                    readCappedBytes(input, MAX_KEYBOARD_MEDIA_BYTES)
                                }
                            }.getOrNull()
                        }
                        if (bytes == null || bytes.isEmpty()) {
                            repository.showTopToast("Media is too large (max 12 MB)", isError = true)
                        } else {
                            runCatching {
                                val sentAnimated = repository.sendKeyboardMediaBytes(bytes, resolvedMime, viewOnce = isViewOnce)
                                viewOnceEnabled = false
                                burstEmoji = "✨"
                                repository.showTopToast(
                                    if (sentAnimated) "Sent GIF to $latestPartnerName" else "Sent photo to $latestPartnerName",
                                )
                            }.onFailure {
                                repository.showTopToast("Could not send keyboard media", isError = true)
                            }
                        }
                    }
                    // Guarantee OS FD closure even if ChatScreen disposes before Dispatchers.IO begins
                    job.invokeOnCompletion { runCatching { pfd.close() } }
                }
            }
            if (consumedMedia) null else transferableContent
        }
    }

    // Photo/GIF/Video picker: static images open the Filter + Text/Sticker Editor; animated GIFs & videos send directly!
    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                if (mime == "image/gif" || mime == "image/webp") {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { readCappedBytes(it, MAX_KEYBOARD_MEDIA_BYTES) }
                        }.getOrNull()
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        runCatching {
                            repository.sendKeyboardMediaBytes(bytes, mime, viewOnce = viewOnceEnabled)
                            viewOnceEnabled = false
                            repository.showTopToast("Sent GIF to ${profile.partnerName}")
                        }.onFailure {
                            repository.showTopToast("Could not send GIF", isError = true)
                        }
                    } else {
                        repository.showTopToast("GIF is too large (max 12 MB)", isError = true)
                    }
                } else if (mime.startsWith("image/")) {
                    val bmp = withContext(Dispatchers.IO) {
                        runCatching { decodeUprightBitmapFromStream({ context.contentResolver.openInputStream(uri) }, 1440) }.getOrNull()
                    }
                    if (bmp != null) {
                        editingGalleryBitmap = bmp
                    } else {
                        repository.showTopToast("Could not open photo", isError = true)
                    }
                } else {
                    runCatching {
                        val saved = repository.importMediaToEncryptedVault(
                            sourceUri = uri,
                            scope = VaultScope.SHARED,
                            albumName = "Chat Media",
                            caption = if (viewOnceEnabled) "View once" else "",
                            viewOnce = viewOnceEnabled,
                        )
                        val isVideo = saved.mimeType.startsWith("video/")
                        repository.sendTextMessage(
                            text = if (isVideo) "Video (${saved.sizeBytes / 1024} KB)" else "Photo (${saved.sizeBytes / 1024} KB)",
                            msgType = if (isVideo) "video" else "photo",
                            vaultItemId = saved.id,
                            viewOnce = viewOnceEnabled,
                        )
                        viewOnceEnabled = false
                        repository.showTopToast("Sent to ${profile.partnerName}")
                    }.onFailure {
                        repository.showTopToast("Could not send attachment", isError = true)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            editingGalleryBitmap = null
        }
    }

    // Dismiss reaction bar cleanly on system Back before leaving Chat
    BackHandler(enabled = reactingMessageId != null) {
        reactingMessageId = null
    }

    // Full-screen Photo Filter & Text Editor when picking a gallery photo in Chat!
    val activeEditorBmp = editingGalleryBitmap
    if (activeEditorBmp != null && !activeEditorBmp.isRecycled) {
        PhotoEditorSurface(
            sourceBitmap = activeEditorBmp,
            defaultSendToChat = true,
            defaultSendToWidget = false,
            defaultViewOnce = viewOnceEnabled,
            partnerName = profile.partnerName,
            onCancel = {
                editingGalleryBitmap = null
            },
            onConfirmSend = { jpeg, caption, overlayText, filter, toChat, toWidget, vaultScope, isViewOnce ->
                repository.sendEditedPhoto(
                    renderedJpegBytes = jpeg,
                    scope = vaultScope,
                    caption = caption,
                    overlayText = overlayText,
                    filterId = filter.id,
                    sendToChat = toChat,
                    sendToWidget = toWidget,
                    viewOnce = isViewOnce,
                )
                viewOnceEnabled = false
                editingGalleryBitmap = null
            },
        )
        return
    }

    LoveBackgroundCanvas(slot = SurfaceSlot.CHAT) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Profile & Call Header Bar (messages and streak flame clip cleanly below this bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    // Sleek Rounded Header Card (Tap partner profile for Vault, Pinned & Shared Links!)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = LoveSpacing.Space100,
                                end = LoveSpacing.Space100,
                                top = 4.dp,
                                bottom = 0.dp,
                            )
                            .clip(RoundedCornerShape(LoveRadius.R24))
                            .background(colors.surfacePrimary.copy(alpha = 0.94f))
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                            .padding(horizontal = LoveSpacing.Space100, vertical = if (isLandscape) LoveSpacing.Space50 else LoveSpacing.Space75),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.ArrowLeft,
                                contentDescription = "Back to Us",
                                tint = colors.textPrimary,
                                onClick = { tapFeedback(); onBack() },
                            )
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(LoveRadius.R16))
                                    .clickable {
                                        tapFeedback()
                                        reactingMessageId = null
                                        showPartnerInfoSheet = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Box(modifier = Modifier.size(38.dp)) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(colors.surfaceSecondary)
                                            .border(
                                                1.5.dp,
                                                if (presenceSummary.first) colors.success else colors.actionPrimary,
                                                CircleShape,
                                            ),
                                    ) {
                                        val bmp = partnerBmp
                                        if (bmp != null) {
                                            Image(bitmap = bmp, contentDescription = profile.partnerName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Text(text = profile.partnerName.take(1).uppercase(), style = LoveTheme.type.title4, color = colors.textAccent)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(if (presenceSummary.first) colors.success else colors.textTertiary)
                                            .border(1.5.dp, colors.surfacePrimary, CircleShape),
                                    )
                                }
                                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = profile.partnerName,
                                            style = LoveTheme.type.title3,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        LoveIcon(
                                            iconRes = LoveIcons.CaretRight,
                                            contentDescription = "Partner info",
                                            tint = colors.iconSubtle,
                                            size = 13.dp,
                                        )
                                    }
                                    val subtitle = buildString {
                                        append(presenceSummary.second)
                                        if (profile.partnerMood.isNotBlank()) {
                                            append(" · ")
                                            append(profile.partnerMood)
                                        }
                                    }
                                    Text(
                                        text = subtitle,
                                        style = LoveTheme.type.caption5,
                                        color = if (presenceSummary.first) colors.success else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                        ) {
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.Search,
                                contentDescription = "Search messages",
                                tint = if (showSearchBar) colors.actionPrimary else colors.textPrimary,
                                onClick = {
                                    tapFeedback()
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                },
                            )
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.Phone,
                                contentDescription = "Voice call",
                                tint = colors.textPrimary,
                                onClick = { tapFeedback(); repository.startCall(CallType.VOICE) },
                            )
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.Video,
                                contentDescription = "Video call",
                                tint = colors.textAccent,
                                onClick = { tapFeedback(); repository.startCall(CallType.VIDEO) },
                            )
                        }
                    }

                    // Expandable Message Search Bar
                    AnimatedVisibility(
                        visible = showSearchBar,
                        enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(120)),
                    ) {
                        val searchMatches = remember(searchQuery, reversedTimeline) {
                            val q = searchQuery.trim()
                            if (q.isBlank()) emptyList()
                            else reversedTimeline.mapIndexedNotNull { idx, entry ->
                                if (entry is ChatTimelineItem.Bubble && entry.message.bodyText.contains(q, ignoreCase = true)) {
                                    idx to entry.message.id
                                } else null
                            }
                        }
                        val clampedIdx = if (searchMatches.isEmpty()) 0 else searchMatchCursor.coerceIn(0, searchMatches.lastIndex)
                        LaunchedEffect(searchMatches.size, clampedIdx, searchQuery, partnerTyping) {
                            val hit = searchMatches.getOrNull(clampedIdx)
                            if (hit != null) {
                                highlightedMessageId = hit.second
                                listState.animateScrollToItem(hit.first + typingOffset)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LoveSpacing.Space100, vertical = 4.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfacePrimary.copy(alpha = 0.96f))
                                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Search, contentDescription = null, tint = colors.textAccent, size = 16.dp)
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    searchMatchCursor = 0
                                },
                                singleLine = true,
                                textStyle = LoveTheme.type.body6.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.actionPrimary),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text("Search messages or files...", style = LoveTheme.type.body6, color = colors.textTertiary)
                                    }
                                    inner()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (searchQuery.isNotBlank()) {
                                Text(
                                    text = if (searchMatches.isEmpty()) "0" else "${clampedIdx + 1}/${searchMatches.size}",
                                    style = LoveTheme.type.caption5,
                                    color = colors.textSecondary,
                                )
                                if (searchMatches.size > 1) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceSecondary)
                                            .clickable {
                                                tapFeedback()
                                                searchMatchCursor = (clampedIdx + 1) % searchMatches.size
                                            },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.ArrowDown, contentDescription = "Older match", tint = colors.textPrimary, size = 14.dp, modifier = Modifier.graphicsLayer { rotationZ = 180f })
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceSecondary)
                                            .clickable {
                                                tapFeedback()
                                                searchMatchCursor = if (clampedIdx == 0) searchMatches.lastIndex else clampedIdx - 1
                                            },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.ArrowDown, contentDescription = "Newer match", tint = colors.textPrimary, size = 14.dp)
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        tapFeedback()
                                        showSearchBar = false
                                        searchQuery = ""
                                    },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Close search", tint = colors.textSecondary, size = 15.dp)
                            }
                        }
                    }

                    // Meta Messenger / Instagram-style Live Ongoing Call Banner inside Chat
                    AnimatedVisibility(
                        visible = callState.status != CallStatus.IDLE && callState.status != CallStatus.ENDED,
                        enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(120)),
                    ) {
                        val isVideoCall = callState.callType == CallType.VIDEO
                        val isRingingIn = callState.status == CallStatus.RINGING_INCOMING
                        val callLabel = when (callState.status) {
                            CallStatus.RINGING_INCOMING -> if (isVideoCall) "Incoming video call" else "Incoming voice call"
                            CallStatus.RINGING_OUTGOING -> if (isVideoCall) "Calling (video)..." else "Calling..."
                            CallStatus.CONNECTING -> "Connecting call..."
                            CallStatus.CONNECTED -> {
                                val sec = if (callState.startedAtEpochMs > 0L) {
                                    ((System.currentTimeMillis() - callState.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
                                } else 0L
                                val dur = "%02d:%02d".format(sec / 60L, sec % 60L)
                                if (isVideoCall) "Ongoing video call · $dur" else "Ongoing voice call · $dur"
                            }
                            else -> ""
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LoveSpacing.Space100, vertical = 4.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.success.copy(alpha = 0.18f))
                                .border(1.dp, colors.success.copy(alpha = 0.55f), RoundedCornerShape(LoveRadius.R16))
                                .clickable {
                                    tapFeedback()
                                    if (isRingingIn) repository.acceptIncomingCall() else repository.callManager.setMinimizedPip(false)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(colors.success),
                                )
                                LoveIcon(
                                    iconRes = if (isVideoCall) LoveIcons.Video else LoveIcons.Phone,
                                    contentDescription = null,
                                    tint = colors.success,
                                    size = 16.dp,
                                )
                                Text(
                                    text = callLabel,
                                    style = LoveTheme.type.caption3,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.success)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = if (isRingingIn) "Join" else "Return",
                                    style = LoveTheme.type.caption4,
                                    color = Color.Black,
                                )
                            }
                        }
                    }
                }

                // 2. Clipped Middle Stream Zone (messages & streak flame NEVER overflow behind top or bottom bars)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = LoveSpacing.Space200),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoveEmptyState(
                                iconRes = LoveIcons.Chat,
                                title = "Just the two of you",
                                description = "Say hi, drop a meme GIF, or tap and hold any message to react.",
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .let { m ->
                                    if (reactingMessageId != null) {
                                        m.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { reactingMessageId = null }
                                    } else m
                                },
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 4.dp,
                                bottom = 4.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75, Alignment.Bottom),
                        ) {
                            if (partnerTyping) {
                                item(key = "partner_typing_indicator") {
                                    PartnerTypingHeartsBubble(
                                        partnerName = profile.partnerName,
                                        partnerAvatarBmp = partnerBmp,
                                    )
                                }
                            }
                            items(reversedTimeline, key = { it.stableKey }) { entry ->
                                when (entry) {
                                    is ChatTimelineItem.DayDivider -> {
                                        ChatDayDividerPill(label = entry.label)
                                    }
                                    is ChatTimelineItem.Bubble -> {
                                        val msg = entry.message
                                        val receiptStatus = when {
                                            !msg.isFromMe -> null
                                            partnerReceipt.lastSeenEpochMs >= msg.createdAtEpochMs && partnerReceipt.lastSeenEpochMs > 0L -> ChatDeliveryState.SEEN
                                            partnerReceipt.lastDeliveredEpochMs >= msg.createdAtEpochMs && partnerReceipt.lastDeliveredEpochMs > 0L -> ChatDeliveryState.DELIVERED
                                            msg.isSynced -> ChatDeliveryState.SENT
                                            else -> ChatDeliveryState.SENDING
                                        }
                                        ChatBubbleItem(
                                            message = msg,
                                            outgoingState = outgoingChatStates[msg.id],
                                            onViewFile = { item, fileName -> viewingFile = item to fileName },
                                            repliedMessage = msg.replyToId?.let { messagesById[it] },
                                            syncedVaultItem = msg.vaultItemId?.let { vaultById[it] },
                                            repository = repository,
                                            use24Hour = use24Hour,
                                            myName = profile.myName,
                                            partnerName = profile.partnerName,
                                            partnerAvatarBmp = partnerBmp,
                                            deliveryState = receiptStatus,
                                            isLatestOutgoing = msg.id == lastMyMessageId,
                                            isPinned = msg.id in pinnedIdSet,
                                            isHighlighted = highlightedMessageId == msg.id,
                                            quickReactions = customReactions,
                                            showReactionPicker = reactingMessageId == msg.id,
                                            showFullTimestamp = expandedTimestampMessageId == msg.id,
                                            onTapToggleTimestamp = {
                                                tapFeedback()
                                                if (reactingMessageId != null) {
                                                    reactingMessageId = null
                                                } else {
                                                    expandedTimestampMessageId =
                                                        if (expandedTimestampMessageId == msg.id) null else msg.id
                                                }
                                            },
                                            onLongPressOpenPicker = {
                                                repository.haptics.longPressPop()
                                                repository.sfx.playLongPressPop()
                                                reactingMessageId = if (reactingMessageId == msg.id) null else msg.id
                                            },
                                            onSelectReaction = { emoji ->
                                                reactingMessageId = null
                                                val next = if (msg.reaction == emoji) null else emoji
                                                if (next != null) burstEmoji = next
                                                scope.launch { repository.reactToMessage(msg.id, next) }
                                            },
                                            onOpenCustomReactionPicker = {
                                                reactingMessageId = null
                                                customPickerTargetMsgId = msg.id
                                            },
                                            onStartReply = {
                                                reactingMessageId = null
                                                editingMessage = null
                                                replyingToMessage = msg
                                            },
                                            onStartEdit = {
                                                reactingMessageId = null
                                                replyingToMessage = null
                                                editingMessage = msg
                                                composerText = msg.bodyText
                                            },
                                            onBumpMessage = {
                                                reactingMessageId = null
                                                scope.launch { repository.bumpMessage(msg) }
                                            },
                                            onTogglePin = {
                                                reactingMessageId = null
                                                scope.launch { repository.togglePinMessage(msg.id) }
                                            },
                                            isPlayingVoice = playingVoiceMsgId == msg.id,
                                            voicePlayProgress = if (playingVoiceMsgId == msg.id) voicePlayProgress else 0f,
                                            onToggleVoicePlay = {
                                                val vId = msg.vaultItemId
                                                if (vId.isNullOrBlank()) return@ChatBubbleItem
                                                if (playingVoiceMsgId == msg.id) {
                                                    runCatching { activeVoicePlayer?.stop(); activeVoicePlayer?.release() }
                                                    activeVoicePlayer = null
                                                    playingVoiceMsgId = null
                                                } else {
                                                    runCatching { activeVoicePlayer?.stop(); activeVoicePlayer?.release() }
                                                    activeVoicePlayer = null
                                                    playingVoiceMsgId = msg.id
                                                    voicePlayProgress = 0f
                                                    scope.launch {
                                                        val audioBytes = repository.getPlayableVoiceBytes(vId)
                                                        if (playingVoiceMsgId != msg.id) return@launch
                                                        if (audioBytes == null || audioBytes.isEmpty()) {
                                                            playingVoiceMsgId = null
                                                            repository.showTopToast("Voice note still syncing...", isError = true)
                                                        } else {
                                                            var mp: MediaPlayer? = null
                                                            val prepared = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    MediaPlayer().apply {
                                                                        mp = this
                                                                        setDataSource(object : MediaDataSource() {
                                                                            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                                                                                if (position >= audioBytes.size) return -1
                                                                                val remaining = (audioBytes.size - position).toInt()
                                                                                val count = minOf(size, remaining)
                                                                                System.arraycopy(audioBytes, position.toInt(), buffer, offset, count)
                                                                                return count
                                                                            }
                                                                            override fun getSize(): Long = audioBytes.size.toLong()
                                                                            override fun close() = Unit
                                                                        })
                                                                        prepare()
                                                                    }
                                                                }.getOrNull()
                                                            }
                                                            if (prepared == null || playingVoiceMsgId != msg.id) {
                                                                runCatching { (prepared ?: mp)?.release() }
                                                                if (playingVoiceMsgId == msg.id) playingVoiceMsgId = null
                                                            } else {
                                                                prepared.setOnCompletionListener {
                                                                    playingVoiceMsgId = null
                                                                    voicePlayProgress = 0f
                                                                    runCatching { prepared.release() }
                                                                    if (activeVoicePlayer === prepared) activeVoicePlayer = null
                                                                }
                                                                prepared.start()
                                                                activeVoicePlayer = prepared
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onCallBack = { callType -> repository.startCall(callType) },
                                            onJumpToMessage = { targetId ->
                                                val targetIdx = reversedListIndexForMessageId(targetId)
                                                if (targetIdx >= 0) {
                                                    highlightedMessageId = targetId
                                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                                }
                                            },
                                            onOpenMedia = {
                                                reactingMessageId = null
                                                if (msg.viewOnce && msg.viewedAtEpochMs != null) {
                                                    repository.showTopToast("Already viewed once")
                                                } else if (!msg.vaultItemId.isNullOrBlank()) {
                                                    viewingMediaMsg = msg
                                                } else {
                                                    onOpenVault()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Draggable TikTok-Style Streak Flame (Chat page ONLY, keeps top header uncluttered!)
                        FloatingChatStreakFlame(
                            streakState = streakState,
                            onClick = {
                                tapFeedback()
                                repository.sfx.playStreakSpark()
                                showStreakSheet = true
                            },
                        )

                        // Floating Scroll-to-Latest Arrow-Down Button (lights up with glow + unread badge when partner texts while you're scrolled up!)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isNearBottom && timelineItems.isNotEmpty(),
                            enter = scaleIn(
                                initialScale = 0.7f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            ) + fadeIn(tween(150)),
                            exit = scaleOut(targetScale = 0.7f, animationSpec = tween(120)) + fadeOut(tween(120)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = LoveSpacing.Space200, bottom = 8.dp),
                        ) {
                            val hasNew = unreadWhileScrolledUp > 0
                            val jumpInteraction = remember { MutableInteractionSource() }
                            val jumpPressed by jumpInteraction.collectIsPressedAsState()
                            val jumpScale by animateFloatAsState(
                                targetValue = if (jumpPressed && !reducedMotion) 0.88f else 1f,
                                animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                                label = "jump_bottom_scale",
                            )
                            Box(contentAlignment = Alignment.Center) {
                                if (!hasNew) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .graphicsLayer { scaleX = jumpScale; scaleY = jumpScale }
                                            .clip(CircleShape)
                                            .background(colors.surfacePrimary.copy(alpha = 0.96f))
                                            .border(1.dp, colors.borderAction, CircleShape)
                                            .clickable(
                                                interactionSource = jumpInteraction,
                                                indication = ripple(bounded = true, color = colors.textAccent),
                                            ) {
                                                tapFeedback()
                                                unreadWhileScrolledUp = 0
                                                scope.launch {
                                                    if (reversedTimeline.isNotEmpty()) {
                                                        listState.animateScrollToItem(0)
                                                    }
                                                    messages.lastOrNull()?.let { repository.markChatReadUpTo(it.createdAtEpochMs) }
                                                }
                                            },
                                    ) {
                                        LoveIcon(
                                            iconRes = LoveIcons.ArrowDown,
                                            contentDescription = "Jump to latest message",
                                            tint = colors.textAccent,
                                            size = 18.dp,
                                        )
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .graphicsLayer { scaleX = jumpScale; scaleY = jumpScale }
                                            .clip(RoundedCornerShape(LoveRadius.Full))
                                            .background(colors.actionPrimary)
                                            .border(
                                                width = 2.dp,
                                                color = colors.textOnAction.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(LoveRadius.Full),
                                            )
                                            .clickable(
                                                interactionSource = jumpInteraction,
                                                indication = ripple(bounded = true, color = colors.textOnAction),
                                            ) {
                                                tapFeedback()
                                                unreadWhileScrolledUp = 0
                                                scope.launch {
                                                    if (reversedTimeline.isNotEmpty()) {
                                                        listState.animateScrollToItem(0)
                                                    }
                                                    messages.lastOrNull()?.let { repository.markChatReadUpTo(it.createdAtEpochMs) }
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = if (unreadWhileScrolledUp > 9) "9+ new" else "$unreadWhileScrolledUp new",
                                            style = LoveTheme.type.buttonXsm,
                                            color = colors.textOnAction,
                                        )
                                        LoveIcon(
                                            iconRes = LoveIcons.ArrowDown,
                                            contentDescription = "Jump to $unreadWhileScrolledUp new messages",
                                            tint = colors.textOnAction,
                                            size = 18.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Bottom Composer Section (GIF Tray + Editing/Reply Banners + Composer)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                // Real Meme & Reaction GIF Search Tray ($0 live memes, cat GIFs, reaction GIFs, & stickers!)
                AnimatedVisibility(
                    visible = showGifTray,
                    enter = expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LoveSpacing.Space100)
                            .padding(bottom = LoveSpacing.Space75)
                            .clip(RoundedCornerShape(LoveRadius.R24))
                            .background(colors.surfacePrimary.copy(alpha = 0.98f))
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                            .padding(LoveSpacing.Space100),
                    ) {
                        // Search bar + Refresh button for fresh memes & GIFs
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.Full))
                                    .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                            ) {
                                LoveIcon(iconRes = LoveIcons.Compass, contentDescription = null, tint = colors.iconSubtle, size = 16.dp)
                                Spacer(modifier = Modifier.width(LoveSpacing.Space50))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (gifSearchQuery.isEmpty()) {
                                        Text(
                                            text = "Search meme GIFs (cat, drake, hug, laugh...)",
                                            style = LoveTheme.type.caption4,
                                            color = colors.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = gifSearchQuery,
                                        onValueChange = { gifSearchQuery = it },
                                        singleLine = true,
                                        textStyle = LoveTheme.type.body6.copy(color = colors.textPrimary),
                                        cursorBrush = SolidColor(colors.actionPrimary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (gifSearchQuery.isNotEmpty()) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .clickable { tapFeedback(); gifSearchQuery = "" },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Clear search", tint = colors.iconSubtle, size = 14.dp)
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, CircleShape)
                                    .clickable {
                                        tapFeedback()
                                        gifRefreshNonce++
                                    },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Sparkle, contentDescription = "Load fresh memes", tint = colors.textAccent, size = 18.dp)
                            }
                        }

                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

                        // Category Pills
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            GifFeedCategory.entries.forEach { cat ->
                                val active = gifSearchQuery.isBlank() && cat == gifCategory
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(if (active) colors.actionPrimary else colors.surfaceSecondary)
                                        .border(1.dp, if (active) colors.actionPrimary else colors.borderSubtle, RoundedCornerShape(LoveRadius.Full))
                                        .clickable {
                                            tapFeedback()
                                            gifSearchQuery = ""
                                            gifCategory = cat
                                        }
                                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = LoveTheme.type.caption4,
                                        color = if (active) colors.textOnAction else colors.textSecondary,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

                        if (gifLoading && gifItems.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(216.dp),
                            ) {
                                Text(text = "Loading fresh meme GIFs…", style = LoveTheme.type.caption3, color = colors.textSecondary)
                            }
                        } else if (gifItems.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(216.dp),
                            ) {
                                Text(text = "No matches yet. Try \"cat\", \"drake\", \"hug\", or \"laugh\".", style = LoveTheme.type.caption4, color = colors.textSecondary)
                            }
                        } else {
                            val columns = if (gifCategory == GifFeedCategory.STICKERS && gifSearchQuery.isBlank()) 4 else 2
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(228.dp),
                            ) {
                                items(gifItems, key = { it.id }) { gif ->
                                    val isSticker = gif.source == "Noto"
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (isSticker) 78.dp else 112.dp)
                                            .clip(RoundedCornerShape(LoveRadius.R16))
                                            .background(colors.surfaceSecondary)
                                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                                            .clickable {
                                                tapFeedback()
                                                showGifTray = false
                                                burstEmoji = if (gif.isAnimated) "✨" else "😂"
                                                scope.launch { repository.sendGifMessage(gif.fullUrl, gif.title) }
                                            },
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(gif.previewUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = gif.title,
                                            contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(if (isSticker) LoveSpacing.Space50 else 0.dp),
                                        )
                                        if (!isSticker) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(LoveSpacing.Space50)
                                                    .clip(RoundedCornerShape(LoveRadius.R8))
                                                    .background(Color.Black.copy(alpha = 0.62f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = if (gif.isAnimated) "GIF" else "MEME",
                                                    style = LoveTheme.type.caption5,
                                                    color = Color.White,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Editing Banner right above composer
                AnimatedVisibility(
                    visible = editingMessage != null,
                    enter = expandVertically(tween(150)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(110)),
                ) {
                    val editMsg = editingMessage
                    if (editMsg != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LoveSpacing.Space100)
                                .padding(bottom = 4.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfacePrimary.copy(alpha = 0.96f))
                                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Note, contentDescription = null, tint = colors.textAccent, size = 16.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Editing message", style = LoveTheme.type.caption4, color = colors.textAccent)
                                Text(
                                    text = editMsg.bodyText,
                                    style = LoveTheme.type.caption5,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceSecondary)
                                    .clickable {
                                        tapFeedback()
                                        editingMessage = null
                                        composerText = ""
                                    },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Cancel edit", tint = colors.textSecondary, size = 14.dp)
                            }
                        }
                    }
                }

                // Active Swipe-to-Reply Banner right above composer
                AnimatedVisibility(
                    visible = replyingToMessage != null,
                    enter = expandVertically(tween(150)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(110)),
                ) {
                    val replyMsg = replyingToMessage
                    if (replyMsg != null) {
                        val replyTargetName = if (replyMsg.isFromMe) "yourself" else profile.partnerName
                        val replySnippet = when (replyMsg.msgType) {
                            "gif", "gif_vault" -> "GIF"
                            "photo" -> replyMsg.bodyText.ifBlank { "Photo" }
                            "video" -> replyMsg.bodyText.ifBlank { "Video" }
                            else -> replyMsg.bodyText
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LoveSpacing.Space100)
                                .padding(bottom = 4.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfacePrimary.copy(alpha = 0.96f))
                                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.actionPrimary),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to $replyTargetName",
                                    style = LoveTheme.type.caption4,
                                    color = colors.textAccent,
                                    maxLines = 1,
                                )
                                Text(
                                    text = replySnippet,
                                    style = LoveTheme.type.caption5,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceSecondary)
                                    .clickable { tapFeedback(); replyingToMessage = null },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Cancel reply", tint = colors.textSecondary, size = 14.dp)
                            }
                        }
                    }
                }

                // Seamless Rounded Floating Pill Composer with native LoveChatEditText (Keyboard GIFs) + Voice Recorder!
                if (isRecordingVoice) {
                    val recSec = ((recordingElapsedMs + 500L) / 1000L).coerceAtLeast(0L)
                    val recLabel = "%d:%02d".format(recSec / 60L, recSec % 60L)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = LoveSpacing.Space100, end = LoveSpacing.Space100, top = 0.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(LoveRadius.R24))
                            .background(colors.surfacePrimary.copy(alpha = 0.96f))
                            .border(1.5.dp, colors.error.copy(alpha = 0.7f), RoundedCornerShape(LoveRadius.R24))
                            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceSecondary)
                                .clickable {
                                    tapFeedback()
                                    voiceRecorder.cancel()
                                    isRecordingVoice = false
                                },
                        ) {
                            LoveIcon(iconRes = LoveIcons.Trash, contentDescription = "Cancel voice note", tint = colors.error, size = 18.dp)
                        }
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(colors.error))
                        Text(text = recLabel, style = LoveTheme.type.monoBody, color = colors.textPrimary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f).height(26.dp),
                        ) {
                            for (bar in 0 until 16) {
                                val factor = ((sin(bar * 0.8f + recordingElapsedMs / 160f) + 1f) * 0.5f)
                                val h = (6f + 18f * recordingAmp * (0.4f + 0.6f * factor)).dp
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(h)
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(colors.actionPrimary),
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.actionPrimary)
                                .clickable {
                                    tapFeedback()
                                    isRecordingVoice = false
                                    val recorded = voiceRecorder.stop()
                                    if (recorded != null) {
                                        scope.launch {
                                            repository.sendVoiceMessage(recorded.first, recorded.second)
                                        }
                                    } else {
                                        repository.showTopToast("Hold or speak slightly longer", isError = true)
                                    }
                                },
                        ) {
                            LoveIcon(iconRes = LoveIcons.Send, contentDescription = "Send voice note", tint = colors.textOnAction, size = 20.dp)
                        }
                    }
                } else {
                    // + Attachment Tray (Photo/Video, GIFs, Any File)
                    AnimatedVisibility(
                        visible = showAttachMenu,
                        enter = expandVertically(tween(160)) + fadeIn(tween(140)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(120)),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LoveSpacing.Space100, vertical = 4.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfacePrimary.copy(alpha = 0.97f))
                                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            listOf(
                                Triple("Photo / Video", LoveIcons.Images) {
                                    showAttachMenu = false
                                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                },
                                Triple("GIFs", LoveIcons.Sparkle) {
                                    showAttachMenu = false
                                    showGifTray = !showGifTray
                                },
                                Triple("File", LoveIcons.File) {
                                    showAttachMenu = false
                                    filePicker.launch(arrayOf("*/*"))
                                },
                            ).forEach { (label, icon, onTap) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 40.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R16))
                                        .background(colors.surfaceSecondary)
                                        .clickable { tapFeedback(); onTap() }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    LoveIcon(iconRes = icon, contentDescription = label, tint = colors.textAccent, size = 16.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = label, style = LoveTheme.type.caption4, color = colors.textPrimary, maxLines = 1)
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = LoveSpacing.Space100, end = LoveSpacing.Space100, top = 0.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(LoveRadius.R24))
                            .background(colors.surfacePrimary.copy(alpha = 0.96f))
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                            .padding(horizontal = LoveSpacing.Space75, vertical = LoveSpacing.Space75),
                    ) {
                        if (composerExpanded) {
                            // Tuck away left buttons under > while typing; tap > to expand tools again!
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.CaretRight,
                                contentDescription = "Show chat tools",
                                tint = colors.textAccent,
                                containerColor = colors.surfaceSecondary,
                                onClick = {
                                    tapFeedback()
                                    composerExpanded = false
                                },
                            )
                        } else {
                            // 1. Filtered In-App Camera
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.CameraPlus,
                                contentDescription = "Camera",
                                tint = colors.textAccent,
                                containerColor = colors.surfaceAccentSubtle,
                                borderColor = colors.borderAction,
                                onClick = { tapFeedback(); onOpenCamera() },
                            )

                            // 2. + Attachments (Photo/Video, GIFs, Any File)
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.Plus,
                                contentDescription = "Attachments",
                                tint = if (showAttachMenu) colors.textOnAction else colors.textPrimary,
                                containerColor = if (showAttachMenu) colors.actionPrimary else colors.surfaceSecondary,
                                onClick = {
                                    tapFeedback()
                                    showAttachMenu = !showAttachMenu
                                },
                            )

                            // 3. Voice message Mic button (on the left!)
                            SpringRoundIconBtn(
                                iconRes = LoveIcons.Microphone,
                                contentDescription = "Record voice message",
                                tint = colors.textAccent,
                                onClick = {
                                    tapFeedback()
                                    showAttachMenu = false
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        if (voiceRecorder.start()) {
                                            isRecordingVoice = true
                                            recordingElapsedMs = 0L
                                        }
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                            )
                        }

                        // Native EditText supporting Facemoji Lite / Gboard GIFs & expands when tapped!
                        val textArgb = colors.textPrimary.toArgb()
                        val hintArgb = colors.textTertiary.toArgb()
                        val hintLabel = if (viewOnceEnabled) "View once..." else "Message or GIF..."
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.surfaceSecondary)
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    LoveChatEditText(ctx).apply {
                                        mediaScope = scope
                                        setTextColor(textArgb)
                                        setHintTextColor(hintArgb)
                                        hint = hintLabel
                                        onFocusChangedCallback = { focused ->
                                            if (focused) {
                                                composerExpanded = true
                                                showAttachMenu = false
                                            }
                                        }
                                        onTextChangedCallback = { updated ->
                                            composerText = updated
                                            if (updated.isNotEmpty()) composerExpanded = true
                                        }
                                        onReceiveKeyboardMedia = { bytes, mime ->
                                            scope.launch {
                                                runCatching {
                                                    val sentAnimated = repository.sendKeyboardMediaBytes(bytes, mime, viewOnce = latestViewOnce)
                                                    viewOnceEnabled = false
                                                    burstEmoji = "✨"
                                                    repository.showTopToast(
                                                        if (sentAnimated) "Sent GIF to $latestPartnerName" else "Sent photo to $latestPartnerName",
                                                    )
                                                }.onFailure {
                                                    repository.showTopToast("Could not send keyboard media", isError = true)
                                                }
                                            }
                                        }
                                    }
                                },
                                update = { view ->
                                    view.setTextColor(textArgb)
                                    view.setHintTextColor(hintArgb)
                                    if (view.hint?.toString() != hintLabel) view.hint = hintLabel
                                    view.setTextSafely(composerText)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        val hasText = composerText.isNotBlank()

                        // Morphing Animated Send Arrow / Save Edit / Quick Heart button
                        val sendInteraction = remember { MutableInteractionSource() }
                        val sendPressed by sendInteraction.collectIsPressedAsState()
                        val sendScale by animateFloatAsState(
                            targetValue = if (sendPressed && !reducedMotion) 0.88f else 1f,
                            animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                            label = "send_btn_scale",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .graphicsLayer { scaleX = sendScale; scaleY = sendScale }
                                .clip(CircleShape)
                                .background(colors.actionPrimary)
                                .clickable(
                                    interactionSource = sendInteraction,
                                    indication = ripple(bounded = true, color = colors.textOnAction),
                                ) {
                                    if (hasText) {
                                        val textToSend = composerText
                                        val editTarget = editingMessage
                                        val replyRef = replyingToMessage
                                        composerText = ""
                                        editingMessage = null
                                        replyingToMessage = null
                                        scope.launch {
                                            if (editTarget != null) {
                                                repository.editTextMessage(editTarget.id, textToSend)
                                            } else {
                                                val replySender = replyRef?.let { if (it.isFromMe) profile.myName else profile.partnerName }
                                                val replyPreview = replyRef?.let {
                                                    when (it.msgType) {
                                                        "gif", "gif_vault" -> "GIF"
                                                        "photo" -> it.bodyText.ifBlank { "Photo" }
                                                        "video" -> it.bodyText.ifBlank { "Video" }
                                                        "voice" -> "Voice message"
                                                        else -> it.bodyText.take(100)
                                                    }
                                                }
                                                repository.sendTextMessage(
                                                    text = textToSend,
                                                    viewOnce = viewOnceEnabled,
                                                    replyToId = replyRef?.id,
                                                    replyToSender = replySender,
                                                    replyToSnippet = replyPreview,
                                                )
                                                viewOnceEnabled = false
                                            }
                                        }
                                    } else {
                                        burstEmoji = "❤️"
                                        scope.launch {
                                            repository.sendGifMessage(
                                                gifUrl = "https://fonts.gstatic.com/s/e/notoemoji/latest/1f493/512.webp",
                                                label = "Love you",
                                            )
                                        }
                                    }
                                },
                        ) {
                            AnimatedContent(
                                targetState = hasText,
                                transitionSpec = {
                                    (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(120))) togetherWith
                                        (scaleOut(tween(90)) + fadeOut(tween(90)))
                                },
                                label = "send_icon_morph",
                            ) { showArrow ->
                                LoveIcon(
                                    iconRes = if (showArrow) LoveIcons.Send else LoveIcons.Heart,
                                    contentDescription = if (showArrow) "Send message" else "Send heart",
                                    tint = colors.textOnAction,
                                    size = 20.dp,
                                )
                            }
                        }
                    }
                }
                }
            }

            // Floating Reaction Particle Burst
            ReactionBurstOverlay(emoji = burstEmoji, onDone = { burstEmoji = null })

            // Interactive TikTok-Style Chat Streak Evolution Modal
            if (showStreakSheet) {
                StreakMilestonesOverlay(
                    streakState = streakState,
                    partnerName = profile.partnerName,
                    onRekindle = { scope.launch { repository.rekindleChatStreak() } },
                    onDismiss = { showStreakSheet = false },
                )
            }

            // Partner Profile Popup Sheet (Vault, Pinned Messages, Shared Links & Live Active Status)
            if (showPartnerInfoSheet) {
                ChatPartnerInfoSheet(
                    partnerName = profile.partnerName,
                    myName = profile.myName,
                    partnerMood = profile.partnerMood,
                    partnerAvatarBmp = partnerBmp,
                    presence = presenceSummary,
                    messages = messages,
                    pinnedIds = pinnedIds,
                    vaultById = vaultById,
                    onOpenVault = onOpenVault,
                    onOpenSearch = { showSearchBar = true },
                    onViewFile = { item, fileName -> viewingFile = item to fileName },
                    onDownloadFile = { item, fileName ->
                        scope.launch {
                            repository.exportVaultFileToDownloads(item, fileName)
                                .onSuccess { saved -> repository.showTopToast("Saved to Downloads/Love Connect/$saved") }
                                .onFailure { err -> repository.showTopToast(err.message ?: "Download failed", isError = true) }
                        }
                    },
                    onJumpToMessage = { targetId ->
                        val targetIdx = reversedListIndexForMessageId(targetId)
                        if (targetIdx >= 0) {
                            highlightedMessageId = targetId
                            scope.launch { listState.animateScrollToItem(targetIdx) }
                        }
                    },
                    onUnpinMessage = { msgId ->
                        scope.launch { repository.togglePinMessage(msgId) }
                    },
                    onDismiss = { showPartnerInfoSheet = false },
                )
            }

            // Extended Emoji Picker + Customizable Main 6 Quick-Reactions Sheet
            val targetMsgForPicker = customPickerTargetMsgId?.let { messagesById[it] }
            if (targetMsgForPicker != null) {
                CustomReactionPickerSheet(
                    currentQuickBar = customReactions,
                    onPickReaction = { emoji ->
                        val next = if (targetMsgForPicker.reaction == emoji) null else emoji
                        if (next != null) burstEmoji = next
                        scope.launch { repository.reactToMessage(targetMsgForPicker.id, next) }
                    },
                    onSaveQuickBar = { updatedSlots ->
                        scope.launch { repository.saveCustomReactionEmojis(updatedSlots) }
                    },
                    onDismiss = { customPickerTargetMsgId = null },
                )
            }

            // Inline Photo/Video Lightbox right inside Chat
            val activeMsg = viewingMediaMsg
            if (activeMsg != null) {
                ChatEncryptedMediaLightbox(
                    message = activeMsg,
                    flagSecureVault = profile.flagSecureVault,
                    repository = repository,
                    onSetFlagSecure = onSetFlagSecure,
                    onShredViewOnce = {
                        scope.launch {
                            repository.markViewOnceOpened(activeMsg.id, activeMsg.vaultItemId)
                            repository.showTopToast("View-once photo cleared")
                        }
                    },
                    onClose = { viewingMediaMsg = null },
                )
            }
            val activeFilePair = viewingFile
            if (activeFilePair != null) {
                ChatFileViewerDialog(
                    fileName = activeFilePair.second,
                    vaultItem = activeFilePair.first,
                    repository = repository,
                    onDismiss = { viewingFile = null },
                )
            }
        }
    }
}

@Composable
private fun SpringRoundIconBtn(
    iconRes: Int,
    contentDescription: String,
    tint: Color,
    containerColor: Color = LoveTheme.colors.surfaceSecondary,
    borderColor: Color = LoveTheme.colors.borderSubtle,
    onClick: () -> Unit,
) {
    val reducedMotion = LoveTheme.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.88f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "round_btn_$contentDescription",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = tint),
                onClick = onClick,
            ),
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = contentDescription, tint = tint, size = 18.dp)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ChatEncryptedMediaLightbox(
    message: MessageEntity,
    flagSecureVault: Boolean,
    repository: LoveRepository,
    onSetFlagSecure: (Boolean) -> Unit,
    onShredViewOnce: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    var item by remember(message.id) { mutableStateOf<VaultItemEntity?>(null) }
    var bitmap by remember(message.id) { mutableStateOf<ImageBitmap?>(null) }
    var rawGifBytes by remember(message.id) { mutableStateOf<ByteArray?>(null) }
    var errorMsg by remember(message.id) { mutableStateOf<String?>(null) }
    var renderedOnce by remember(message.id) { mutableStateOf(false) }

    val shouldSecure = message.viewOnce || flagSecureVault
    DisposableEffect(message.id, shouldSecure) {
        if (shouldSecure) onSetFlagSecure(true)
        onDispose {
            if (shouldSecure) onSetFlagSecure(false)
            if (message.viewOnce && renderedOnce) {
                onShredViewOnce()
            }
        }
    }

    BackHandler { onClose() }

    LaunchedEffect(message.id) {
        val vid = message.vaultItemId ?: run {
            errorMsg = "Media attachment reference missing."
            return@LaunchedEffect
        }
        val local = repository.getVaultItemById(vid)
        if (local == null) {
            errorMsg = "Syncing photo from partner... try again in a moment."
            return@LaunchedEffect
        }
        val downloaded = runCatching { repository.ensureVaultItemDownloaded(local) }.getOrDefault(local)
        item = downloaded
        val f = File(downloaded.localEncryptedPath)
        if (!f.exists() || f.length() == 0L) {
            errorMsg = if (downloaded.mimeType.startsWith("video/")) {
                "Connect Cloud Drive in Settings to play large videos."
            } else {
                "Media is still downloading. Tap again in a moment."
            }
            return@LaunchedEffect
        }
        if (downloaded.mimeType.startsWith("video/")) {
            renderedOnce = true
        } else if (downloaded.mimeType == "image/gif" || downloaded.mimeType == "image/webp") {
            runCatching { repository.decryptVaultImageToRam(downloaded) }
                .onSuccess {
                    rawGifBytes = it
                    renderedOnce = true
                }.onFailure {
                    errorMsg = "Could not open GIF."
                }
        } else {
            runCatching {
                val bytes = repository.decryptVaultImageToRam(downloaded)
                repository.decodeScaledBitmapOffMain(bytes, maxDim = 2048)?.asImageBitmap()
            }.onSuccess { bmp ->
                if (bmp != null) {
                    bitmap = bmp
                    renderedOnce = true
                } else {
                    errorMsg = "Could not open photo."
                }
            }.onFailure {
                errorMsg = "Could not open photo."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(LoveSpacing.Space200),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LoveButton(
                    text = if (message.viewOnce) "Close" else "Back",
                    leadingIcon = LoveIcons.ArrowLeft,
                    variant = LoveButtonVariant.Secondary,
                    onClick = onClose,
                )
                if (message.viewOnce) {
                    LoveStatusPill(label = "View once", iconRes = LoveIcons.EyeSlash, tone = colors.warning)
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(LoveRadius.R24))
                    .background(Color(0xFF151315))
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24)),
            ) {
                val loadedItem = item
                when {
                    errorMsg != null -> Text(
                        text = errorMsg!!,
                        style = LoveTheme.type.body4,
                        color = Color(0xFFD6CED0),
                        modifier = Modifier.padding(LoveSpacing.Space300),
                    )
                    loadedItem != null && loadedItem.mimeType.startsWith("video/") -> {
                        val (fileKey, aad) = remember(loadedItem.id) { repository.vaultDecryptionParams(loadedItem) }
                        val exoPlayer = remember(loadedItem.id) {
                            val dsFactory = TinkStreamingAeadDataSource.Factory(
                                fileKey = fileKey,
                                aad = aad,
                                allowedVaultRoot = repository.vaultStorage.vaultRoot,
                            )
                            ExoPlayer.Builder(context)
                                .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dsFactory))
                                .build()
                                .apply {
                                    setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(loadedItem.localEncryptedPath))))
                                    prepare()
                                    playWhenReady = true
                                }
                        }
                        DisposableEffect(exoPlayer) {
                            onDispose { exoPlayer.release() }
                        }
                        AndroidView(
                            factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    rawGifBytes != null -> AsyncImage(
                        model = rawGifBytes,
                        contentDescription = "Animated GIF",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    bitmap != null -> Image(
                        bitmap = bitmap!!,
                        contentDescription = message.bodyText,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> Text(
                        text = "Loading...",
                        style = LoveTheme.type.body4,
                        color = Color(0xFFA89EA2),
                    )
                }
            }

            if (message.bodyText.isNotBlank()) {
                Text(
                    text = message.bodyText,
                    style = LoveTheme.type.body4,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ChatDayDividerPill(label: String) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = LoveSpacing.Space50),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.borderSubtle.copy(alpha = 0.55f)),
        )
        Box(
            modifier = Modifier
                .padding(horizontal = LoveSpacing.Space100)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfacePrimary.copy(alpha = 0.90f))
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.Full))
                .padding(horizontal = LoveSpacing.Space100, vertical = 4.dp),
        ) {
            Text(
                text = label,
                style = LoveTheme.type.caption5,
                color = colors.textSecondary,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.borderSubtle.copy(alpha = 0.55f)),
        )
    }
}

private enum class ChatDeliveryState {
    SENDING,
    SENT,
    DELIVERED,
    SEEN,
}

@Composable
private fun PartnerTypingHeartsBubble(
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val phase = if (reducedMotion) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "typing_hearts_wave")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * kotlin.math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "typing_phase",
        ).value
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.surfaceSecondary)
                .border(1.dp, colors.actionPrimary, CircleShape),
        ) {
            if (partnerAvatarBmp != null) {
                Image(bitmap = partnerAvatarBmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(text = partnerName.take(1).uppercase(), style = LoveTheme.type.caption5, color = colors.textAccent)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfacePrimary.copy(alpha = 0.94f))
                .border(1.dp, colors.borderAction.copy(alpha = 0.65f), RoundedCornerShape(LoveRadius.Full))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 3) {
                    val bounce = if (reducedMotion) 0f else sin((phase - i * 0.9f).toDouble()).toFloat()
                    Text(
                        text = if (i == 1) "♥" else "♡",
                        fontSize = 13.sp,
                        color = colors.actionPrimary,
                        modifier = Modifier.graphicsLayer {
                            translationY = -bounce * 4.dp.toPx()
                            val s = 0.92f + bounce.coerceAtLeast(0f) * 0.24f
                            scaleX = s
                            scaleY = s
                        },
                    )
                }
            }
            Text(
                text = "$partnerName is writing...",
                style = LoveTheme.type.caption5,
                color = colors.textSecondary,
            )
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubbleItem(
    message: MessageEntity,
    outgoingState: ChatOutgoingState? = null,
    onViewFile: (VaultItemEntity, String) -> Unit = { _, _ -> },
    repliedMessage: MessageEntity?,
    syncedVaultItem: VaultItemEntity?,
    repository: LoveRepository,
    use24Hour: Boolean,
    myName: String,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
    deliveryState: ChatDeliveryState?,
    isLatestOutgoing: Boolean,
    isPinned: Boolean,
    isHighlighted: Boolean,
    quickReactions: List<String>,
    showReactionPicker: Boolean,
    showFullTimestamp: Boolean,
    onTapToggleTimestamp: () -> Unit,
    onLongPressOpenPicker: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onOpenCustomReactionPicker: () -> Unit,
    onStartReply: () -> Unit,
    onStartEdit: () -> Unit,
    onBumpMessage: () -> Unit,
    onTogglePin: () -> Unit,
    isPlayingVoice: Boolean,
    voicePlayProgress: Float,
    onToggleVoicePlay: () -> Unit,
    onCallBack: (CallType) -> Unit,
    onJumpToMessage: (String) -> Unit,
    onOpenMedia: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reducedMotion = LoveTheme.reducedMotion
    val timeStr = remember(message.createdAtEpochMs, use24Hour) {
        LoveTimeFormatter.formatEpochTime(message.createdAtEpochMs, use24Hour)
    }
    val fullDateTimeStr = remember(message.createdAtEpochMs, use24Hour) {
        LoveTimeFormatter.formatFullDateTime(message.createdAtEpochMs, use24Hour)
    }
    val alignEnd = message.isFromMe
    val isMedia = message.msgType == "photo" || message.msgType == "video"
    val isGifUrl = message.msgType == "gif"
    val isEncryptedGif = message.msgType == "gif_vault" && !message.vaultItemId.isNullOrBlank()
    val isBumped = message.msgType == "bump" ||
        (repliedMessage != null && !message.vaultItemId.isNullOrBlank() && message.vaultItemId == repliedMessage.vaultItemId) ||
        (repliedMessage != null && message.msgType == "gif" && message.bodyText == repliedMessage.bodyText)

    // Swipe-to-reply horizontal drag state (supports right swipe on partner messages & left/right swipe on own messages!)
    val swipeOffsetX = remember(message.id) { Animatable(0f) }
    val swipeThresholdPx = with(density) { 52.dp.toPx() }
    val maxSwipePx = with(density) { 74.dp.toPx() }
    var swipeHapticFired by remember(message.id) { mutableStateOf(false) }
    val latestOnStartReply by rememberUpdatedState(onStartReply)

    // Decrypt encrypted keyboard/gallery GIF reactively as soon as vault_items arrives in Room (no permanent loading race!)
    var decryptedGifBytes by remember(message.id, message.vaultItemId) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(message.id, isEncryptedGif, syncedVaultItem?.id, syncedVaultItem?.localEncryptedPath) {
        if (!isEncryptedGif || message.viewOnce || decryptedGifBytes != null) return@LaunchedEffect
        val item = syncedVaultItem ?: message.vaultItemId?.let { repository.getVaultItemById(it) } ?: return@LaunchedEffect
        val ready = runCatching { repository.ensureVaultItemDownloaded(item) }.getOrDefault(item)
        val file = File(ready.localEncryptedPath)
        if (file.exists() && file.length() > 0L) {
            decryptedGifBytes = runCatching { repository.decryptVaultImageToRam(ready) }.getOrNull()
        }
    }

    val bubbleInteraction = remember { MutableInteractionSource() }
    val isHeld by bubbleInteraction.collectIsPressedAsState()

    // Tactile press-and-hold animation: gently squeezes while holding, then pops up highlighted when reaction tray opens!
    val bubbleScale by animateFloatAsState(
        targetValue = when {
            reducedMotion -> 1f
            showReactionPicker || isHighlighted -> 1.03f
            isHeld -> 0.955f
            else -> 1f
        },
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bubble_hold_scale_${message.id}",
    )

    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Staggered Spring-Animated Reaction + Action Bar (strictly triggered by tap-and-hold!)
        AnimatedVisibility(
            visible = showReactionPicker,
            enter = if (reducedMotion) fadeIn(tween(0)) else scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            ) + fadeIn(tween(140)),
            exit = if (reducedMotion) fadeOut(tween(0)) else scaleOut(targetScale = 0.80f, animationSpec = tween(120)) + fadeOut(tween(110)),
        ) {
            Column(
                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = LoveSpacing.Space75),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space25),
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfacePrimary)
                        .border(1.5.dp, colors.borderAction, RoundedCornerShape(LoveRadius.Full))
                        .padding(horizontal = LoveSpacing.Space75, vertical = LoveSpacing.Space25),
                ) {
                    quickReactions.forEachIndexed { idx, emoji ->
                        AnimatedReactionEmojiButton(
                            emoji = emoji,
                            index = idx,
                            selected = message.reaction == emoji,
                            reducedMotion = reducedMotion,
                            onClick = { onSelectReaction(emoji) },
                        )
                    }
                    // "+" button to react with any emoji OR customize the main 6 quick reactions
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderSubtle, CircleShape)
                            .clickable { onOpenCustomReactionPicker() },
                    ) {
                        LoveIcon(
                            iconRes = LoveIcons.Plus,
                            contentDescription = "More reactions & customize",
                            tint = colors.textAccent,
                            size = 18.dp,
                        )
                    }
                }

                // Meta Messenger-style quick actions: Reply | Bump | Pin
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatActionMiniPill(
                        iconRes = LoveIcons.ArrowLeft,
                        label = "Reply",
                        onClick = onStartReply,
                    )
                    if (message.isFromMe && (message.msgType == "text" || message.msgType == "bump")) {
                        ChatActionMiniPill(
                            iconRes = LoveIcons.Note,
                            label = "Edit",
                            onClick = onStartEdit,
                        )
                    }
                    if (!message.viewOnce && message.msgType != "call_log") {
                        ChatActionMiniPill(
                            iconRes = LoveIcons.Sparkle,
                            label = "Bump",
                            onClick = onBumpMessage,
                        )
                    }
                    ChatActionMiniPill(
                        iconRes = LoveIcons.Star,
                        label = if (isPinned) "Unpin" else "Pin",
                        active = isPinned,
                        onClick = onTogglePin,
                    )
                }
            }
        }

        val bubbleShape = RoundedCornerShape(LoveRadius.R24)
        val isVisualGif = isGifUrl || (isEncryptedGif && !message.viewOnce)
        val swipeFraction = (abs(swipeOffsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(message.id, alignEnd) {
                    var dragX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragX = 0f
                            swipeHapticFired = false
                        },
                        onDragEnd = {
                            val didTrigger = abs(dragX) >= swipeThresholdPx
                            dragX = 0f
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                )
                            }
                            if (didTrigger) latestOnStartReply()
                        },
                        onDragCancel = {
                            dragX = 0f
                            scope.launch { swipeOffsetX.animateTo(0f, tween(140)) }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            dragX = if (alignEnd) {
                                (dragX + dragAmount).coerceIn(-maxSwipePx, maxSwipePx * 0.65f)
                            } else {
                                (dragX + dragAmount).coerceIn(0f, maxSwipePx)
                            }
                            if (abs(dragX) > 2f) change.consume()
                            val snapped = dragX
                            scope.launch { swipeOffsetX.snapTo(snapped) }
                            if (!swipeHapticFired && abs(snapped) >= swipeThresholdPx) {
                                swipeHapticFired = true
                                repository.haptics.tick()
                            }
                        },
                    )
                },
        ) {
            // Subtle reply indicator revealed behind bubble as user swipes horizontally
            if (swipeFraction > 0.08f) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(if (swipeOffsetX.value >= 0f) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 8.dp)
                        .size(34.dp)
                        .graphicsLayer {
                            alpha = swipeFraction
                            val s = 0.65f + swipeFraction * 0.40f
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(if (swipeFraction >= 0.99f) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, colors.borderAction, CircleShape),
                ) {
                    LoveIcon(
                        iconRes = LoveIcons.ArrowLeft,
                        contentDescription = null,
                        tint = if (swipeFraction >= 0.99f) colors.textOnAction else colors.textAccent,
                        size = 16.dp,
                    )
                }
            }

            val isSendFailed = outgoingState?.status == ChatSendStatus.FAILED
            val isSendingNow = outgoingState?.status == ChatSendStatus.SENDING
            Box(
                modifier = Modifier
                    .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxWidth(if (isVisualGif) 0.72f else 0.82f)
                    .graphicsLayer {
                        translationX = swipeOffsetX.value
                        scaleX = bubbleScale
                        scaleY = bubbleScale
                    }
                    .clip(bubbleShape)
                    .background(if (alignEnd) colors.surfaceAccentSubtle else colors.surfacePrimary)
                    .border(
                        width = if (isSendFailed || showReactionPicker || isHighlighted) 2.dp else 1.dp,
                        color = when {
                            isSendFailed -> colors.error
                            showReactionPicker || isHighlighted || alignEnd -> colors.borderAction
                            else -> colors.borderPrimary
                        },
                        shape = bubbleShape,
                    )
                    .combinedClickable(
                        interactionSource = bubbleInteraction,
                        indication = ripple(bounded = true, color = colors.textAccent),
                        onClick = {
                            if (isMedia || (isEncryptedGif && message.viewOnce)) {
                                onOpenMedia()
                            } else {
                                onTapToggleTimestamp()
                            }
                        },
                        onLongClick = { onLongPressOpenPicker() },
                    )
                    .padding(LoveSpacing.Space100),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isBumped) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.surfaceSecondary.copy(alpha = 0.85f))
                                .border(1.dp, colors.borderAction.copy(alpha = 0.55f), RoundedCornerShape(LoveRadius.Full))
                                .let { mod ->
                                    if (!message.replyToId.isNullOrBlank()) {
                                        mod.clickable { onJumpToMessage(message.replyToId!!) }
                                    } else mod
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Sparkle, contentDescription = null, tint = colors.textAccent, size = 12.dp)
                            Text(
                                text = if (message.isFromMe) "You bumped this" else "$partnerName bumped this",
                                style = LoveTheme.type.caption5,
                                color = colors.textAccent,
                            )
                        }
                    } else if (!message.replyToId.isNullOrBlank()) {
                        // Quoted Reply Reference Pill (tap to scroll straight to the original message!)
                        val quoteAuthor = when {
                            repliedMessage == null -> "Original message"
                            repliedMessage.isFromMe -> myName
                            else -> partnerName
                        }
                        val quotePreview = when {
                            repliedMessage == null -> "Tap to view"
                            repliedMessage.msgType == "gif" || repliedMessage.msgType == "gif_vault" -> "GIF"
                            repliedMessage.msgType == "photo" -> repliedMessage.bodyText.ifBlank { "Photo" }
                            repliedMessage.msgType == "video" -> repliedMessage.bodyText.ifBlank { "Video" }
                            else -> repliedMessage.bodyText
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.surfaceSecondary.copy(alpha = 0.80f))
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12))
                                .clickable { onJumpToMessage(message.replyToId!!) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.actionPrimary),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = quoteAuthor,
                                    style = LoveTheme.type.caption5,
                                    color = colors.textAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = quotePreview,
                                    style = LoveTheme.type.caption4,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (message.msgType == "quote") {
                        LoveStatusPill(label = "Love note", iconRes = LoveIcons.Sparkle, tone = colors.textAccent)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    }
                    when {
                        isGifUrl -> {
                            val parts = message.bodyText.split("|", limit = 2)
                            val gifUrl = parts.firstOrNull().orEmpty()
                            val gifLabel = parts.getOrNull(1).orEmpty()
                            val isNoto = gifUrl.contains("fonts.gstatic.com/s/e/notoemoji")
                            AsyncImage(
                                model = gifUrl,
                                contentDescription = gifLabel.ifBlank { "Meme GIF" },
                                contentScale = if (isNoto) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = if (isNoto) 108.dp else 136.dp, max = if (isNoto) 128.dp else 210.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R16)),
                            )
                        }
                        isEncryptedGif && !message.viewOnce -> {
                            val gifData = decryptedGifBytes
                            if (gifData != null) {
                                AsyncImage(
                                    model = gifData,
                                    contentDescription = "Keyboard GIF",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 136.dp, max = 210.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R16)),
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R16))
                                        .background(colors.surfaceSecondary),
                                ) {
                                    Text(text = "Loading GIF…", style = LoveTheme.type.caption4, color = colors.textSecondary)
                                }
                            }
                        }
                        message.msgType == "call_log" -> {
                            val parts = message.bodyText.split("|")
                            val cType = runCatching { CallType.valueOf(parts.getOrNull(0) ?: "VOICE") }.getOrDefault(CallType.VOICE)
                            val outcome = parts.getOrNull(1) ?: "COMPLETED"
                            val durSec = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                            val isMissed = outcome == "MISSED" || outcome == "NO_ANSWER"
                            val isMissedIncoming = isMissed && !message.isFromMe
                            val titleText = when {
                                isMissed && cType == CallType.VIDEO -> "Missed video call"
                                isMissed -> "Missed voice call"
                                cType == CallType.VIDEO -> "Video call"
                                else -> "Voice call"
                            }
                            val subText = when {
                                durSec > 0L -> {
                                    val m = durSec / 60L
                                    val s = durSec % 60L
                                    if (m > 0L) "${m}m ${s}s" else "${s}s"
                                }
                                isMissedIncoming -> "Tap to call back"
                                else -> "No answer"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isMissed) colors.error.copy(alpha = 0.18f) else colors.success.copy(alpha = 0.18f)),
                                ) {
                                    LoveIcon(
                                        iconRes = if (cType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                                        contentDescription = null,
                                        tint = if (isMissed) colors.error else colors.success,
                                        size = 20.dp,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = titleText, style = LoveTheme.type.title4, color = colors.textPrimary)
                                    Text(text = subText, style = LoveTheme.type.caption5, color = colors.textSecondary)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(colors.surfaceSecondary)
                                        .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.Full))
                                        .clickable { onCallBack(cType) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(text = "Call back", style = LoveTheme.type.caption4, color = colors.textAccent)
                                }
                            }
                        }
                        message.msgType == "file" -> {
                            val fileName = message.bodyText.ifBlank { syncedVaultItem?.caption ?: "Shared file" }
                            val ext = fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotBlank() && it.length <= 5 } ?: "FILE"
                            val sizeLabel = syncedVaultItem?.let {
                                com.loveconnect.core.common.storage.VaultStorageCalculator.formatBytes(it.sizeBytes)
                            }.orEmpty()
                            val bubbleScope = rememberCoroutineScope()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val vItem = syncedVaultItem
                                        if (vItem != null) {
                                            onViewFile(vItem, fileName)
                                        }
                                    },
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .background(colors.surfaceSecondary),
                                ) {
                                    LoveIcon(iconRes = LoveIcons.File, contentDescription = null, tint = colors.iconAccent, size = 20.dp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        style = LoveTheme.type.title4,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$ext${if (sizeLabel.isNotBlank()) " · $sizeLabel" else ""} · Tap to view",
                                        style = LoveTheme.type.caption5,
                                        color = colors.textSecondary,
                                    )
                                }
                                if (syncedVaultItem != null) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceSecondary)
                                            .border(1.dp, colors.borderAction, CircleShape)
                                            .clickable {
                                                val vItem = syncedVaultItem
                                                bubbleScope.launch {
                                                    repository.exportVaultFileToDownloads(vItem, fileName)
                                                        .onSuccess { saved -> repository.showTopToast("Saved to Downloads/Love Connect/$saved") }
                                                        .onFailure { err -> repository.showTopToast(err.message ?: "Download failed", isError = true) }
                                                }
                                            },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.Download, contentDescription = "Download file", tint = colors.textAccent, size = 16.dp)
                                    }
                                }
                            }
                        }
                        message.msgType == "voice" -> {
                            val parts = message.bodyText.split("|")
                            val durLabel = parts.firstOrNull()?.substringAfter("· ")?.trim().orEmpty().ifBlank { "0:03" }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colors.actionPrimary)
                                        .clickable { onToggleVoicePlay() },
                                ) {
                                    LoveIcon(
                                        iconRes = if (isPlayingVoice) LoveIcons.SpeakerHigh else LoveIcons.MusicNotes,
                                        contentDescription = if (isPlayingVoice) "Pause voice note" else "Play voice note",
                                        tint = colors.textOnAction,
                                        size = 18.dp,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                    modifier = Modifier.weight(1f).height(26.dp),
                                ) {
                                    val barCount = 18
                                    for (i in 0 until barCount) {
                                        val frac = i.toFloat() / barCount.toFloat()
                                        val filled = isPlayingVoice && frac <= voicePlayProgress
                                        val barH = (8 + ((i * 7 + message.id.hashCode().let { abs(it) }) % 16)).dp
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(barH)
                                                .clip(RoundedCornerShape(LoveRadius.Full))
                                                .background(if (filled) colors.actionPrimary else colors.textTertiary.copy(alpha = 0.45f)),
                                        )
                                    }
                                }
                                Text(text = durLabel, style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                            }
                        }
                        isMedia || (isEncryptedGif && message.viewOnce) -> {
                            val opened = message.viewOnce && message.viewedAtEpochMs != null
                            val isVid = message.msgType == "video"
                            var inlineThumb by remember(message.id, syncedVaultItem?.id) {
                                mutableStateOf<ImageBitmap?>(
                                    syncedVaultItem?.id?.let { ChatMediaThumbCache.get(it) },
                                )
                            }
                            LaunchedEffect(message.id, syncedVaultItem?.id, syncedVaultItem?.localEncryptedPath, opened) {
                                if (message.viewOnce || opened || inlineThumb != null) return@LaunchedEffect
                                val item = syncedVaultItem ?: message.vaultItemId?.let { repository.getVaultItemById(it) } ?: return@LaunchedEffect
                                ChatMediaThumbCache.get(item.id)?.let {
                                    inlineThumb = it
                                    return@LaunchedEffect
                                }
                                val ready = runCatching { repository.ensureVaultItemDownloaded(item) }.getOrDefault(item)
                                val f = File(ready.localEncryptedPath)
                                if (!f.exists() || f.length() == 0L) return@LaunchedEffect
                                val extracted = withContext(Dispatchers.IO) {
                                    if (!isVid) {
                                        runCatching {
                                            val bytes = repository.decryptVaultImageToRam(ready)
                                            repository.decodeScaledBitmapOffMain(bytes, maxDim = 640)?.asImageBitmap()
                                        }.getOrNull()
                                    } else {
                                        repository.extractVaultVideoThumbnail(ready, maxDim = 640)?.asImageBitmap()
                                    }
                                }
                                if (extracted != null) {
                                    ChatMediaThumbCache.put(item.id, extracted)
                                    inlineThumb = extracted
                                }
                            }

                            if (!message.viewOnce && !opened && inlineThumb != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 148.dp, max = 236.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R16))
                                        .background(colors.surfaceSecondary),
                                ) {
                                    Image(
                                        bitmap = inlineThumb!!,
                                        contentDescription = message.bodyText.ifBlank { if (isVid) "Shared video" else "Shared photo" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (isVid) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.58f))
                                                .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                                        ) {
                                            LoveIcon(
                                                iconRes = LoveIcons.Video,
                                                contentDescription = "Play video",
                                                tint = Color.White,
                                                size = 24.dp,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(LoveRadius.R8))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = "VIDEO${syncedVaultItem?.let { " · ${com.loveconnect.core.common.storage.VaultStorageCalculator.formatBytes(it.sizeBytes)}" }.orEmpty()}",
                                                style = LoveTheme.type.caption5,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(LoveRadius.R12))
                                            .background(colors.surfaceSecondary),
                                    ) {
                                        LoveIcon(
                                            iconRes = if (isVid) LoveIcons.Video else LoveIcons.Images,
                                            contentDescription = null,
                                            tint = colors.iconAccent,
                                            size = 22.dp,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (opened) "View once opened" else message.bodyText,
                                            style = LoveTheme.type.body4,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = if (opened) "Cleared" else if (isVid) "Tap to play video" else "Tap to view photo",
                                            style = LoveTheme.type.caption5,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            // Link-aware text renderer: URLs open cleanly in browser while normal text stays fast!
                            val links = remember(message.bodyText) { ChatLinkAndPresenceHelper.extractUrls(message.bodyText) }
                            if (links.isEmpty()) {
                                Text(text = message.bodyText, style = LoveTheme.type.body3, color = colors.textPrimary)
                            } else {
                                val annotated = remember(message.bodyText, links, colors.textAccent) {
                                    buildAnnotatedString {
                                        append(message.bodyText)
                                        links.forEach { link ->
                                            addLink(
                                                url = LinkAnnotation.Url(
                                                    url = link.launchUrl,
                                                    styles = TextLinkStyles(
                                                        style = SpanStyle(
                                                            color = colors.textAccent,
                                                            textDecoration = TextDecoration.Underline,
                                                        ),
                                                    ),
                                                    linkInteractionListener = {
                                                        openChatUrlSafely(context, link.launchUrl)
                                                    },
                                                ),
                                                start = link.startIndex,
                                                end = link.endIndex,
                                            )
                                        }
                                    }
                                }
                                Text(text = annotated, style = LoveTheme.type.body3, color = colors.textPrimary)
                                val firstUrl = links.firstOrNull()?.launchUrl
                                if (firstUrl != null) {
                                    var linkPreview by remember(firstUrl) { mutableStateOf<ChatLinkPreview?>(null) }
                                    LaunchedEffect(firstUrl) {
                                        linkPreview = LinkPreviewFetcher.fetchPreview(firstUrl)
                                    }
                                    val lp = linkPreview
                                    if (lp != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(LoveRadius.R12))
                                                .background(colors.surfaceSecondary)
                                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12))
                                                .clickable { openChatUrlSafely(context, lp.url) }
                                                .padding(8.dp),
                                        ) {
                                            if (lp.imageUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = lp.imageUrl,
                                                    contentDescription = lp.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(110.dp)
                                                        .clip(RoundedCornerShape(LoveRadius.R8)),
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                            }
                                            Text(text = lp.host, style = LoveTheme.type.caption5, color = colors.textAccent, maxLines = 1)
                                            Text(
                                                text = lp.title,
                                                style = LoveTheme.type.title4,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (lp.description.isNotBlank()) {
                                                Text(
                                                    text = lp.description,
                                                    style = LoveTheme.type.caption5,
                                                    color = colors.textSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Upload Progress Spinner OR Red Send-Failed State with 1-Tap Retry
                    if (isSendingNow && outgoingState != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                progress = { outgoingState.progress.coerceIn(0.1f, 0.98f) },
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.actionPrimary,
                            )
                            Text(
                                text = "Sending ${(outgoingState.progress * 100).toInt().coerceIn(5, 99)}%...",
                                style = LoveTheme.type.caption5,
                                color = colors.textSecondary,
                            )
                        }
                    } else if (isSendFailed && outgoingState != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.error.copy(alpha = 0.14f))
                                .border(1.dp, colors.error.copy(alpha = 0.5f), RoundedCornerShape(LoveRadius.R12))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Send failed · ${outgoingState.errorReason.ifBlank { "Offline" }}",
                                style = LoveTheme.type.caption5,
                                color = colors.error,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.error)
                                    .clickable {
                                        scope.launch { repository.retryFailedChatMessage(message.id) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(text = "Retry", style = LoveTheme.type.caption5, color = Color.White)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    val timestampRowModifier = if (isMedia || (isEncryptedGif && message.viewOnce)) {
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onTapToggleTimestamp,
                                onLongClick = onLongPressOpenPicker,
                            )
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = timestampRowModifier,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = timeStr, style = LoveTheme.type.monoCaption, color = colors.textTertiary)
                            if (message.editedAtEpochMs > 0L) {
                                Text(text = "· edited", style = LoveTheme.type.caption5, color = colors.textTertiary)
                            }
                            if (isPinned) {
                                Text(text = "★ pinned", style = LoveTheme.type.caption5, color = colors.textAccent)
                            }
                            if (deliveryState != null) {
                                val seenPop by animateFloatAsState(
                                    targetValue = if (deliveryState == ChatDeliveryState.SEEN && !reducedMotion) 1.08f else 1f,
                                    animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                                    label = "receipt_pop_${message.id}",
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.graphicsLayer { scaleX = seenPop; scaleY = seenPop },
                                ) {
                                    when (deliveryState) {
                                        ChatDeliveryState.SENDING -> Text(text = "· sending", style = LoveTheme.type.caption5, color = colors.textTertiary)
                                        ChatDeliveryState.SENT -> Text(text = "♡ sent", style = LoveTheme.type.caption5, color = colors.textTertiary)
                                        ChatDeliveryState.DELIVERED -> Text(text = "✦ delivered", style = LoveTheme.type.caption5, color = colors.textSecondary)
                                        ChatDeliveryState.SEEN -> {
                                            if (isLatestOutgoing && partnerAvatarBmp != null) {
                                                Image(
                                                    bitmap = partnerAvatarBmp,
                                                    contentDescription = "Seen by $partnerName",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .border(1.dp, colors.actionPrimary, CircleShape),
                                                )
                                            }
                                            Text(
                                                text = if (isLatestOutgoing) "♥ seen" else "♥",
                                                style = LoveTheme.type.caption5,
                                                color = colors.textAccent,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = !message.reaction.isNullOrBlank(),
                            enter = if (reducedMotion) fadeIn(tween(0)) else scaleIn(
                                initialScale = 0.25f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            ) + fadeIn(tween(120)),
                            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.4f),
                        ) {
                            val rx = message.reaction.orEmpty()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.Full))
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onLongPressOpenPicker,
                                        onLongClick = onLongPressOpenPicker,
                                    )
                                    .padding(horizontal = LoveSpacing.Space75, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (rx == "Loved") "❤️" else rx,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Animated full date & time + receipt details revealed on tapping a message bubble
        AnimatedVisibility(
            visible = showFullTimestamp && fullDateTimeStr.isNotBlank(),
            enter = expandVertically(tween(170)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(140)) + fadeOut(tween(120)),
        ) {
            val receiptSuffix = when (deliveryState) {
                ChatDeliveryState.SEEN -> " · Seen by $partnerName"
                ChatDeliveryState.DELIVERED -> " · Delivered"
                ChatDeliveryState.SENT -> " · Sent"
                ChatDeliveryState.SENDING -> " · Sending"
                null -> ""
            }
            Text(
                text = "Sent $fullDateTimeStr$receiptSuffix",
                style = LoveTheme.type.caption5,
                color = colors.textTertiary,
                modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
            )
        }
    }
}

@Composable
private fun ChatActionMiniPill(
    iconRes: Int,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(LoveRadius.Full))
            .background(if (active) colors.actionPrimary else colors.surfacePrimary)
            .border(1.dp, if (active) colors.actionPrimary else colors.borderAction, RoundedCornerShape(LoveRadius.Full))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        LoveIcon(
            iconRes = iconRes,
            contentDescription = label,
            tint = if (active) colors.textOnAction else colors.textAccent,
            size = 13.dp,
        )
        Text(
            text = label,
            style = LoveTheme.type.caption4,
            color = if (active) colors.textOnAction else colors.textPrimary,
        )
    }
}

@Composable
private fun AnimatedReactionEmojiButton(
    emoji: String,
    index: Int,
    selected: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    val entryScale = remember { Animatable(if (reducedMotion) 1f else 0.1f) }
    val entryOffsetY = remember { Animatable(if (reducedMotion) 0f else 18f) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            delay(index * 32L)
            launch {
                entryScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                )
            }
            launch {
                entryOffsetY.animateTo(
                    0f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                )
            }
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 1.32f else if (selected && !reducedMotion) 1.12f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "rx_press_$index",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(39.dp)
            .graphicsLayer {
                val s = entryScale.value * pressScale
                scaleX = s
                scaleY = s
                translationY = entryOffsetY.value * density
            }
            .clip(CircleShape)
            .background(if (selected) colors.surfaceAccentSubtle else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = colors.textAccent),
                onClick = onClick,
            ),
    ) {
        Text(text = emoji, fontSize = 19.sp)
    }
}

@Composable
private fun ReactionBurstOverlay(
    emoji: String?,
    onDone: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(emoji) {
        if (emoji == null) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        onDone()
    }
    if (emoji == null) return
    val accent = LoveTheme.colors.actionPrimary
    Canvas(modifier = Modifier.fillMaxSize()) {
        val p = progress.value
        for (i in 0 until 14) {
            val xFrac = 0.12f + (i % 7) * 0.125f
            val sway = sin((p * 6.5f + i).toDouble()).toFloat() * 20.dp.toPx()
            val y = size.height * (0.84f - p * 0.68f) - (i % 3) * 34.dp.toPx()
            drawCircle(
                color = accent.copy(alpha = ((1f - p) * 0.60f).coerceIn(0f, 1f)),
                radius = (5 + (i % 3) * 2.2f).dp.toPx(),
                center = Offset(size.width * xFrac + sway, y),
            )
        }
    }
}
