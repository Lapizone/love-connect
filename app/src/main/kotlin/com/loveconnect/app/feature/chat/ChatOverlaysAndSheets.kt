package com.loveconnect.app.feature.chat

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loveconnect.core.common.chat.ChatLinkAndPresenceHelper
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.database.entity.MessageEntity
import com.loveconnect.core.database.entity.VaultItemEntity
import com.loveconnect.core.common.storage.VaultStorageCalculator
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing

internal fun openChatUrlSafely(context: Context, rawUrl: String) {
    val clean = rawUrl.trim()
    val parsed = runCatching { Uri.parse(clean) }.getOrNull() ?: return
    val scheme = parsed.scheme?.lowercase() ?: return
    if (scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private data class CollectedChatLink(
    val url: String,
    val displayUrl: String,
    val messageId: String,
    val senderName: String,
    val createdAtEpochMs: Long,
)

/**
 * Partner & Chat Info Popup opened by tapping partner's profile in the Chat header.
 * Houses Private Vault access, Pinned Messages (tap to jump or unpin), and Shared Links.
 */
@Composable
internal fun ChatPartnerInfoSheet(
    partnerName: String,
    myName: String,
    partnerMood: String,
    partnerAvatarBmp: ImageBitmap?,
    presence: Pair<Boolean, String>,
    messages: List<MessageEntity>,
    pinnedIds: List<String>,
    vaultById: Map<String, VaultItemEntity> = emptyMap(),
    onOpenVault: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onViewFile: (VaultItemEntity, String) -> Unit = { _, _ -> },
    onDownloadFile: (VaultItemEntity, String) -> Unit = { _, _ -> },
    onJumpToMessage: (String) -> Unit,
    onUnpinMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val tapFeedback = LocalLoveTapFeedback.current
    val use24Hour = LocalUse24HourTime.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    BackHandler { onDismiss() }

    val messagesById = remember(messages) { messages.associateBy { it.id } }
    val pinnedMessages = remember(pinnedIds, messagesById) {
        pinnedIds.mapNotNull { messagesById[it] }
    }
    val sharedLinks = remember(messages, partnerName, myName) {
        val out = mutableListOf<CollectedChatLink>()
        val seenKeys = LinkedHashSet<String>()
        messages.asReversed().forEach { msg ->
            if (msg.msgType == "text" || msg.msgType == "bump" || msg.msgType == "quote") {
                val found = ChatLinkAndPresenceHelper.extractUrls(msg.bodyText)
                found.forEach { link ->
                    val dedupeKey = "${link.launchUrl}|${msg.id}"
                    if (seenKeys.add(dedupeKey)) {
                        out += CollectedChatLink(
                            url = link.launchUrl,
                            displayUrl = link.displayText,
                            messageId = msg.id,
                            senderName = if (msg.isFromMe) myName else partnerName,
                            createdAtEpochMs = msg.createdAtEpochMs,
                        )
                    }
                }
            }
        }
        out
    }

    val sharedFiles = remember(messages, vaultById) {
        messages.asReversed().filter { it.msgType == "file" && !it.vaultItemId.isNullOrBlank() }
    }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Pinned, 1 = Links, 2 = Files

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (isLandscape) 12.dp else 28.dp),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (isLandscape) 560.dp else 440.dp)
                .fillMaxWidth()
                .fillMaxHeight(if (isLandscape) 0.90f else 0.76f)
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            // Top bar: Partner profile + presence dot + Close button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(modifier = Modifier.size(56.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(colors.surfaceSecondary)
                                .border(2.dp, if (presence.first) colors.success else colors.actionPrimary, CircleShape),
                        ) {
                            if (partnerAvatarBmp != null) {
                                Image(
                                    bitmap = partnerAvatarBmp,
                                    contentDescription = partnerName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = partnerName.take(1).uppercase(),
                                    style = LoveTheme.type.heading4,
                                    color = colors.textAccent,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (presence.first) colors.success else colors.textTertiary)
                                .border(2.dp, colors.surfacePrimary, CircleShape),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = partnerName,
                            style = LoveTheme.type.heading4,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = presence.second,
                                style = LoveTheme.type.caption4,
                                color = if (presence.first) colors.success else colors.textSecondary,
                                maxLines = 1,
                            )
                            if (partnerMood.isNotBlank()) {
                                Text(
                                    text = "· $partnerMood",
                                    style = LoveTheme.type.caption4,
                                    color = colors.textAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderSubtle, CircleShape)
                        .clickable { tapFeedback(); onDismiss() },
                ) {
                    LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Close", tint = colors.textSecondary, size = 16.dp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Actions: Private Vault + Search Messages (identical size & symmetry)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceAccentSubtle)
                        .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                        .clickable {
                            tapFeedback()
                            onDismiss()
                            onOpenVault()
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.actionPrimary),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Lock, contentDescription = null, tint = colors.textOnAction, size = 18.dp)
                        }
                        Text(
                            text = "Private Vault",
                            style = LoveTheme.type.title4,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Open Vault", tint = colors.textAccent, size = 16.dp)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .clickable {
                            tapFeedback()
                            onDismiss()
                            onOpenSearch()
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.surfacePrimary)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12)),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Search, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                        }
                        Text(
                            text = "Search",
                            style = LoveTheme.type.title4,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Open Search", tint = colors.textSecondary, size = 16.dp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tabs: Pinned | Links | Files
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val tabs = listOf(
                    "Pinned (${pinnedMessages.size})" to LoveIcons.Star,
                    "Links (${sharedLinks.size})" to LoveIcons.Share,
                    "Files (${sharedFiles.size})" to LoveIcons.File,
                )
                tabs.forEachIndexed { idx, (label, icon) ->
                    val active = activeTab == idx
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(if (active) colors.actionPrimary else colors.surfaceSecondary)
                            .border(1.dp, if (active) colors.actionPrimary else colors.borderSubtle, RoundedCornerShape(LoveRadius.Full))
                            .clickable { tapFeedback(); activeTab = idx }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        LoveIcon(
                            iconRes = icon,
                            contentDescription = null,
                            tint = if (active) colors.textOnAction else colors.textSecondary,
                            size = 15.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = LoveTheme.type.caption4,
                            color = if (active) colors.textOnAction else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable Tab Body
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (activeTab == 0) {
                    if (pinnedMessages.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        ) {
                            Text(
                                text = "No pinned messages yet.\nPress and hold any message in chat to pin it here.",
                                style = LoveTheme.type.caption3,
                                color = colors.textTertiary,
                            )
                        }
                    } else {
                        pinnedMessages.forEach { msg ->
                            val senderLabel = if (msg.isFromMe) myName else partnerName
                            val preview = when (msg.msgType) {
                                "gif", "gif_vault" -> "GIF"
                                "photo" -> msg.bodyText.ifBlank { "Photo" }
                                "video" -> msg.bodyText.ifBlank { "Video" }
                                else -> msg.bodyText
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(LoveRadius.R16))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                                    .clickable {
                                        tapFeedback()
                                        onDismiss()
                                        onJumpToMessage(msg.id)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$senderLabel · ${LoveTimeFormatter.formatFullDateTime(msg.createdAtEpochMs, use24Hour)}",
                                        style = LoveTheme.type.caption5,
                                        color = colors.textAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = preview,
                                        style = LoveTheme.type.body4,
                                        color = colors.textPrimary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfacePrimary)
                                        .border(1.dp, colors.borderSubtle, CircleShape)
                                        .clickable { tapFeedback(); onUnpinMessage(msg.id) },
                                ) {
                                    LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Unpin", tint = colors.textSecondary, size = 14.dp)
                                }
                            }
                        }
                    }
                } else if (activeTab == 1) {
                    if (sharedLinks.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        ) {
                            Text(
                                text = "Links you share in chat will appear here automatically.",
                                style = LoveTheme.type.caption3,
                                color = colors.textTertiary,
                            )
                        }
                    } else {
                        sharedLinks.forEach { link ->
                            val host = runCatching { Uri.parse(link.url).host.orEmpty().removePrefix("www.") }.getOrDefault("")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(LoveRadius.R16))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                                    .clickable {
                                        tapFeedback()
                                        openChatUrlSafely(context, link.url)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = host.ifBlank { "Shared link" },
                                        style = LoveTheme.type.title4,
                                        color = colors.textAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = link.displayUrl,
                                        style = LoveTheme.type.caption4,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${link.senderName} · ${LoveTimeFormatter.formatFullDateTime(link.createdAtEpochMs, use24Hour)}",
                                        style = LoveTheme.type.caption5,
                                        color = colors.textTertiary,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfacePrimary)
                                        .border(1.dp, colors.borderSubtle, CircleShape)
                                        .clickable {
                                            tapFeedback()
                                            onDismiss()
                                            onJumpToMessage(link.messageId)
                                        },
                                ) {
                                    LoveIcon(iconRes = LoveIcons.Chat, contentDescription = "Jump to message", tint = colors.textAccent, size = 15.dp)
                                }
                            }
                        }
                    }
                } else {
                    if (sharedFiles.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        ) {
                            Text(
                                text = "No shared files yet. Tap + in chat to send PDFs, TXT, HTML, or any document.",
                                style = LoveTheme.type.caption3,
                                color = colors.textTertiary,
                            )
                        }
                    } else {
                        sharedFiles.forEach { msg ->
                            val vItem = msg.vaultItemId?.let { vaultById[it] }
                            val fileName = msg.bodyText.ifBlank { vItem?.caption ?: "Shared file" }
                            val sender = if (msg.isFromMe) myName else partnerName
                            val timeStr = LoveTimeFormatter.formatEpochTime(msg.createdAtEpochMs, use24Hour)
                            val sizeStr = vItem?.let { VaultStorageCalculator.formatBytes(it.sizeBytes) }.orEmpty()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(LoveRadius.R16))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(LoveRadius.R12))
                                            .background(colors.surfaceAccentSubtle),
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.File, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fileName,
                                            style = LoveTheme.type.title4,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$sender · $timeStr${if (sizeStr.isNotBlank()) " · $sizeStr" else ""}",
                                            style = LoveTheme.type.caption5,
                                            color = colors.textTertiary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (vItem != null) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfacePrimary)
                                            .border(1.dp, colors.borderAction, CircleShape)
                                            .clickable {
                                                tapFeedback()
                                                onDismiss()
                                                onViewFile(vItem, fileName)
                                            },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.Eye, contentDescription = "View file", tint = colors.textAccent, size = 15.dp)
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.actionPrimary)
                                            .clickable {
                                                tapFeedback()
                                                onDownloadFile(vItem, fileName)
                                            },
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.Download, contentDescription = "Download file", tint = colors.textOnAction, size = 15.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Meta Messenger-style Extended Emoji Picker + Main 6 Quick-Reactions Customizer Sheet.
 */
