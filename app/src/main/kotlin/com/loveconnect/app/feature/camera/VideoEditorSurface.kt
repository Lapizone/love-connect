package com.loveconnect.app.feature.camera

import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.io.File

/**
 * Full-screen Video Preview & Editing Surface shown right after holding the camera shutter button.
 * Lets users loop-preview, mute/unmute, pick live filter overlays, add a caption/overlay note,
 * toggle View Once, Discard/Retake, or Send straight to Chat & Private Vault.
 */
@Composable
fun VideoEditorSurface(
    videoFile: File,
    partnerName: String,
    defaultSendToChat: Boolean,
    defaultViewOnce: Boolean = false,
    onDiscard: () -> Unit,
    onSend: suspend (
        file: File,
        caption: String,
        filter: PhotoFilterPreset,
        muted: Boolean,
        sendToChat: Boolean,
        viewOnce: Boolean,
    ) -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val tapFeedback = LocalLoveTapFeedback.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf(PhotoFilterPreset.NORMAL) }
    var caption by remember { mutableStateOf("") }
    var muted by remember { mutableStateOf(false) }
    var viewOnce by remember { mutableStateOf(defaultViewOnce) }
    var sendToChat by remember { mutableStateOf(defaultSendToChat) }
    var isSending by remember { mutableStateOf(false) }

    val exoPlayer = remember(videoFile.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0B0E))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
    ) {
        // Top Bar: Discard | Mute | View Once
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
                    .clip(RoundedCornerShape(LoveRadius.R12))
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                    .clickable(enabled = !isSending) { tapFeedback(); onDiscard() }
                    .padding(horizontal = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LoveIcon(LoveIcons.Trash, contentDescription = "Discard video", tint = colors.error, size = 16.dp)
                    Text("Discard", style = LoveTheme.type.caption3, color = colors.textPrimary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (muted) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable {
                            tapFeedback()
                            muted = !muted
                            exoPlayer.volume = if (muted) 0f else 1f
                        },
                ) {
                    LoveIcon(
                        iconRes = if (muted) LoveIcons.SpeakerSlash else LoveIcons.SpeakerHigh,
                        contentDescription = if (muted) "Unmute video" else "Mute video",
                        tint = if (muted) colors.textOnAction else Color.White,
                        size = 18.dp,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (viewOnce) colors.warning else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable {
                            tapFeedback()
                            viewOnce = !viewOnce
                        },
                ) {
                    LoveIcon(
                        iconRes = if (viewOnce) LoveIcons.EyeSlash else LoveIcons.Eye,
                        contentDescription = "View once",
                        tint = if (viewOnce) Color.Black else Color.White,
                        size = 18.dp,
                    )
                }
            }
        }

        // Video Stage with Live Artistic Filter Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(Color.Black)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24)),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (selectedFilter != PhotoFilterPreset.NORMAL) {
                PhotoFilterArtisticOverlay(
                    preset = selectedFilter,
                    animated = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(Color(0xB8141214))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(caption, style = LoveTheme.type.body4, color = Color.White)
                }
            }
        }

        // Filter Strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            PhotoFilterPreset.entries.forEach { preset ->
                val active = preset == selectedFilter
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(if (active) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                        .clickable {
                            tapFeedback()
                            selectedFilter = preset
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = preset.label,
                        style = LoveTheme.type.caption4,
                        color = if (active) colors.textOnAction else colors.textPrimary,
                    )
                }
            }
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it.take(120) },
            placeholder = { Text("Add a caption for your video...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LoveButton(
                text = if (sendToChat) "Chat ✓" else "Vault only",
                variant = if (sendToChat) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                onClick = { tapFeedback(); sendToChat = !sendToChat },
                modifier = Modifier.weight(0.9f),
            )
            LoveButton(
                text = if (isSending) "Sending..." else if (sendToChat) "Send to $partnerName" else "Save video",
                leadingIcon = if (isSending) null else LoveIcons.Send,
                variant = LoveButtonVariant.Primary,
                enabled = !isSending,
                onClick = {
                    isSending = true
                    scope.launch {
                        onSend(videoFile, caption.trim(), selectedFilter, muted, sendToChat, viewOnce)
                        isSending = false
                    }
                },
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}
