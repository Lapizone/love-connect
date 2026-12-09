package com.loveconnect.app.feature.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.feature.camera.PhotoEditorSurface
import com.loveconnect.app.feature.camera.decodeUprightBitmapFromStream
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
import kotlin.math.sin

private val CHAT_REACTIONS = listOf("❤️", "🥰", "😂", "🫂", "🔥", "🥺")
private const val MAX_KEYBOARD_MEDIA_BYTES = 12 * 1024 * 1024 // 12 MB ceiling for Gboard/IME GIFs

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
    val partnerReceipt by repository.partnerChatReceipt.collectAsStateWithLifecycle()
    val vaultItems by repository.vaultAllFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val vaultById = remember(vaultItems) { vaultItems.associateBy { it.id } }

    val lastMyMessageId = remember(messages) { messages.lastOrNull { it.isFromMe }?.id }

    // Build WhatsApp-style calendar day divider list (refreshes automatically past midnight!)
    var minuteTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            minuteTick++
        }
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

    val composerState = rememberTextFieldState()

    // Broadcast real-time typing status to partner when composer has text (auto-clears after 3.5s idle or screen exit)
    val currentDraftText = composerState.text.toString()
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
    var showStreakSheet by remember { mutableStateOf(false) }
    var gifCategory by remember { mutableStateOf(GifFeedCategory.REACTION_GIFS) }
    var gifSearchQuery by remember { mutableStateOf("") }
    var gifRefreshNonce by remember { mutableIntStateOf(0) }
    var gifItems by remember { mutableStateOf<List<GifMediaItem>>(emptyList()) }
    var gifLoading by remember { mutableStateOf(false) }

    var viewingMediaMsg by remember { mutableStateOf<MessageEntity?>(null) }
    var reactingMessageId by remember { mutableStateOf<String?>(null) }
    var expandedTimestampMessageId by remember { mutableStateOf<String?>(null) }
    var editingGalleryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var burstEmoji by remember { mutableStateOf<String?>(null) }
    var unreadWhileScrolledUp by remember { mutableIntStateOf(0) }
    var lastObservedMsgId by remember { mutableStateOf<String?>(null) }

    val latestViewOnce by rememberUpdatedState(viewOnceEnabled)
    val latestPartnerName by rememberUpdatedState(profile.partnerName)

    val listState = rememberLazyListState()
    val isNearBottom by remember(timelineItems.size) {
        derivedStateOf {
            if (timelineItems.isEmpty()) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= timelineItems.lastIndex - 1
            }
        }
    }

    // Auto-scroll on open or when near bottom / user sends a message; if scrolled up when partner texts, light up the Jump-to-Latest button!
    LaunchedEffect(timelineItems.size, messages.lastOrNull()?.id) {
        val newest = messages.lastOrNull() ?: return@LaunchedEffect
        val isFirstLoad = lastObservedMsgId == null
        val isNewMessage = lastObservedMsgId != newest.id
        lastObservedMsgId = newest.id

        if (isFirstLoad) {
            listState.scrollToItem(timelineItems.lastIndex)
            unreadWhileScrolledUp = 0
            repository.markChatReadUpTo(newest.createdAtEpochMs)
        } else if (isNewMessage) {
            if (isNearBottom || newest.isFromMe) {
                listState.animateScrollToItem(timelineItems.lastIndex)
                unreadWhileScrolledUp = 0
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
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Sleek Rounded Floating Header Card
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75)
                        .clip(RoundedCornerShape(LoveRadius.R24))
                        .background(colors.surfacePrimary.copy(alpha = 0.94f))
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        SpringRoundIconBtn(
                            iconRes = LoveIcons.ArrowLeft,
                            contentDescription = "Back to Us",
                            tint = colors.textPrimary,
                            onClick = { tapFeedback(); onBack() },
                        )
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceSecondary)
                                .border(1.5.dp, colors.actionPrimary, CircleShape),
                        ) {
                            val bmp = partnerBmp
                            if (bmp != null) {
                                Image(bitmap = bmp, contentDescription = profile.partnerName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text(text = profile.partnerName.take(1).uppercase(), style = LoveTheme.type.title4, color = colors.textAccent)
                            }
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.partnerName,
                                style = LoveTheme.type.title3,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = profile.partnerMood.ifBlank { "Online with you" },
                                style = LoveTheme.type.caption5,
                                color = colors.textAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                    ) {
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
                        SpringRoundIconBtn(
                            iconRes = LoveIcons.Lock,
                            contentDescription = "Vault",
                            tint = colors.textAccent,
                            onClick = { tapFeedback(); onOpenVault() },
                        )
                    }
                }

                // Messages Stream
                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(LoveSpacing.Space200),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoveEmptyState(
                            iconRes = LoveIcons.Chat,
                            title = "Just the two of you",
                            description = "Say hi, drop a meme GIF, or tap and hold any message to react.",
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            state = listState,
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
                            contentPadding = PaddingValues(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
                            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                        ) {
                            items(timelineItems, key = { it.stableKey }) { entry ->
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
                                            syncedVaultItem = msg.vaultItemId?.let { vaultById[it] },
                                            repository = repository,
                                            use24Hour = use24Hour,
                                            partnerName = profile.partnerName,
                                            partnerAvatarBmp = partnerBmp,
                                            deliveryState = receiptStatus,
                                            isLatestOutgoing = msg.id == lastMyMessageId,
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
                            if (partnerTyping) {
                                item(key = "partner_typing_indicator") {
                                    PartnerTypingHeartsBubble(
                                        partnerName = profile.partnerName,
                                        partnerAvatarBmp = partnerBmp,
                                    )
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
                                .padding(end = LoveSpacing.Space200, bottom = LoveSpacing.Space100),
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                        .graphicsLayer { scaleX = jumpScale; scaleY = jumpScale }
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(if (hasNew) colors.actionPrimary else colors.surfacePrimary.copy(alpha = 0.96f))
                                        .border(
                                            width = if (hasNew) 2.dp else 1.dp,
                                            color = if (hasNew) colors.textOnAction.copy(alpha = 0.45f) else colors.borderAction,
                                            shape = RoundedCornerShape(LoveRadius.Full),
                                        )
                                        .clickable(
                                            interactionSource = jumpInteraction,
                                            indication = ripple(bounded = true, color = if (hasNew) colors.textOnAction else colors.textAccent),
                                        ) {
                                            tapFeedback()
                                            unreadWhileScrolledUp = 0
                                            scope.launch {
                                                if (timelineItems.isNotEmpty()) {
                                                    listState.animateScrollToItem(timelineItems.lastIndex)
                                                }
                                                messages.lastOrNull()?.let { repository.markChatReadUpTo(it.createdAtEpochMs) }
                                            }
                                        }
                                        .padding(horizontal = if (hasNew) 12.dp else 11.dp, vertical = 10.dp),
                                ) {
                                    if (hasNew) {
                                        Text(
                                            text = if (unreadWhileScrolledUp > 9) "9+ new" else "$unreadWhileScrolledUp new",
                                            style = LoveTheme.type.buttonXsm,
                                            color = colors.textOnAction,
                                        )
                                    }
                                    LoveIcon(
                                        iconRes = LoveIcons.ArrowDown,
                                        contentDescription = if (hasNew) "Jump to $unreadWhileScrolledUp new messages" else "Jump to latest message",
                                        tint = if (hasNew) colors.textOnAction else colors.textAccent,
                                        size = 18.dp,
                                    )
                                }
                            }
                        }
                    }
                }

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

                // Seamless Rounded Floating Pill Composer with full Keyboard GIF ReceiveContent support!
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75)
                        .clip(RoundedCornerShape(LoveRadius.R24))
                        .background(colors.surfacePrimary.copy(alpha = 0.96f))
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                        .padding(horizontal = LoveSpacing.Space75, vertical = LoveSpacing.Space75),
                ) {
                    // Filtered In-App Camera
                    SpringRoundIconBtn(
                        iconRes = LoveIcons.CameraPlus,
                        contentDescription = "Camera",
                        tint = colors.textAccent,
                        containerColor = colors.surfaceAccentSubtle,
                        borderColor = colors.borderAction,
                        onClick = { tapFeedback(); onOpenCamera() },
                    )

                    // Gallery Photo / GIF / Video
                    SpringRoundIconBtn(
                        iconRes = LoveIcons.Images,
                        contentDescription = "Pick photo, GIF or video",
                        tint = colors.textPrimary,
                        onClick = {
                            tapFeedback()
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                    )

                    // Real Meme & GIF tray toggle
                    val gifBtnInteraction = remember { MutableInteractionSource() }
                    val gifBtnPressed by gifBtnInteraction.collectIsPressedAsState()
                    val gifBtnScale by animateFloatAsState(
                        targetValue = if (gifBtnPressed && !reducedMotion) 0.90f else 1f,
                        animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                        label = "gif_btn_scale",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { scaleX = gifBtnScale; scaleY = gifBtnScale }
                            .clip(CircleShape)
                            .background(if (showGifTray) colors.actionPrimary else colors.surfaceSecondary)
                            .clickable(
                                interactionSource = gifBtnInteraction,
                                indication = ripple(bounded = true, color = colors.textAccent),
                            ) { tapFeedback(); showGifTray = !showGifTray },
                    ) {
                        Text(
                            text = "GIF",
                            style = LoveTheme.type.buttonXsm,
                            color = if (showGifTray) colors.textOnAction else colors.textPrimary,
                        )
                    }

                    // View-Once toggle
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (viewOnceEnabled) colors.surfaceAccentSubtle else Color.Transparent)
                            .clickable { tapFeedback(); viewOnceEnabled = !viewOnceEnabled },
                    ) {
                        LoveIcon(
                            iconRes = if (viewOnceEnabled) LoveIcons.EyeSlash else LoveIcons.Eye,
                            contentDescription = "View once",
                            tint = if (viewOnceEnabled) colors.iconAccent else colors.iconSubtle,
                            size = 18.dp,
                        )
                    }

                    // Smooth Rounded Message Input Field supporting Gboard / Samsung Keyboard / SwiftKey GIFs & stickers!
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.surfaceSecondary)
                            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
                    ) {
                        if (composerState.text.isEmpty()) {
                            Text(
                                text = if (viewOnceEnabled) "View once..." else "Message or GIF...",
                                style = LoveTheme.type.body5,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            state = composerState,
                            textStyle = LoveTheme.type.body5.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.actionPrimary),
                            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .contentReceiver(keyboardMediaReceiver),
                        )
                    }

                    // Morphing Animated Send Arrow / Quick Heart button
                    val hasText = composerState.text.toString().isNotBlank()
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
                                    val textToSend = composerState.text.toString()
                                    composerState.clearText()
                                    scope.launch {
                                        repository.sendTextMessage(text = textToSend, viewOnce = viewOnceEnabled)
                                        viewOnceEnabled = false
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
                "Connect 5 TB Google Drive in Settings to play large videos."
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
    syncedVaultItem: VaultItemEntity?,
    repository: LoveRepository,
    use24Hour: Boolean,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
    deliveryState: ChatDeliveryState?,
    isLatestOutgoing: Boolean,
    showReactionPicker: Boolean,
    showFullTimestamp: Boolean,
    onTapToggleTimestamp: () -> Unit,
    onLongPressOpenPicker: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onOpenMedia: () -> Unit,
) {
    val colors = LoveTheme.colors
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
            showReactionPicker -> 1.03f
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
        // Staggered Spring-Animated Reaction Bar (strictly triggered by tap-and-hold!)
        AnimatedVisibility(
            visible = showReactionPicker,
            enter = if (reducedMotion) fadeIn(tween(0)) else scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            ) + fadeIn(tween(140)),
            exit = if (reducedMotion) fadeOut(tween(0)) else scaleOut(targetScale = 0.80f, animationSpec = tween(120)) + fadeOut(tween(110)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                modifier = Modifier
                    .padding(bottom = LoveSpacing.Space75)
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(colors.surfacePrimary)
                    .border(1.5.dp, colors.borderAction, RoundedCornerShape(LoveRadius.Full))
                    .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
            ) {
                CHAT_REACTIONS.forEachIndexed { idx, emoji ->
                    AnimatedReactionEmojiButton(
                        emoji = emoji,
                        index = idx,
                        selected = message.reaction == emoji,
                        reducedMotion = reducedMotion,
                        onClick = { onSelectReaction(emoji) },
                    )
                }
            }
        }

        val bubbleShape = RoundedCornerShape(LoveRadius.R24)
        val isVisualGif = isGifUrl || (isEncryptedGif && !message.viewOnce)
        Box(
            modifier = Modifier
                .fillMaxWidth(if (isVisualGif) 0.72f else 0.82f)
                .graphicsLayer {
                    scaleX = bubbleScale
                    scaleY = bubbleScale
                }
                .clip(bubbleShape)
                .background(if (alignEnd) colors.surfaceAccentSubtle else colors.surfacePrimary)
                .border(
                    width = if (showReactionPicker) 2.dp else 1.dp,
                    color = if (showReactionPicker || alignEnd) colors.borderAction else colors.borderPrimary,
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
                    isMedia || (isEncryptedGif && message.viewOnce) -> {
                        val opened = message.viewOnce && message.viewedAtEpochMs != null
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfaceSecondary),
                            ) {
                                LoveIcon(
                                    iconRes = if (message.msgType == "video") LoveIcons.Video else LoveIcons.Images,
                                    contentDescription = null,
                                    tint = colors.iconAccent,
                                    size = 20.dp,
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
                                    text = if (opened) "Cleared" else "Tap to view",
                                    style = LoveTheme.type.caption5,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                    else -> {
                        Text(text = message.bodyText, style = LoveTheme.type.body3, color = colors.textPrimary)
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
            .size(44.dp)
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
        Text(text = emoji, fontSize = 21.sp)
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