@Composable
internal fun CustomReactionPickerSheet(
    currentQuickBar: List<String>,
    onPickReaction: (String) -> Unit,
    onSaveQuickBar: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    BackHandler { onDismiss() }

    var customizeMode by remember { mutableStateOf(false) }
    var selectedSlotIndex by remember { mutableIntStateOf(0) }
    val draftSlots = remember(currentQuickBar) {
        mutableStateListOf<String>().apply {
            addAll(ChatLinkAndPresenceHelper.parseCustomReactions(ChatLinkAndPresenceHelper.encodeCustomReactions(currentQuickBar)))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (isLandscape) 12.dp else 28.dp),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (isLandscape) 540.dp else 420.dp)
                .fillMaxWidth()
                .fillMaxHeight(if (isLandscape) 0.88f else 0.66f)
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (customizeMode) "Customize quick reactions" else "More reactions",
                        style = LoveTheme.type.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (customizeMode) "Tap a slot below, then tap an emoji to swap it" else "Tap any emoji to react now",
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceSecondary)
                        .clickable { tapFeedback(); onDismiss() },
                ) {
                    LoveIcon(iconRes = LoveIcons.Close, contentDescription = "Close", tint = colors.textSecondary, size = 15.dp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mode toggle + current 6-slot tray preview
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(if (!customizeMode) colors.actionPrimary else colors.surfaceSecondary)
                        .clickable { tapFeedback(); customizeMode = false }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "React now",
                        style = LoveTheme.type.caption4,
                        color = if (!customizeMode) colors.textOnAction else colors.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(if (customizeMode) colors.actionPrimary else colors.surfaceSecondary)
                        .clickable { tapFeedback(); customizeMode = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "Customize bar",
                        style = LoveTheme.type.caption4,
                        color = if (customizeMode) colors.textOnAction else colors.textSecondary,
                    )
                }
                if (customizeMode) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Reset",
                        style = LoveTheme.type.caption4,
                        color = colors.textAccent,
                        modifier = Modifier
                            .clickable {
                                tapFeedback()
                                draftSlots.clear()
                                draftSlots.addAll(ChatLinkAndPresenceHelper.DEFAULT_REACTION_EMOJIS)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }

            if (customizeMode) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                ) {
                    draftSlots.forEachIndexed { idx, emoji ->
                        val selected = idx == selectedSlotIndex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) colors.surfaceAccentSubtle else Color.Transparent)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) colors.actionPrimary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { tapFeedback(); selectedSlotIndex = idx },
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 32-Emoji Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isLandscape) 8 else 6),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(ChatLinkAndPresenceHelper.EXTENDED_REACTION_PALETTE) { emoji ->
                    val inBar = customizeMode && emoji in draftSlots
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(if (inBar) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                            .border(
                                1.dp,
                                if (inBar) colors.borderAction else colors.borderSubtle,
                                RoundedCornerShape(LoveRadius.R12),
                            )
                            .clickable {
                                tapFeedback()
                                if (customizeMode) {
                                    if (selectedSlotIndex in draftSlots.indices) {
                                        val existingIdx = draftSlots.indexOf(emoji)
                                        if (existingIdx >= 0 && existingIdx != selectedSlotIndex) {
                                            val old = draftSlots[selectedSlotIndex]
                                            draftSlots[selectedSlotIndex] = emoji
                                            draftSlots[existingIdx] = old
                                        } else {
                                            draftSlots[selectedSlotIndex] = emoji
                                        }
                                        selectedSlotIndex = (selectedSlotIndex + 1) % draftSlots.size
                                    }
                                } else {
                                    onPickReaction(emoji)
                                    onDismiss()
                                }
                            },
                    ) {
                        Text(text = emoji, fontSize = 22.sp)
                    }
                }
            }

            if (customizeMode) {
                Spacer(modifier = Modifier.height(12.dp))
                LoveButton(
                    text = "Save quick reactions",
                    leadingIcon = LoveIcons.Check,
                    variant = LoveButtonVariant.Primary,
                    onClick = {
                        onSaveQuickBar(draftSlots.toList())
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
